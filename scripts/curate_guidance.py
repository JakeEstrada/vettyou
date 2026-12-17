#!/usr/bin/env python3
"""Curate short advice excerpts from Vettyou_transcript_corpus.json into guidance/seed.json."""

from __future__ import annotations

import hashlib
import json
import re
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
CORPUS = ROOT / "Vettyou_transcript_corpus.json"
OUT = ROOT / "backend/src/main/resources/guidance/seed.json"

MARKERS = re.compile(
    r"\b(resume|résumé|cv|interview|hiring|recruiter|manager|bullet|metric|quantif|portfolio|project|"
    r"negotiat|offer|referral|network|screen|behavioral|ats|tailor|accomplish|impact|avoid|instead|"
    r"always|never|should|recommend|tip|mistake|weak|strong|experience|skill|apply|application)\b",
    re.I,
)
SKIP = re.compile(
    r"\b(subscribe|like and|comment below|smash|sponsor|discount code|patreon|thanks for watching)\b",
    re.I,
)


def words(text: str) -> int:
    return len(re.findall(r"\w+", text))


def windows(segs: list[dict], max_words: int = 95) -> list[str]:
    buf: list[str] = []
    out: list[str] = []
    for seg in segs:
        text = re.sub(r"\s+", " ", (seg.get("text") or "").strip())
        if not text:
            continue
        buf.append(text)
        joined = " ".join(buf)
        if words(joined) >= 40:
            while len(buf) > 1 and words(" ".join(buf)) > max_words:
                buf.pop(0)
            joined = " ".join(buf)
            if 40 <= words(joined) <= max_words:
                out.append(joined)
            drop = max(1, len(buf) // 2)
            buf = buf[drop:]
    return out


def main() -> None:
    data = json.loads(CORPUS.read_text())
    cands: list[tuple[float, str, dict, str]] = []
    for video in data["videos"]:
        topic = video.get("topic") or "General"
        for text in windows(video.get("segments") or []):
            if SKIP.search(text):
                continue
            hits = len(MARKERS.findall(text))
            if hits < 2:
                continue
            score = hits * 10 + min(words(text), 90) / 10
            if "engineering" not in topic.lower() and "technical" not in topic.lower():
                score += 3
            cands.append((score, topic, video, text))
    cands.sort(key=lambda row: -row[0])

    picked: list[dict] = []
    per_topic: dict[str, int] = defaultdict(int)
    per_video: dict[str, int] = defaultdict(int)
    seen: set[str] = set()
    for _score, topic, video, text in cands:
        key = hashlib.sha256(text.encode()).hexdigest()[:24]
        if key in seen or per_topic[topic] >= 14 or per_video[video["videoId"]] >= 4:
            continue
        seen.add(key)
        picked.append(
            {
                "id": key,
                "topic": topic,
                "title": video["videoTitle"],
                "channel": video["channel"],
                "url": video["youtubeUrl"],
                "videoId": video["videoId"],
                "quote": text,
                "sourceNote": "Curated excerpt; corpus reusePermission was Not verified.",
            }
        )
        per_topic[topic] += 1
        per_video[video["videoId"]] += 1

    OUT.parent.mkdir(parents=True, exist_ok=True)
    OUT.write_text(
        json.dumps(
            {
                "version": 1,
                "createdFrom": "Vettyou_transcript_corpus.json",
                "note": "Curated public-guidance excerpts for Limmy RAG. Not user evidence. Not a fine-tune corpus.",
                "chunkCount": len(picked),
                "chunks": picked,
            },
            ensure_ascii=False,
            indent=2,
        )
        + "\n"
    )
    print(f"wrote {len(picked)} chunks to {OUT}")


if __name__ == "__main__":
    main()
