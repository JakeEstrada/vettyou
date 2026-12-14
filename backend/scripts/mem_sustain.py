#!/usr/bin/env python3
"""Sustained 512 MB probe: concurrent requests, PDFs, embeddings, and a resume.

Uses a throwaway Postgres and a local mock of the model HTTP API. Never Neon.
Exit 0 only when the optimized flags stay under 480 MiB and the workloads succeed.
"""

import http.cookiejar
import json
import os
import subprocess
import threading
import time
import urllib.error
import urllib.request
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
JAR = os.path.join(ROOT, "backend", "target", "backend-0.0.1-SNAPSHOT.jar")
NET = "vettyou-sustain"
DB = "vettyou-sustaindb"
APP = "vettyou-sustain"
PORT = "18082"
MOCK_PORT = 18081
PASSWORD = "memtest"
FLAGS = (
    "-XX:+UseSerialGC -XX:MaxRAMPercentage=50 -XX:InitialRAMPercentage=20 "
    "-XX:MaxMetaspaceSize=192m -XX:ReservedCodeCacheSize=48m -XX:MaxDirectMemorySize=32m "
    "-Xss512k -XX:TieredStopAtLevel=1 -XX:+ExitOnOutOfMemoryError"
)
PEAK_LIMIT = 480 * 1024 * 1024
POSTING = (
    "Clinic nurse\nCounty Clinic\n\nProvide wound care on the medical unit.\n"
)
LINE = "I provided wound care on a medical unit."
QUOTE = "Provide wound care on the medical unit."

counts = {"embeddings": 0, "chat": {}}
counts_lock = threading.Lock()


def run(args, check=True, input_text=None):
    return subprocess.run(args, check=check, text=True, input=input_text, capture_output=True)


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
    inspect = run(["docker", "inspect", "-f", "{{.State.OOMKilled}} {{.State.Status}}", APP], check=False)
    return {
        "label": label,
        "memoryMax": cgroup("memory.max"),
        "memoryCurrent": cgroup("memory.current"),
        "memoryPeak": cgroup("memory.peak"),
        "proc": status.stdout.strip(),
        "dockerStats": stats.stdout.strip(),
        "state": inspect.stdout.strip(),
    }


def lines_from(user):
    section = user.split("\nLines:\n", 1)
    body = section[1] if len(section) == 2 else ""
    for stop in ("\nFeedback:\n", "\nDraft:\n", "\nMatches:\n"):
        body = body.split(stop, 1)[0]
    found = []
    for raw in body.splitlines():
        if " kind=" not in raw or " text=" not in raw:
            continue
        ident, rest = raw.split(" kind=", 1)
        kind, rest = rest.split(" employer=", 1)
        employer, rest = rest.split(" title=", 1)
        title, rest = rest.split(" dates=", 1)
        dates, text = rest.split(" text=", 1)
        found.append(
            {"id": ident.strip(), "kind": kind, "employer": employer, "title": title, "dates": dates, "text": text}
        )
    return found


def requirement_ids(user):
    section = user.split("\nRequirements:\n", 1)
    body = section[1] if len(section) == 2 else ""
    for stop in ("\nRetrieved lines", "\nMatches:\n", "\nLines:\n", "\nDraft:\n"):
        body = body.split(stop, 1)[0]
    ids = []
    for raw in body.splitlines():
        token = raw.split(" ", 1)[0]
        if token.startswith("R") and token[1:].isdigit():
            ids.append(token)
    return ids


def evidence_lines(user):
    found = []
    for raw in user.splitlines():
        if not raw.startswith("E") or " [" not in raw or "] " not in raw:
            continue
        ref, rest = raw.split(" [", 1)
        if not ref[1:].isdigit():
            continue
        text = rest.split("] ", 1)[1]
        found.append((ref, text))
    return found


def part_ids(user):
    found = []
    for raw in user.splitlines():
        stripped = raw.strip()
        token = stripped.split(" ", 1)[0]
        if token.startswith("R") and "." in token and token.split(".", 1)[1].isdigit():
            found.append(token)
    return found


def answer_for(schema, user):
    if schema == "job_posting":
        return {
            "title": "Clinic nurse",
            "company": "County Clinic",
            "requirements": [
                {
                    "skill": "wound care",
                    "kind": "qualification",
                    "importance": "required",
                    "category": "domain",
                    "quote": QUOTE,
                    "logic": "all",
                    "parts": [{"text": "wound care", "concept": "wound care"}],
                }
            ],
        }
    if schema == "job_analysis":
        return {"requirements": [{"group": "required", "text": "wound care", "quote": QUOTE}]}
    if schema == "evidence_match":
        lines = evidence_lines(user)
        judgments = []
        for part in part_ids(user):
            cite = next((line for line in lines if "wound" in line[1].lower()), None)
            if cite is None:
                judgments.append(
                    {"part": part, "support": "none", "reason": "No saved line.", "differs": "", "evidence": []}
                )
            else:
                judgments.append(
                    {
                        "part": part,
                        "support": "direct",
                        "reason": "The saved line says wound care.",
                        "differs": "",
                        "evidence": [{"line": cite[0], "excerpt": cite[1]}],
                    }
                )
        return {"work": "clinic nurse", "judgments": judgments}
    if schema == "evidence_map":
        rows = lines_from(user)
        cite = next((row for row in rows if "wound" in row["text"].lower()), rows[0] if rows else None)
        matches = []
        for req in requirement_ids(user):
            if cite is None:
                matches.append(
                    {"requirementId": req, "support": "missing", "explanation": "No saved line.", "evidence": []}
                )
            else:
                matches.append(
                    {
                        "requirementId": req,
                        "support": "supported",
                        "explanation": "The saved line says wound care.",
                        "evidence": [{"sourceId": cite["id"], "text": cite["text"]}],
                    }
                )
        return {"matches": matches}
    if schema == "resume_draft":
        rows = lines_from(user)
        if not rows:
            return {"bullets": []}
        row = next((item for item in rows if "wound" in item["text"].lower()), rows[0])
        return {
            "bullets": [
                {
                    "employer": row["employer"],
                    "title": row["title"],
                    "dates": row["dates"],
                    "text": row["text"],
                    "sourceIds": [row["id"]],
                }
            ]
        }
    if schema == "draft_review":
        return {"findings": [], "overlookedEvidence": False}
    return {}


class MockHandler(BaseHTTPRequestHandler):
    def do_POST(self):
        length = int(self.headers.get("Content-Length", "0"))
        raw = self.rfile.read(length)
        try:
            body = json.loads(raw.decode())
        except json.JSONDecodeError:
            body = {}
        path = self.path.split("?", 1)[0]
        if path.endswith("/embeddings"):
            inputs = body.get("input") or [""]
            with counts_lock:
                counts["embeddings"] += len(inputs)
            data = []
            for index in range(len(inputs)):
                data.append({"index": index, "embedding": [0.01] * 1536})
            payload = json.dumps({"data": data}).encode()
        else:
            schema = (
                body.get("response_format", {}).get("json_schema", {}).get("name", "")
            )
            messages = body.get("messages") or []
            user = ""
            for message in messages:
                if message.get("role") == "user":
                    user = message.get("content") or ""
            with counts_lock:
                counts["chat"][schema] = counts["chat"].get(schema, 0) + 1
            content = json.dumps(answer_for(schema, user))
            payload = json.dumps(
                {"choices": [{"message": {"role": "assistant", "content": content}}]}
            ).encode()
        self.send_response(200)
        self.send_header("Content-Type", "application/json")
        self.send_header("Content-Length", str(len(payload)))
        self.end_headers()
        self.wfile.write(payload)

    def log_message(self, fmt, *args):
        return


class Session:
    def __init__(self):
        self.jar = http.cookiejar.CookieJar()
        self.opener = urllib.request.build_opener(urllib.request.HTTPCookieProcessor(self.jar))
        self.csrf = ""
        self.cookie_header = ""

    def freeze(self):
        pairs = []
        for cookie in self.jar:
            pairs.append(f"{cookie.name}={cookie.value}")
            if cookie.name == "XSRF-TOKEN":
                self.csrf = cookie.value
        self.cookie_header = "; ".join(pairs)

    def call(self, method, path, body=None, timeout=60, frozen=False):
        data = None if body is None else json.dumps(body).encode()
        request = urllib.request.Request(f"http://127.0.0.1:{PORT}{path}", data=data, method=method)
        if data is not None:
            request.add_header("Content-Type", "application/json")
        if frozen:
            request.add_header("Cookie", self.cookie_header)
            if self.csrf:
                request.add_header("X-XSRF-TOKEN", self.csrf)
            opener = urllib.request.build_opener()
        else:
            if self.csrf:
                request.add_header("X-XSRF-TOKEN", self.csrf)
            opener = self.opener
        try:
            with opener.open(request, timeout=timeout) as response:
                raw = response.read()
                status = response.status
        except urllib.error.HTTPError as ex:
            raw = ex.read()
            status = ex.code
        if not frozen:
            self.freeze()
        return status, raw


def wait_health():
    deadline = time.time() + 180
    last = ""
    while time.time() < deadline:
        state = run(["docker", "inspect", "-f", "{{.State.Status}}", APP], check=False)
        if state.stdout.strip() != "running":
            logs = run(["docker", "logs", "--tail", "100", APP], check=False)
            raise SystemExit(logs.stdout + logs.stderr)
        try:
            with urllib.request.urlopen(f"http://127.0.0.1:{PORT}/api/v1/health", timeout=3) as response:
                if response.status == 200:
                    return
                last = str(response.status)
        except Exception as ex:
            last = str(ex)
        time.sleep(2)
    logs = run(["docker", "logs", "--tail", "100", APP], check=False)
    raise SystemExit(f"health timeout {last}\n{logs.stdout}\n{logs.stderr}")


def poll_json(session, path, field, done, timeout):
    deadline = time.time() + timeout
    last = {}
    while time.time() < deadline:
        status, raw = session.call("GET", path, timeout=30)
        try:
            last = json.loads(raw.decode())
        except json.JSONDecodeError:
            last = {"status": status, "body": raw[:200].decode(errors="replace")}
        if isinstance(last, dict) and last.get(field) in done:
            return status, last
        time.sleep(1)
    return 0, last


def main():
    if not os.path.isfile(JAR):
        raise SystemExit(f"missing jar {JAR}")
    cleanup()
    server = ThreadingHTTPServer(("0.0.0.0", MOCK_PORT), MockHandler)
    thread = threading.Thread(target=server.serve_forever, daemon=True)
    thread.start()
    try:
        run(["docker", "network", "create", NET])
        run(
            [
                "docker", "run", "-d", "--name", DB, "--network", NET,
                "-e", "POSTGRES_USER=vettyou",
                "-e", f"POSTGRES_PASSWORD={PASSWORD}",
                "-e", "POSTGRES_DB=vettyou",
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
                "docker", "run", "-d", "--name", APP, "--network", NET,
                "--memory=512m", "--memory-swap=512m",
                "--add-host=host.docker.internal:host-gateway",
                "-p", f"127.0.0.1:{PORT}:8080",
                "-v", f"{JAR}:/app/app.jar:ro",
                "-w", "/app",
                "-e", "SPRING_PROFILES_ACTIVE=local",
                "-e", f"SPRING_DATASOURCE_URL=jdbc:postgresql://{DB}:5432/vettyou?sslmode=disable",
                "-e", "SPRING_DATASOURCE_USERNAME=vettyou",
                "-e", f"SPRING_DATASOURCE_PASSWORD={PASSWORD}",
                "-e", "OPENAI_API_KEY=mock-key",
                "-e", "AI_MODEL=mock-model",
                "-e", "AI_EMBEDDING_MODEL=text-embedding-3-small",
                "-e", "VETTYOU_AI_BASE_URL=http://host.docker.internal:18081/v1",
                "-e", f"JAVA_TOOL_OPTIONS={FLAGS}",
                "-e", "MALLOC_ARENA_MAX=2",
                "eclipse-temurin:21-jre",
                "java", "-jar", "/app/app.jar",
            ]
        )
        wait_health()
        nurse = Session()
        status, _ = nurse.call("GET", "/api/v1/health")
        health = status
        status, raw = nurse.call(
            "POST", "/api/v1/auth/register",
            {"email": "sustain-nurse@example.com", "password": "password1"},
        )
        register = status
        if status != 201:
            raise SystemExit(f"register {status} csrf={nurse.csrf!r} cookies={nurse.cookie_header!r} {raw[:300]!r}")
        status, raw = nurse.call(
            "PUT", "/api/v1/profile",
            {
                "displayName": "Nurse Example",
                "email": "sustain-nurse@example.com",
                "phone": "",
                "location": "",
                "website": "",
                "linkedin": "",
            },
        )
        profile = status
        status, raw = nurse.call(
            "POST", "/api/v1/experiences",
            {
                "employer": "County Clinic",
                "title": "Nurse",
                "location": "",
                "current": False,
                "body": LINE,
            },
        )
        approved = status
        if status != 201:
            raise SystemExit(f"experience {status} {raw[:300]!r}")
        status, raw = nurse.call("POST", "/api/v1/jobs", {"body": POSTING})
        job = json.loads(raw.decode())
        job_status, job_body = poll_json(nurse, f"/api/v1/jobs/{job['id']}", "status", {"ready", "failed"}, 90)
        report_status, report_bytes = nurse.call("GET", f"/api/v1/jobs/{job['id']}/report.pdf", timeout=60)
        build_status, build_raw = nurse.call("POST", f"/api/v1/jobs/{job['id']}/resumes")
        resume = {}
        if build_status in (200, 201):
            resume = json.loads(build_raw.decode())
        else:
            list_status, list_raw = nurse.call("GET", f"/api/v1/jobs/{job['id']}/resumes")
            listed = json.loads(list_raw.decode()) if list_status == 200 else []
            if listed:
                resume = listed[0]
        resume_status = 0
        resume_bytes = b""
        if resume.get("id"):
            resume_status, resume_bytes = nurse.call(
                "GET", f"/api/v1/jobs/{job['id']}/resumes/{resume['id']}/resume.pdf", timeout=60
            )
        tailor_status, tailor_raw = nurse.call("POST", f"/api/v1/jobs/{job['id']}/tailor-runs")
        tailor = json.loads(tailor_raw.decode()) if tailor_status in (200, 202) else {"error": tailor_raw[:300].decode(errors="replace"), "status": tailor_status}
        if tailor.get("id"):
            _, tailor = poll_json(nurse, f"/api/v1/tailor-runs/{tailor['id']}", "status", {"matched", "ready", "failed"}, 90)
        draft_status = 0
        if tailor.get("status") == "matched":
            draft_status, draft_raw = nurse.call("POST", f"/api/v1/tailor-runs/{tailor['id']}/drafts")
            if draft_status not in (200, 202):
                tailor = {"id": tailor.get("id"), "status": "failed", "error": draft_raw[:300].decode(errors="replace")}

        load = {"ok": 0, "fail": 0, "codes": {}}
        load_lock = threading.Lock()
        stop = threading.Event()

        def hit(path, method="GET"):
            while not stop.is_set():
                code, payload = nurse.call(method, path, timeout=30, frozen=True)
                with load_lock:
                    load["codes"][str(code)] = load["codes"].get(str(code), 0) + 1
                    if code == 200 and (not path.endswith(".pdf") or payload.startswith(b"%PDF")):
                        load["ok"] += 1
                    else:
                        load["fail"] += 1

        workers = []
        if resume.get("id"):
            pdfs = [
                f"/api/v1/jobs/{job['id']}/report.pdf",
                f"/api/v1/jobs/{job['id']}/report.pdf",
                f"/api/v1/jobs/{job['id']}/resumes/{resume['id']}/resume.pdf",
                f"/api/v1/jobs/{job['id']}/resumes/{resume['id']}/resume.pdf",
            ]
        else:
            pdfs = [f"/api/v1/jobs/{job['id']}/report.pdf"] * 4
        for path in pdfs:
            workers.append(threading.Thread(target=hit, args=(path,)))
        workers.append(threading.Thread(target=hit, args=(f"/api/v1/jobs/{job['id']}",)))
        workers.append(threading.Thread(target=hit, args=(f"/api/v1/jobs/{job['id']}/interview", "POST")))
        for worker in workers:
            worker.start()
        load_samples = []
        started = time.time()
        while time.time() - started < 20:
            load_samples.append(sample(f"load_{int(time.time() - started)}"))
            time.sleep(2)
        stop.set()
        for worker in workers:
            worker.join(timeout=40)

        tailor_get = draft_status
        tailor_body = tailor
        if tailor.get("id") and tailor.get("status") != "failed":
            tailor_get, tailor_body = poll_json(
                nurse, f"/api/v1/tailor-runs/{tailor['id']}", "status", {"ready", "failed"}, 120
            )
        after = sample("after_load")
        health_after, _ = nurse.call("GET", "/api/v1/health")

        welder = Session()
        welder.call("GET", "/api/v1/health")
        welder_register, _ = welder.call(
            "POST", "/api/v1/auth/register",
            {"email": "sustain-welder@example.com", "password": "password1"},
        )
        isolation, _ = welder.call("GET", f"/api/v1/jobs/{job['id']}")

        peak = int(after["memoryPeak"] or 0)
        with counts_lock:
            seen = {"embeddings": counts["embeddings"], "chat": dict(counts["chat"])}
        reasons = []
        if "true" in after["state"]:
            reasons.append("oom")
        if peak >= PEAK_LIMIT:
            reasons.append(f"peak {peak} >= {PEAK_LIMIT}")
        if job_body.get("status") != "ready":
            reasons.append(f"job {job_body.get('status')}")
        if report_status != 200 or not report_bytes.startswith(b"%PDF"):
            reasons.append(f"report {report_status}")
        if resume_status != 200 or not resume_bytes.startswith(b"%PDF"):
            reasons.append(f"resume {resume_status} build {build_status}")
        if seen["embeddings"] < 1:
            reasons.append("no embeddings")
        if "job_posting" not in seen["chat"] or "resume_draft" not in seen["chat"]:
            reasons.append(f"chat {sorted(seen['chat'])}")
        if load["ok"] < 8:
            reasons.append(f"load ok {load['ok']}")
        if tailor_body.get("status") != "ready":
            reasons.append(f"tailor {tailor_body.get('status')} {str(tailor_body.get('error', ''))[:180]}")
        if health_after != 200:
            reasons.append(f"health {health_after}")
        if welder_register != 201 or isolation != 404:
            reasons.append(f"isolation register {welder_register} get {isolation}")
        report = {
            "passed": not reasons,
            "reasons": reasons,
            "flags": FLAGS,
            "health": health,
            "register": register,
            "profile": profile,
            "approved": approved,
            "job": job_body.get("status"),
            "jobError": str(job_body.get("error", ""))[:300],
            "reportPdf": report_status,
            "reportBytes": len(report_bytes),
            "resumeBuild": build_status,
            "resumePdf": resume_status,
            "resumeBytes": len(resume_bytes),
            "tailorHttp": tailor_status,
            "tailor": tailor_body.get("status"),
            "tailorError": str(tailor_body.get("error", ""))[:300],
            "tailorGet": tailor_get,
            "mock": seen,
            "load": load,
            "loadSamples": load_samples,
            "after": after,
            "isolation": isolation,
            "peakMiB": round(peak / (1024 * 1024), 1),
        }
        if reasons:
            logs = run(["docker", "logs", "--tail", "80", APP], check=False)
            report["log"] = (logs.stdout + logs.stderr)[-4000:]
        print(json.dumps(report, indent=2))
        print("SUSTAIN_OK" if report["passed"] else "SUSTAIN_FAIL")
        return 0 if report["passed"] else 1
    finally:
        server.shutdown()
        cleanup()


if __name__ == "__main__":
    try:
        raise SystemExit(main())
    finally:
        cleanup()
