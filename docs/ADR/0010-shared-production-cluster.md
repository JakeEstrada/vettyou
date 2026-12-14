# ADR 0010: A shared production cluster for Liminal apps

- **Status:** Proposed
- **Date:** 2026-12-13

## Context

Liminal Innovations and Technology expects more than one application: Vettyou, Finantrac, Paarth, and later products. Each one needs its own deploy, secrets, and failure budget. Vettyou's API and slow jobs can already be separate processes of one image (`VETTYOU_ROLE`). ADR 0009 compared one Render service, a Render web service plus a worker, and a Vettyou-only managed cluster. It did not decide where a shared cluster would live, or whether that cluster is cheaper than keeping each app on Render.

PostgreSQL stays on Neon. Angular stays on Vercel. This ADR does not provision a cluster and does not move www.vettyou.com.

Prices were read on 2026-12-13. They are list prices, not a quote. The arithmetic is in `docs/SHARED_CLUSTER.md`. Recheck every figure before spending money.

## Decision

Do not adopt a shared Kubernetes cluster yet. Production stays on Render with `VETTYOU_ROLE=all`.

A shared cluster is a reasonable later host if the measured Render bill and the queue behavior cross the gates below. It is not the better default for three small applications. The cheapest published cluster floor that can hold the planning shape is still higher than three Render apps each running a $7 API and a $7 worker.

Keep building Vettyou as one image with a role per workload, so a later cluster does not require a service rewrite:

| `VETTYOU_ROLE` | What it claims |
| --- | --- |
| `all` | Nothing. HTTP and jobs stay in one process. This is production. |
| `api` | Nothing. Slow work is inserted into `work_items`. |
| `worker` | `job-read`, `tailor-match`, `tailor-write`, `tailor-review` |
| `documents` | `job-read` |
| `resume` | the three tailor kinds |
| `embeddings` | `embed` (reserved; nothing enqueues it; matching still embeds inside the tailor call) |
| `mail` | `mail-sync` (reserved; inbox sync is still the HTTP request) |
| `analytics` | `analytics` (reserved; no handler) |
| `eval` | `eval` (reserved; no handler) |

Do not run the reserved roles until a handler enqueues that kind. Do not apply `deploy/kubernetes/`.

When a cluster is accepted, put Terraform, addon charts, and namespace baselines in a separate private repository (`liminal-platform`). Leave each application's image and workload manifests in that application's repository. Do not create that repository until the first cost gate is close.

## Guidelines that would make a cluster worth another look

These are measurements to revisit. Crossing one is a reason to look at the bill and the queue. It is not an order to leave Render or to provision a cluster.

1. Always-on Render compute for Liminal apps is around $150 in each of two consecutive months, or the next always-on service would cross that.
2. Some workload's queue depth stays above 10 for 15 minutes while that worker is at its CPU limit, more than once in a month, and scaling that one Render service does not help.
3. A named person can take each Kubernetes minor upgrade, about every four months.
4. Before any extra replica, direct Neon connections stay under about 70% of `max_connections` at that compute's minimum size, or app pods use Neon's pooler and only one migrator uses the direct URL.
5. A week of provider logs shows spare capacity at the proposed resume replica count.
6. On a non-production cluster, a pod in another namespace cannot open a connection to Vettyou, and the Vettyou quota keeps it from scheduling the other apps out of room.

The capacity page reads the live queue, memory, pool, and provider permit and repeats these as guidelines.

## Alternatives considered

- One cluster now, because several apps are planned. Planned apps do not pay the control plane or the node floor. Render bills the services that exist.
- One cluster per application. That multiplies control-plane fees and upgrade work. Use a second cluster only when an app needs its own failure domain.
- Stay on Render forever. Right while the bill is a few services. Revisit when gate 1 is true.
- Split Vettyou into repositories and network services before the cluster. The queue kinds are the split. The code stays one Spring Boot image.

## Consequences

- Shipping this role list does not change Render until `VETTYOU_ROLE` is set.
- ADR 0009 still covers the two-container Render split. This ADR covers the shared cluster and does not accept it.
- A compromised worker in the Vettyou namespace can read every account's queue payload. Payloads are ids. The handler then loads that account's rows. Namespace policy does not contain a cluster administrator or a container escape.
- Finantrac and Paarth get their own Neon projects and database roles. They do not share Vettyou's connection string.
- The next API boot still applies any unapplied Flyway version, including V18, to whatever database `SPRING_DATASOURCE_URL` points at.
