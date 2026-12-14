# ADR 0009: Where the API and workers run

- **Status:** Proposed
- **Date:** 2026-12-13

## Context

The API and the slow jobs (posting read, tailor match, write, review) share one Spring Boot process on Render. That process sleeps on the free web plan, and a restart drops in-memory work. Phase 10 adds a Postgres `work_items` queue so a second process can claim jobs. The same container image can run as `VETTYOU_ROLE=api` or `VETTYOU_ROLE=worker`.

Kubernetes is one place those two containers could run. It is not required to split them. Render can run a web service and a background worker from the same image. Production today is Vercel (Angular), Render (Java), and Neon (Postgres). This ADR does not move any of them.

Prices below were read on 2026-12-13 from [Render pricing](https://render.com/pricing) and [Render compute plans](https://render.com/docs/compute-plans), and from [Google Kubernetes Engine pricing](https://cloud.google.com/kubernetes-engine/pricing) as cited by the DevZero GKE pricing note updated 2026-12-12. They are list prices, not a quote. Neon and Vercel stay in every option, so their bills are not repeated here.

## Decision

Do not migrate production. Keep Render as the Java host until this comparison is accepted or rejected.

A shared cluster for Vettyou, Finantrac, Paarth, and later apps is a separate question. That proposal is ADR 0010. It is also Proposed, and it does not replace this decision.

The application is ready to run as two containers either on Render or on a managed cluster:

- `VETTYOU_ROLE=all` — current single process. This stays the default so today's Render service does not change behavior when it next deploys.
- `VETTYOU_ROLE=api` — HTTP only. Slow work is inserted into `work_items`.
- `VETTYOU_ROLE=worker` — claims `work_items` with `FOR UPDATE SKIP LOCKED`. No Redis, RabbitMQ, or Kafka.

If a split is wanted before a cluster, add a Render background worker on the same image and set the web service to `api`. Manifests under `deploy/kubernetes/` are a proposal for a later cluster. They are not applied.

## Comparison

| | Render, one service | Render web + worker | Managed Kubernetes (GKE Autopilot as the example) |
| --- | --- | --- | --- |
| What runs | One container, role `all` | Two containers, roles `api` and `worker` | Two deployments, same roles, plus a load balancer |
| List price for this shape | Free web tier, 512 MB, sleeps after idle. A paid web instance is $7/month (0.5 CPU, 512 MB) or $25/month (1 CPU, 2 GB). No separate worker. | Web at $7 or $25 plus a worker. Workers have no free tier. Smallest worker is $7/month (0.5 CPU, 512 MB). A modest pair is about $14–$32/month before bandwidth. | Control plane is $0.10 per cluster per hour, about $73 per 730 hours. One Autopilot or zonal cluster per billing account can be offset by a $74.40 monthly credit. Pod CPU and memory are extra. A published general-purpose rate cited for us-central1 is $0.0445 per vCPU-hour and $0.0049225 per GiB-hour. Two pods at 0.5 vCPU and 1 GiB for 730 hours are about $40 of pod compute before storage, load balancer, and egress. |
| Scalability | One instance. Render autoscaling needs a paid workspace. | Scale the worker count without scaling the API, each instance billed. | Horizontal pod autoscaler per deployment. The queue lets extra workers claim rows. |
| Availability | Free instance sleeps and restarts. Paid instance stays up but is still one process unless scaled. | API and worker fail separately. A worker crash does not drop the HTTP process. In-flight rows stay in Postgres. | Same split, plus the cluster replaces a dead pod. A regional control plane costs more than the free-tier credit covers. |
| Fault tolerance | In-memory work is lost on restart. Startup re-queues busy postings and tailor runs while role is `all`. | A crashed worker releases the row when the lease expires or the attempt fails. After `max_attempts` the row is `dead`. | Same queue behavior. A node failure is the cluster's problem. The database is still Neon, outside the cluster. |
| Resource use | API and model calls share one memory limit. | The worker can be the smaller box. The API does not hold the model calls. | You pay for pod requests, including idle requests. A too-large request wastes money. A too-small request gets throttled. |
| Maintenance | One service, one log stream, deploys from Git. | Two services, same image, two env blocks. | Cluster version, node or Autopilot upgrades, manifests, probes, secrets, ingress, and a registry. |
| Deploy complexity | Lowest. Already how production runs. | Add one Render service. Point both at the same image. Set `VETTYOU_ROLE`. | Highest. Build and push the image, create secrets, apply manifests, move DNS, keep Neon. |

## Alternatives considered

- Stay on one Render service forever. Enough while the free tier's sleep is acceptable. It does not isolate a long tailor run from the API.
- A second vector database, Kafka, or Redis. The queue is Postgres. ADR 0008 already keeps vectors in Postgres.
- Local kind or Minikube as the only Kubernetes. That was the old Phase 13. It does not answer whether a managed cluster should replace Render. The manifests can still be tried locally later. They are written for a real cluster.

## Consequences

- Shipping the queue does not change production until `VETTYOU_ROLE` is set or a second service is created.
- `docs/RENDER_CAPACITY.md` measured the tuned image at a 278 MB peak inside a 512 MB cap, including one PDF. Production stays on the free Render service. A later paid process is still not purchased.
- The next API boot applies migration V18 on whatever database `SPRING_DATASOURCE_URL` points at.
- Choosing Kubernetes later does not require an application rewrite. It requires the cost review in `docs/INFRASTRUCTURE_COMPARISON.md` and a status change on this ADR from Proposed to Accepted.
- Vercel continues to serve the Angular app. Neon continues to store the data. Neither moves in this decision.
