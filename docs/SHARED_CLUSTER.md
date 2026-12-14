# Shared cluster proposal

Status: proposal. Nothing has been provisioned. ADR 0010 is Proposed. ADR 0009 still says Render is the Java host.

Neon keeps PostgreSQL. Vercel keeps the Angular apps. A cluster, if one is accepted later, runs container workloads only.

## Recommendation

Do not create the cluster. Three small applications on Render, each with a paid API and one background worker at $7, are about $42 a month in compute. Vettyou's tuned image peaked at 278 MB on a 512 MB cap, so the free Render service still fits that measured workload (`docs/RENDER_CAPACITY.md`). The lowest shared-cluster floor that can hold a realistic planning shape is about $84 a month on DigitalOcean before high availability, and about $142 a month of pod requests on GKE Autopilot before a load balancer. A shared cluster becomes the cheaper compute bill only after the Render fleet is large enough to cross the guidelines in ADR 0010. It also becomes one failure domain for every Liminal app.

The application side should continue. One image already selects its workload with `VETTYOU_ROLE`. That is the part that makes a later move possible without a rewrite.

## What runs where

```mermaid
flowchart TB
  subgraph edge [Unchanged]
    Vercel[Angular on Vercel]
    Neon[(Postgres on Neon, one project per app)]
  end
  subgraph render [Production today]
    ApiAll[Vettyou on Render, role all]
  end
  subgraph later [Proposed cluster, not created]
    Platform[platform namespace: ingress, Prometheus, Grafana]
    VettyouNs[vettyou namespace]
    FinantracNs[finantrac namespace]
    PaarthNs[paarth namespace]
  end
  Vercel -->|same-origin /api| ApiAll
  ApiAll --> Neon
  Vercel -.->|only after ADR 0010 is accepted| Platform
  Platform -.-> VettyouNs
  Platform -.-> FinantracNs
  Platform -.-> PaarthNs
  VettyouNs -.-> Neon
  FinantracNs -.-> Neon
  PaarthNs -.-> Neon
```

Inside the Vettyou namespace the same image is deployed once per role. Solid roles have handlers today. Reserved roles must stay at zero replicas until something enqueues their kind.

```mermaid
flowchart LR
  Api[api]
  Queue[(work_items)]
  Docs[documents]
  Resume[resume]
  Embed[embeddings reserved]
  Mail[mail reserved]
  Analytics[analytics reserved]
  Eval[eval reserved]
  Api -->|enqueue| Queue
  Queue --> Docs
  Queue --> Resume
  Queue -.-> Embed
  Queue -.-> Mail
  Queue -.-> Analytics
  Queue -.-> Eval
```

| Role | Kind | Handler today |
| --- | --- | --- |
| `api` | none | HTTP. Inserts `job-read` and tailor kinds when role is `api`. |
| `worker` | `job-read` and the three tailor kinds | Yes. This is the one extra Render service, if a split is wanted before a cluster. |
| `documents` | `job-read` | Yes. Posting read and match. |
| `resume` | `tailor-match`, `tailor-write`, `tailor-review` | Yes. |
| `embeddings` | `embed` | No. Embedding still runs inside tailor match. |
| `mail` | `mail-sync` | No. Sync still answers the HTTP request. Do not connect a real mailbox from a new worker. |
| `analytics` | `analytics` | No. |
| `eval` | `eval` | No. |

`all` does not use the queue. Render stays on `all` until ADR 0009 or 0010 is accepted.

An expired `running` lease is put back to `queued`, or `dead` if `attempts` already reached `max_attempts`. A rolling deploy can stop claiming before shutdown. In-flight work keeps the row until it finishes or the two-minute lease expires.

## Isolation on a shared cluster

Each application gets its own namespace, resource quota, limit range, network policy, service account per workload, and secret. Tokens for the Kubernetes API are not mounted into the pods. The app does not call the Kubernetes API.

Network policy for Vettyou denies ingress from other application namespaces and denies egress to private cluster addresses except DNS. Egress on 443, 5432, and 993 is allowed so OpenAI, Neon, and IMAP work. That policy is untested. Do not apply it until probes still pass on a throwaway cluster.

Namespaces are not a boundary against a cluster administrator or a container escape. Finantrac and Paarth use their own Neon projects and database roles. A Vettyou secret must not contain their connection strings.

A worker is trusted platform code. It claims the next row of its kind for any account. The payload is an id. The handler loads that account's rows and no other account's. `forUser` remains the account-scoped read.

## Connection and rate limits

Spring Boot's pool defaults to 10 connections per process. `DB_POOL_SIZE` overrides it. Production JDBC to Neon is direct. Neon sets `max_connections` from compute size: a 0.25 CU compute allows 112, of which 7 are reserved, leaving 105 for the application. The pooler accepts up to 10,000 client connections and is a separate hostname. Those figures are from Neon docs checked on 2026-12-13.

Seven Vettyou processes at the default pool are 70 direct connections. Two more apps with an API and a worker are 40 more. That sum exceeds a 0.25 CU compute. Before raising replica counts, either raise the Neon compute or point app pods at the pooler and run Flyway from one migrator on the direct URL. Transaction-mode pooling can break Flyway's session lock, so every replica must not migrate through the pooler.

`OpenAiClient` holds one in-process lock so calls on a single pod do not overlap. A second resume pod is a second concurrent call. Resume replicas stay at 1 until measured traffic shows spare provider capacity. The same cap applies to embedding calls, which today share the tailor path.

KEDA, if it is installed later, scales on queue depth with `maxReplicaCount` set by those two limits, not by CPU. CPU-based horizontal pod autoscaling fits the API. It does not fit a worker that is waiting on a model call. Cluster autoscaling is a node-pool feature of the provider and belongs in the platform repository. None of these are installed.

## Providers

Checked 2026-12-13. Recheck before spending. Load balancers, disks, NAT, and egress are extra unless the row says they are included. Neon and Vercel are the same in every row and are omitted.

| Provider | Control plane | What else is required | Notes for a shared production cluster |
| --- | --- | --- | --- |
| Render, no cluster | none | Each service is its own compute plan | Current host. Free web sleeps. Workers have no free plan. |
| GKE Autopilot | $0.10 per cluster per hour, about $73 per 730 hours. One Autopilot or zonal cluster per billing account can be offset by a $74.40 monthly credit. Regional clusters are not covered. | Pod CPU, memory, and ephemeral storage. A load balancer is extra. | Google manages nodes. You still upgrade Kubernetes, write policy, and pay for requested resources while pods are idle. |
| Amazon EKS | $0.10 per cluster per hour on standard support, about $73 per 730 hours. Extended support is $0.60 per cluster per hour, about $438. | EC2 nodes, disk, usually a NAT gateway, and a load balancer | Kubernetes 1.34 left standard support on 2026-12-02. The default upgrade policy bills extended support. A new cluster should be 1.35 or newer with the standard upgrade policy. |
| DigitalOcean Kubernetes | $0. High availability for the control plane is $40 per month. | Droplet nodes and a load balancer at $12 per month | Smallest published node on the Kubernetes page starts at $12. Basic nodes are shared CPU. |
| Azure Kubernetes Service | Free tier is $0 and has no financially backed SLA. Microsoft recommends it under 10 nodes. Standard is about $0.10 per cluster per hour for the SLA. | The VM node pool. This note does not quote a VM SKU. | Add the VM price from the Azure calculator before comparing AKS with a number. |

## Cost of the shapes that exist or are proposed

Render prices are from Render's pricing page and compute-plan docs: `0.5c-512mb` is $7 per month, `1c-2g` is $25, workers start at $7, and the Hobby workspace is $0. A Pro workspace is $25 plus compute. A 2026-10-22 review of that page lists horizontal autoscaling as a Pro feature. Confirm that line on the pricing page before relying on it.

The Kubernetes numbers use a planning shape, not measured usage. Requests below are the ones used for the arithmetic. They are smaller than the sample manifests, which ask for 500m and 1Gi on the API and the generic worker and would cost more.

Planning requests:

- Platform: 0.5 vCPU and 2 GiB for an ingress controller, Prometheus, and Grafana.
- Each other app: API 0.25 vCPU and 0.5 GiB, one worker 0.5 vCPU and 1 GiB.
- Vettyou split, evaluation scaled to zero: API 0.25 / 0.5 GiB, resume 0.5 / 1 GiB, embeddings 0.25 / 0.5 GiB, documents 0.25 / 0.5 GiB, mail 0.1 / 0.25 GiB, analytics 0.1 / 0.25 GiB.

That is 3.45 vCPU and 8 GiB, plus about 13 pods for ephemeral storage.

| Shape | Monthly compute, list price | What is missing from the number |
| --- | --- | --- |
| Vettyou on the free Render web service | $0 | It sleeps. In-memory sessions die on sleep. |
| Vettyou API at $7, no extra worker | $7 | Jobs share the API process. |
| Vettyou API and one worker, both $7 | $14 | The worker claims resume and document kinds. |
| Vettyou API and one worker, both $25 | $50 | More memory for model calls. |
| Seven Vettyou roles, each a $7 Render service | $49 | Reserved roles would bill while idle. Do not create those services yet. |
| Three apps, each an API and a worker at $7 | $42 | This is the honest "several products" Render bill. |
| Three apps, each an API and a worker at $25 | $150 | The first cost gate in ADR 0010. |
| GKE Autopilot, planning shape, us-central1 rates | about $142 of pod requests | 3.45 vCPU × $0.0445 × 730 = $112.07. 8 GiB × $0.0049225 × 730 = $28.75. 13 GiB ephemeral × $0.0001389 × 730 = $1.32. Control plane is $73, covered only if the $74.40 credit applies. Load balancer and egress are extra. Rates were cited from Google's page by the DevZero note updated 2026-12-12. |
| EKS, two `t3.large` in us-west-2, standard support | about $194 | Nodes 2 × $0.0832 × 730 = $121.47, plus $73 control plane. Disk, NAT, and a load balancer are extra. Three nodes for three availability zones are about $255 before those extras. |
| DOKS, three 4 GiB / 2 vCPU basic nodes | $84 | 3 × $24 nodes + $12 load balancer. Control plane $0. 12 GiB of node memory is tight once daemonsets reserve memory. High availability is $40 more. |
| DOKS, three 8 GiB / 4 vCPU basic nodes | $156 | 3 × $48 + $12. Shared CPU. This is the shape that actually fits 8 GiB of requests with room for system pods. |
| AKS Free plus a node pool | control plane $0, nodes not quoted | Add the VM SKU. Standard control plane adds about $73. No financial SLA on Free. |

A shared cluster does not win on money against the $42 Render shape. It can win against the $150 shape, and DigitalOcean is the only option in this table whose comfortable node bill ($156) is near that gate rather than well above it. GKE and EKS add a control plane and still bill the nodes or the pod requests. The operational cost is the part the table cannot price: upgrades, network policy, quotas, and a bad deploy that takes every namespace down together.

## What the cluster would contain

These stay unapplied. Files under `deploy/kubernetes/` are the Vettyou namespace contract. They are not a cluster.

- Deployments for `api`, and either one `worker` or the split roles. Never both. Rolling update, `maxUnavailable: 0` on the API, `terminationGracePeriodSeconds: 30`.
- Readiness and liveness on `GET /api/v1/health`.
- Horizontal pod autoscaling on the API at 70% CPU, minimum 2, maximum 6. That maximum is a guess until connection use is measured. Do not raise it past the Neon gate.
- Resource requests and limits on every container.
- A resource quota so Vettyou cannot schedule the node pool away from the other apps.
- A default network policy as described above.
- One service account per workload, without a Kubernetes API token.
- Graceful shutdown is already in the Spring Boot process: `server.shutdown=graceful`, and the poller stops claiming on destroy.

Not in this repo, and not installed:

- Terraform for the cluster, node pool, and ingress address.
- Helm for ingress-nginx or an equivalent, cert-manager, Prometheus, Grafana, and, only after gate 2, KEDA.
- Cluster autoscaler or the provider's node autoscaler.
- A CI job with cluster-admin credentials.

Example only. Do not apply. KEDA is not installed. The query would count queued resume kinds. The max stays 1 until gate 5.

```yaml
apiVersion: keda.sh/v1alpha1
kind: ScaledObject
metadata:
  name: vettyou-resume
  namespace: vettyou
spec:
  scaleTargetRef:
    name: vettyou-resume
  minReplicaCount: 1
  maxReplicaCount: 1
  triggers:
    - type: postgresql
      metadata:
        query: SELECT count(*) FROM work_items WHERE status = 'queued' AND kind IN ('tailor-match', 'tailor-write', 'tailor-review')
        targetQueryValue: "5"
```

Prometheus and Grafana would live in the `platform` namespace and scrape metrics the apps already expose. Vettyou does not yet export a work-queue metric. Do not add a metrics stack in this repository. Centralized logs are the provider's log agent or a later platform chart. Application logs must keep mailbox bodies, resume text, and secrets out of the line. That rule already applies on Render.

## Migration

1. Leave production on Render, role `all`. Vercel and Neon stay.
2. If a long tailor run is hurting the API, add one Render background worker with `VETTYOU_ROLE=worker` and set the web service to `api`. Watch rows move from `queued` to `done`. This is ADR 0009, not a cluster.
3. Split that worker into `resume` and `documents` only when one of those kinds dominates the queue. Do not create Render services for reserved kinds.
4. When gate 1 is close, create the private `liminal-platform` repository. Terraform creates a non-production cluster. Helm in that repo installs ingress and, when you want them, Prometheus and Grafana.
5. Apply the Vettyou namespace, quota, accounts, and network policy to that cluster. Point the image at a database that is not production Neon.
6. Run the checks in gates 4, 5, and 6.
7. Move a staging hostname. Register an account, paste a posting, and tailor it.
8. Production DNS moves last, one app at a time. The other apps stay on Render until their own staging check passes.
9. Rollback is the Render service with `VETTYOU_ROLE=all`. Queue rows remain in Neon.

## Repository split

Yes. The cluster should live in its own private Git repository once you decide to build it. Not before.

| Repository | Holds | Credential |
| --- | --- | --- |
| `liminal-platform` | Terraform, addon Helm charts, namespace baselines, upgrade runbook | Cluster admin. Used by the people who run the cluster. |
| `vettyou`, and later `finantrac` and `paarth` | Application image, Dockerfile, and the workload manifests or Helm values for that namespace | A token that can change only that namespace. |

Putting Terraform in the Vettyou repo would let an application deploy change the node pool or another app's namespace. The manifests in `deploy/kubernetes/` stay here as the contract the platform repo will apply. They are not applied from this repo today.
