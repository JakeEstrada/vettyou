#!/usr/bin/env python3
"""Apply V1–V20, seed rows, apply V21 and V22, roll them back, and apply them again."""

import os
import re
import subprocess

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
MIGRATIONS = os.path.join(ROOT, "backend", "src", "main", "resources", "db", "migration")
NET = "vettyou-snapnet"
DB = "vettyou-snapdb"
PASSWORD = "snaptest"

ROLLBACK = """
DROP TABLE IF EXISTS learning_marks;
ALTER TABLE applications DROP COLUMN IF EXISTS snapped_at;
ALTER TABLE applications DROP COLUMN IF EXISTS cover_letter_id;
ALTER TABLE applications DROP COLUMN IF EXISTS sent_score;
ALTER TABLE applications DROP COLUMN IF EXISTS sent_resume_version;
ALTER TABLE applications DROP COLUMN IF EXISTS sent_resume_id;
DO $$
BEGIN
    IF to_regclass('public.flyway_schema_history') IS NOT NULL THEN
        DELETE FROM flyway_schema_history WHERE version IN ('21', '22');
    END IF;
END $$;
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


def version_of(path):
    match = re.search(r"V(\d+)__", os.path.basename(path))
    return int(match.group(1))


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
        import time

        time.sleep(1)
    else:
        raise SystemExit("database was not ready")

    for path in versions():
        if version_of(path) <= 20:
            apply_file(path)
    psql(
        """
        INSERT INTO users (email, password_hash) VALUES
            ('nurse-snap@example.com', 'not-a-real-hash'),
            ('welder-snap@example.com', 'not-a-real-hash');
        INSERT INTO applications (user_id, title, company, status, notes)
            SELECT id, 'Nurse', 'County Clinic', 'applied', 'Sent Friday'
            FROM users WHERE email = 'nurse-snap@example.com';
        INSERT INTO applications (user_id, title, company, status, notes)
            SELECT id, 'Welder', 'Yard Shop', 'no_reply', ''
            FROM users WHERE email = 'welder-snap@example.com';
        """
    )
    before = psql(
        """
        SELECT u.email, a.title, a.status, a.notes
        FROM users u JOIN applications a ON a.user_id = u.id
        ORDER BY u.email;
        """
    )
    for path in versions():
        if version_of(path) in (21, 22):
            apply_file(path)
    nulls = psql(
        """
        SELECT count(*) FROM applications
        WHERE sent_resume_id IS NOT NULL OR sent_score IS NOT NULL OR snapped_at IS NOT NULL;
        """
    )
    marks = psql("SELECT count(*) FROM learning_marks;")
    after = psql(
        """
        SELECT u.email, a.title, a.status, a.notes
        FROM users u JOIN applications a ON a.user_id = u.id
        ORDER BY u.email;
        """
    )
    psql(ROLLBACK)
    columns = psql(
        """
        SELECT count(*) FROM information_schema.columns
        WHERE table_name = 'applications'
          AND column_name IN ('sent_resume_id', 'sent_resume_version', 'sent_score', 'cover_letter_id', 'snapped_at');
        """
    )
    tables = psql(
        """
        SELECT count(*) FROM information_schema.tables WHERE table_name = 'learning_marks';
        """
    )
    rolled = psql(
        """
        SELECT u.email, a.title, a.status, a.notes
        FROM users u JOIN applications a ON a.user_id = u.id
        ORDER BY u.email;
        """
    )
    for path in versions():
        if version_of(path) in (21, 22):
            apply_file(path)
    again = psql(
        """
        SELECT count(*) FROM information_schema.columns
        WHERE table_name = 'applications' AND column_name = 'snapped_at';
        """
    )
    print("BEFORE")
    print(before)
    print("NULLS", nulls)
    print("MARKS", marks)
    print("AFTER")
    print(after)
    print("ROLLBACK_COLUMNS", columns)
    print("ROLLBACK_TABLES", tables)
    print("ROLLED")
    print(rolled)
    print("REAPPLIED", again)
    if before != after or before != rolled:
        raise SystemExit("seeded applications changed")
    if nulls != "0" or marks != "0" or columns != "0" or tables != "0" or again != "1":
        raise SystemExit("V21 or V22 did not apply and roll back cleanly")
    cleanup()
    print("SNAPSHOT_OK")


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
