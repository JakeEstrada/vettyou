#!/usr/bin/env python3
"""Apply V1–V18, seed synthetic rows, apply V19, roll it back, and apply it again."""

import os
import re
import subprocess

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
MIGRATIONS = os.path.join(ROOT, "backend", "src", "main", "resources", "db", "migration")
NET = "vettyou-v19net"
DB = "vettyou-v19db"
PASSWORD = "v19test"

ROLLBACK = """
DROP TABLE IF EXISTS process_samples;
DROP TABLE IF EXISTS provider_holds;
DROP INDEX IF EXISTS work_items_finished_idx;
ALTER TABLE work_items DROP COLUMN IF EXISTS finished_at;
ALTER TABLE work_items DROP COLUMN IF EXISTS started_at;
DELETE FROM flyway_schema_history WHERE version = '19';
"""

SEED = """
INSERT INTO users (email, password_hash) VALUES
    ('nurse-v19@example.com', 'not-a-real-hash'),
    ('welder-v19@example.com', 'not-a-real-hash');
INSERT INTO profiles (user_id, display_name)
    SELECT id, 'Nurse Example' FROM users WHERE email = 'nurse-v19@example.com';
INSERT INTO profiles (user_id, display_name)
    SELECT id, 'Welder Example' FROM users WHERE email = 'welder-v19@example.com';
INSERT INTO work_experiences (user_id, employer, title)
    SELECT id, 'County Clinic', 'Nurse' FROM users WHERE email = 'nurse-v19@example.com';
INSERT INTO work_experiences (user_id, employer, title)
    SELECT id, 'Yard Shop', 'Welder' FROM users WHERE email = 'welder-v19@example.com';
INSERT INTO work_items (user_id, kind, payload, idempotency_key)
    SELECT id, 'job-read', 'clinic-note-1', 'probe-1' FROM users WHERE email = 'nurse-v19@example.com';
INSERT INTO flyway_schema_history
    (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
    SELECT COALESCE(MAX(installed_rank), 0) + 1, '18', 'work items', 'SQL', 'V18__work_items.sql',
           NULL, 'v19test', 0, true
    FROM flyway_schema_history;
"""

SNAPSHOT = """
SELECT u.email, p.display_name, e.employer, e.title, w.payload, w.status, w.attempts::text
FROM users u
JOIN profiles p ON p.user_id = u.id
JOIN work_experiences e ON e.user_id = u.id
LEFT JOIN work_items w ON w.user_id = u.id
ORDER BY u.email, w.payload NULLS FIRST;
"""


def run(args, check=True, input_text=None):
    return subprocess.run(args, check=check, text=True, input=input_text, capture_output=True)


def psql(sql):
    result = run(
        ["docker", "exec", "-i", DB, "psql", "-U", "vettyou", "-d", "vettyou", "-v", "ON_ERROR_STOP=1", "-At"],
        check=True,
        input_text=sql,
    )
    return result.stdout.strip()


def apply_file(path):
    with open(path, encoding="utf-8") as handle:
        psql(handle.read())


def versions():
    files = []
    for name in os.listdir(MIGRATIONS):
        match = re.match(r"V(\d+)__.+\.sql$", name)
        if match:
            files.append((int(match.group(1)), os.path.join(MIGRATIONS, name)))
    return [path for _, path in sorted(files)]


def cleanup():
    run(["docker", "rm", "-f", DB], check=False)
    run(["docker", "network", "rm", NET], check=False)


def main():
    cleanup()
    run(["docker", "network", "create", NET])
    run(
        [
            "docker",
            "run",
            "-d",
            "--name",
            DB,
            "--network",
            NET,
            "-e",
            "POSTGRES_USER=vettyou",
            "-e",
            f"POSTGRES_PASSWORD={PASSWORD}",
            "-e",
            "POSTGRES_DB=vettyou",
            "pgvector/pgvector:pg16",
        ]
    )
    for _ in range(60):
        ready = run(["docker", "exec", DB, "pg_isready", "-U", "vettyou", "-d", "vettyou"], check=False)
        if ready.returncode == 0:
            break
        time_sleep()
    else:
        raise SystemExit("database was not ready")

    ordered = versions()
    through_18 = [path for path in ordered if version_of(path) <= 18]
    v19 = [path for path in ordered if version_of(path) == 19][0]
    for path in through_18:
        apply_file(path)
    psql(
        """
        CREATE TABLE IF NOT EXISTS flyway_schema_history (
            installed_rank integer NOT NULL PRIMARY KEY,
            version varchar(50),
            description varchar(200) NOT NULL,
            type varchar(20) NOT NULL,
            script varchar(1000) NOT NULL,
            checksum integer,
            installed_by varchar(100) NOT NULL,
            installed_on timestamp NOT NULL DEFAULT now(),
            execution_time integer NOT NULL,
            success boolean NOT NULL
        );
        """
    )
    psql(SEED)
    before = psql(SNAPSHOT)
    apply_file(v19)
    psql(
        """
        INSERT INTO flyway_schema_history
            (installed_rank, version, description, type, script, checksum, installed_by, execution_time, success)
        VALUES (19, '19', 'ops signals', 'SQL', 'V19__ops_signals.sql', NULL, 'v19test', 0, true);
        """
    )
    after_apply = psql(SNAPSHOT)
    nulls = psql("SELECT count(*) FROM work_items WHERE started_at IS NOT NULL OR finished_at IS NOT NULL;")
    holds = psql("SELECT count(*) FROM provider_holds;")
    samples = psql("SELECT count(*) FROM process_samples;")
    psql(
        """
        INSERT INTO work_items (user_id, kind, payload, idempotency_key)
        SELECT id, 'job-read', 'clinic-note-2', 'probe-2'
        FROM users WHERE email = 'nurse-v19@example.com';
        """
    )
    psql(ROLLBACK)
    columns = psql(
        """
        SELECT count(*) FROM information_schema.columns
        WHERE table_name = 'work_items' AND column_name IN ('started_at', 'finished_at');
        """
    )
    tables = psql(
        """
        SELECT count(*) FROM information_schema.tables
        WHERE table_name IN ('provider_holds', 'process_samples');
        """
    )
    history = psql("SELECT count(*) FROM flyway_schema_history WHERE version = '19';")
    after_rollback = psql(SNAPSHOT)
    probe2 = psql("SELECT payload FROM work_items WHERE idempotency_key = 'probe-2';")
    apply_file(v19)
    restored = psql(
        """
        SELECT payload || ' ' || COALESCE(started_at::text, 'null')
        FROM work_items WHERE idempotency_key IN ('probe-1', 'probe-2') ORDER BY payload;
        """
    )
    print("BEFORE")
    print(before)
    print("AFTER_V19")
    print(after_apply)
    print("NONEMPTY_TIMESTAMPS", nulls)
    print("HOLDS", holds)
    print("SAMPLES", samples)
    print("ROLLBACK_COLUMNS", columns)
    print("ROLLBACK_TABLES", tables)
    print("ROLLBACK_HISTORY", history)
    print("AFTER_ROLLBACK")
    print(after_rollback)
    print("PROBE2", probe2)
    print("REAPPLIED")
    print(restored)
    before_lines = [line for line in before.splitlines() if line]
    apply_lines = [line for line in after_apply.splitlines() if line]
    rollback_lines = [line for line in after_rollback.splitlines() if line]
    for line in before_lines:
        if line not in apply_lines or line not in rollback_lines:
            raise SystemExit("seeded rows changed")
    if nulls != "0" or holds != "0" or samples != "0":
        raise SystemExit("V19 wrote into existing rows or new tables")
    if columns != "0" or tables != "0" or history != "0" or probe2 != "clinic-note-2":
        raise SystemExit("rollback did not restore the previous shape")
    cleanup()
    print("V19_OK")


def version_of(path):
    match = re.search(r"V(\d+)__", os.path.basename(path))
    return int(match.group(1))


def time_sleep():
    import time

    time.sleep(1)


if __name__ == "__main__":
    try:
        main()
    except Exception:
        logs = run(["docker", "logs", "--tail", "40", DB], check=False)
        print(logs.stdout)
        print(logs.stderr)
        raise
    finally:
        cleanup()
