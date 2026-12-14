# Render instance size

Measured 2026-12-14. Nothing in production was changed. Both runs used a throwaway Postgres container and a 512 MB memory cap. They did not use Neon. Each run started the API, registered one synthetic account, and rendered one job-match PDF. No model call.

The free Render web plan and the $7 plan (`0.5c-512mb`) both cap the container at 512 MB. The $25 plan (`1c-2g`) is 1 CPU and 2 GB. Nothing was purchased.

## Before and after

The before image used `-XX:MaxRAMPercentage=75`. The after image uses serial GC, a heap cap of half the container, a 192 MB metaspace ceiling, a 48 MB code cache, 512 KB thread stacks, and tiered compilation stopped at the first level. `MALLOC_ARENA_MAX` is 2. The after jar also includes the interview questions and turns off the API docs UI. Those classes would add memory, so the drop is not from deleting features.

| Reading | Before | After |
| --- | --- | --- |
| Container limit | 512 MiB | 512 MiB |
| Peak (`memory.peak`) | 380 MiB | 278 MiB |
| Use after the PDF (`memory.current`) | 378 MiB | 274 MiB |
| Process resident set after the PDF | 389 MiB | 290 MiB |
| `docker stats` after the PDF | 368 MiB | 271 MiB |
| Headroom at the peak | 132 MiB | 234 MiB |
| Health, register, PDF | 200, 201, 200 | 200, 201, 200 |
| OOM-killed | no | no |

The peak fell by 102 MiB. An earlier cold run of the untuned image, boot and one registration only, peaked at 479 MiB. That run was not repeated with the tuned flags. The paired runs above are the before and after for this change.

## What to run

Stay on the current free Render service. The tuned image peaked at 278 MiB for boot, registration, and one PDF, and at 313 MiB when concurrent PDF downloads ran together with a mocked model, vector retrieval, and tailored-resume generation (`docs/ENGINEERING_EXPERIENCE.md`). Both stayed under the 512 MB cap. The second run left 199 MiB.

A separate worker is still a second copy of the same image. Add one only when the capacity page shows queued work above 10 items for 15 minutes. Kubernetes is unchanged: a later option, not this purchase. See ADR 0010.
