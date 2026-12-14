ALTER TABLE work_items
    ADD COLUMN started_at TIMESTAMPTZ,
    ADD COLUMN finished_at TIMESTAMPTZ;

CREATE INDEX work_items_finished_idx ON work_items (finished_at DESC) WHERE finished_at IS NOT NULL;

-- One row per in-flight provider call. A dead process loses the row when expires_at passes.
CREATE TABLE provider_holds (
    id UUID PRIMARY KEY,
    name TEXT NOT NULL,
    holder TEXT NOT NULL,
    expires_at TIMESTAMPTZ NOT NULL
);

CREATE INDEX provider_holds_name_idx ON provider_holds (name, expires_at);

-- Process telemetry. No account id, payload, or message body.
CREATE TABLE process_samples (
    id UUID PRIMARY KEY,
    instance_id TEXT NOT NULL,
    role TEXT NOT NULL,
    heap_used_bytes BIGINT NOT NULL,
    heap_max_bytes BIGINT NOT NULL,
    rss_bytes BIGINT,
    cpu_load DOUBLE PRECISION,
    pool_active INTEGER NOT NULL,
    pool_idle INTEGER NOT NULL,
    pool_waiting INTEGER NOT NULL,
    pool_max INTEGER NOT NULL,
    in_flight INTEGER NOT NULL,
    sampled_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX process_samples_recent_idx ON process_samples (sampled_at DESC);
