-- Limmy chats and project folders stay on this account. They do not write the Career Library.

CREATE TABLE limmy_projects (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    name TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX limmy_projects_user_id_idx ON limmy_projects (user_id);

CREATE TABLE limmy_threads (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    project_id UUID REFERENCES limmy_projects (id) ON DELETE SET NULL,
    title TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX limmy_threads_user_id_idx ON limmy_threads (user_id);
CREATE INDEX limmy_threads_project_id_idx ON limmy_threads (project_id);

CREATE TABLE limmy_messages (
    id UUID PRIMARY KEY,
    user_id UUID NOT NULL REFERENCES users (id) ON DELETE CASCADE,
    thread_id UUID NOT NULL REFERENCES limmy_threads (id) ON DELETE CASCADE,
    from_role TEXT NOT NULL,
    body TEXT NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT limmy_messages_from_role_check CHECK (from_role IN ('you', 'limmy'))
);

CREATE INDEX limmy_messages_thread_id_idx ON limmy_messages (thread_id);
CREATE INDEX limmy_messages_user_id_idx ON limmy_messages (user_id);
