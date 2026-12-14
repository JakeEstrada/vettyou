# Proposed manifests

Do not apply these files. ADR 0010 is Proposed. Do not point them at Neon or at www.vettyou.com.

The image is `backend/Dockerfile`. `VETTYOU_ROLE` selects the workload. Production on Render stays `all`.

Apply at most one worker shape:

- `worker.yaml` is one background process. It claims posting reads and tailor jobs. This matches a single Render background worker.
- `workloads.yaml` splits resume and documents, and keeps embeddings, mail, analytics, and evaluation at zero replicas. Those four kinds have no handler yet.

`namespace.yaml` is the Vettyou slice of a shared cluster: quota, limit range, service accounts, and a default network policy. Finantrac and Paarth would get the same kinds of objects in their own namespaces. Those namespaces are not defined here.

The network policy is untested. Probes and DNS can break if it is applied as-is. Try it only on a throwaway cluster.

Secrets are created out of band. They are not in this folder. Each application has its own secret and its own Neon project.

Terraform, Helm addons, Prometheus, Grafana, KEDA, and the cluster autoscaler belong in a separate private repository, `liminal-platform`, and only after ADR 0010 is accepted. This folder stays the Vettyou workload contract.

## Later migration

The steps are in `docs/SHARED_CLUSTER.md`. Rollback is the Render service with `VETTYOU_ROLE=all`.
