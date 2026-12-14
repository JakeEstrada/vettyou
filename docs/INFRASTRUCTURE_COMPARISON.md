# API and worker hosting

Status: proposal. Nothing in production has been moved. Read ADR 0009 with this note.

Prices were taken on 2026-12-13 from Render's pricing page and compute-plan docs, and from Google's Kubernetes Engine pricing page as quoted by the DevZero GKE note updated 2026-12-12. Recheck them before spending money. Neon and Vercel are the same in all three columns.

## The three shapes

**Render, one service.** The container that is live today. `VETTYOU_ROLE` defaults to `all`, so HTTP and background jobs share the process. The free web plan sleeps. A paid web plan lists at $7/month for 0.5 CPU and 512 MB, or $25/month for 1 CPU and 2 GB. The tuned image peaked at 278 MB inside a 512 MB cap, including one PDF, so the free plan still fits that workload. See `docs/RENDER_CAPACITY.md`.

**Render, web plus a background worker.** Same image twice. The web service uses `VETTYOU_ROLE=api`. The worker uses `VETTYOU_ROLE=worker` and claims `work_items`. Workers have no free tier. Each copy wants the 2 GB plan, about $50 a month for the pair, after the queue guideline says a second process is worth it.

**Managed Kubernetes.** GKE Autopilot is the example, not a commitment to Google. The control plane is $0.10 per cluster per hour (about $73 for 730 hours). One Autopilot or zonal cluster per billing account can use a $74.40 monthly credit against that fee. Pod CPU and memory are still billed. At the cited general-purpose rates ($0.0445 per vCPU-hour and $0.0049225 per GiB-hour), two pods requesting 0.5 vCPU and 1 GiB each cost about $40 per 730 hours before ephemeral storage, a load balancer, and egress. A regional cluster does not get that credit. Other managed Kubernetes products have their own control-plane and node prices. Use this column as a floor, not a bid.

## What improves as you move right

The queue, not the cluster, is what makes a crashed job restartable. Kubernetes adds pod replacement, a horizontal pod autoscaler, and separate replica counts. Render's paid worker already gives a separate process and a restart. The cluster is worth it when one worker is not enough, or when deploys need rolling updates the Render service does not give you.

## What gets worse

A cluster adds upgrades, manifests, image registry, secrets, probes, and a load balancer. Idle pod requests still cost money. The free Render service costs less and does less. Splitting onto two Render services is the smaller operational step.

## Recommendation while this stays Proposed

Keep the live API on Render with role `all` until you accept a split. The first split, if you want one, is a Render worker, not a cluster. Revisit Kubernetes when the worker's queue depth or the single-instance restart behavior is the actual problem. Do not point a cluster at production Neon as an experiment.

A shared cluster for more than one Liminal application is priced in `docs/SHARED_CLUSTER.md` and decided, still as a proposal, in ADR 0010. The short version: three apps with a $7 API and a $7 worker are about $42 a month, and that is less than the smallest shared cluster that can hold them.
