#!/usr/bin/env python3
"""512 MB container probe. Uses a throwaway Postgres, never Neon."""

import http.cookiejar
import json
import os
import subprocess
import sys
import time
import urllib.error
import urllib.request
import uuid

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
JAR = os.path.join(ROOT, "backend", "target", "backend-0.0.1-SNAPSHOT.jar")
NET = "vettyou-bench"
DB = "vettyou-benchdb"
APP = "vettyou-bench"
PORT = "18080"
PASSWORD = "memtest"
FLAGS = os.environ.get("JAVA_TOOL_OPTIONS", "-XX:MaxRAMPercentage=75")


def run(args, check=True, input_text=None):
    return subprocess.run(
        args, check=check, text=True, input=input_text, capture_output=True
    )


def cleanup():
    run(["docker", "rm", "-f", APP, DB], check=False)
    run(["docker", "network", "rm", NET], check=False)


def cgroup(name):
    proc = run(["docker", "exec", APP, "cat", f"/sys/fs/cgroup/{name}"], check=False)
    if proc.returncode != 0:
        return None
    return proc.stdout.strip()


def sample(label):
    status = run(
        ["docker", "exec", APP, "awk", "/VmRSS|VmHWM|VmSize/ {print}", "/proc/1/status"],
        check=False,
    )
    stats = run(
        ["docker", "stats", "--no-stream", "--format", "{{.MemUsage}}", APP],
        check=False,
    )
    inspect = run(["docker", "inspect", "-f", "{{.State.OOMKilled}}", APP], check=False)
    return {
        "label": label,
        "memoryMax": cgroup("memory.max"),
        "memoryCurrent": cgroup("memory.current"),
        "memoryPeak": cgroup("memory.peak"),
        "proc": status.stdout.strip(),
        "dockerStats": stats.stdout.strip(),
        "oomKilled": inspect.stdout.strip(),
    }


def wait_health(opener):
    deadline = time.time() + 180
    last = ""
    while time.time() < deadline:
        state = run(["docker", "inspect", "-f", "{{.State.Status}}", APP], check=False)
        if state.stdout.strip() != "running":
            logs = run(["docker", "logs", "--tail", "80", APP], check=False)
            raise SystemExit(logs.stdout + logs.stderr)
        try:
            with opener.open(f"http://127.0.0.1:{PORT}/api/v1/health", timeout=3) as response:
                if response.status == 200:
                    return
                last = str(response.status)
        except Exception as ex:
            last = str(ex)
        time.sleep(2)
    logs = run(["docker", "logs", "--tail", "80", APP], check=False)
    raise SystemExit(f"health timeout {last}\n{logs.stdout}\n{logs.stderr}")


def main():
    if not os.path.isfile(JAR):
        raise SystemExit(f"missing jar {JAR}")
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
        time.sleep(1)
    else:
        raise SystemExit("database was not ready")

    run(
        [
            "docker",
            "run",
            "-d",
            "--name",
            APP,
            "--network",
            NET,
            "--memory=512m",
            "--memory-swap=512m",
            "-p",
            f"127.0.0.1:{PORT}:8080",
            "-v",
            f"{JAR}:/app/app.jar:ro",
            "-w",
            "/app",
            "-e",
            "SPRING_PROFILES_ACTIVE=local",
            "-e",
            f"SPRING_DATASOURCE_URL=jdbc:postgresql://{DB}:5432/vettyou?sslmode=disable",
            "-e",
            "SPRING_DATASOURCE_USERNAME=vettyou",
            "-e",
            f"SPRING_DATASOURCE_PASSWORD={PASSWORD}",
            "-e",
            "OPENAI_API_KEY=",
            "-e",
            "AI_API_KEY=",
            "-e",
            f"JAVA_TOOL_OPTIONS={FLAGS}",
            "-e",
            f"MALLOC_ARENA_MAX={os.environ.get('MALLOC_ARENA_MAX', '')}",
            "eclipse-temurin:21-jre",
            "java",
            "-jar",
            "/app/app.jar",
        ]
    )
    jar = http.cookiejar.CookieJar()
    opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(jar))
    wait_health(opener)
    boot = sample("after_health")
    token = next(cookie.value for cookie in jar if cookie.name == "XSRF-TOKEN")
    body = json.dumps({"email": "bench-probe@example.com", "password": "password1"}).encode()
    request = urllib.request.Request(
        f"http://127.0.0.1:{PORT}/api/v1/auth/register", data=body, method="POST"
    )
    request.add_header("Content-Type", "application/json")
    request.add_header("X-XSRF-TOKEN", token)
    with opener.open(request, timeout=30) as response:
        account = json.loads(response.read().decode())
        registered = response.status
    registered_sample = sample("after_register")

    posting_id = str(uuid.uuid4())
    sql = (
        "INSERT INTO job_postings (id, user_id, title, company, body, status, reader, error) "
        f"VALUES ('{posting_id}', '{account['id']}', 'Clinic nurse', 'County Clinic', "
        "'Medication administration on a medical unit.', 'ready', 'rules', '');"
    )
    inserted = run(
        ["docker", "exec", "-i", DB, "psql", "-U", "vettyou", "-d", "vettyou", "-v", "ON_ERROR_STOP=1"],
        check=False,
        input_text=sql,
    )
    pdf_status = None
    pdf_error = ""
    if inserted.returncode == 0:
        try:
            with opener.open(f"http://127.0.0.1:{PORT}/api/v1/jobs/{posting_id}/report.pdf", timeout=60) as response:
                response.read()
                pdf_status = response.status
        except urllib.error.HTTPError as ex:
            pdf_status = ex.code
            pdf_error = ex.read().decode(errors="replace")[:300]
    else:
        pdf_error = (inserted.stdout + inserted.stderr)[:300]
    pdf_sample = sample("after_pdf")
    report = {
        "flags": FLAGS,
        "registerStatus": registered,
        "pdfStatus": pdf_status,
        "pdfError": pdf_error,
        "samples": [boot, registered_sample, pdf_sample],
    }
    print(json.dumps(report, indent=2))
    cleanup()


if __name__ == "__main__":
    try:
        main()
    finally:
        cleanup()
