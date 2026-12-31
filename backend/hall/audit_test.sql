CREATE TEMP TABLE audit_log_settings (
    guild_id TEXT PRIMARY KEY CHECK (guild_id ~ '^[1-9][0-9]{0,19}$'),
    disabled_categories TEXT[] NOT NULL DEFAULT '{}'::TEXT[]
        CHECK (array_position(disabled_categories, NULL) IS NULL
            AND COALESCE(array_length(disabled_categories, 1), 0) <= 32),
    ignored_channel_ids TEXT[] NOT NULL DEFAULT '{}'::TEXT[]
        CHECK (array_position(ignored_channel_ids, NULL) IS NULL
            AND COALESCE(array_length(ignored_channel_ids, 1), 0) <= 128),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TEMP TABLE audit_message_cache (
    message_id TEXT PRIMARY KEY CHECK (message_id ~ '^[1-9][0-9]{0,19}$'),
    channel_id TEXT NOT NULL CHECK (channel_id ~ '^[1-9][0-9]{0,19}$'),
    author_id TEXT NOT NULL CHECK (author_id ~ '^[1-9][0-9]{0,19}$'),
    author_name TEXT NOT NULL CHECK (octet_length(author_name) BETWEEN 1 AND 256),
    author_avatar_url TEXT,
    author_is_bot BOOLEAN NOT NULL DEFAULT false,
    webhook_id TEXT CHECK (webhook_id IS NULL OR webhook_id ~ '^[1-9][0-9]{0,19}$'),
    content TEXT NOT NULL DEFAULT '',
    attachments JSONB NOT NULL DEFAULT '[]'::JSONB,
    stickers TEXT[] NOT NULL DEFAULT '{}'::TEXT[],
    reply_to_message_id TEXT CHECK (
        reply_to_message_id IS NULL OR reply_to_message_id ~ '^[1-9][0-9]{0,19}$'
    ),
    created_at TIMESTAMPTZ NOT NULL,
    edited_at TIMESTAMPTZ,
    cached_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX audit_message_cache_channel_idx ON audit_message_cache (channel_id);
CREATE INDEX audit_message_cache_cached_at_idx ON audit_message_cache (cached_at);


CREATE TEMP TABLE audit_log_events (
    event_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    occurred_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    category TEXT NOT NULL CHECK (category IN (
        'messages', 'reactions', 'members', 'moderation', 'voice', 'channels',
        'roles', 'server', 'invites', 'webhooks', 'emojis', 'automod', 'events', 'polls'
    )),
    event_type TEXT NOT NULL CHECK (event_type ~ '^[a-z][a-z0-9_]{0,63}$'),
    actor_user_id TEXT CHECK (
        actor_user_id IS NULL OR actor_user_id ~ '^[1-9][0-9]{0,19}$'
    ),
    target_user_id TEXT CHECK (
        target_user_id IS NULL OR target_user_id ~ '^[1-9][0-9]{0,19}$'
    ),
    channel_id TEXT CHECK (
        channel_id IS NULL OR channel_id ~ '^[1-9][0-9]{0,19}$'
    ),
    message_id TEXT CHECK (
        message_id IS NULL OR message_id ~ '^[1-9][0-9]{0,19}$'
    ),
    summary TEXT NOT NULL CHECK (octet_length(summary) BETWEEN 1 AND 512),
    payload JSONB NOT NULL,
    delivery_state TEXT NOT NULL DEFAULT 'pending'
        CHECK (delivery_state IN ('pending', 'delivered', 'rejected')),
    delivery_attempts INTEGER NOT NULL DEFAULT 0 CHECK (delivery_attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_until TIMESTAMPTZ,
    discord_message_id TEXT CHECK (
        discord_message_id IS NULL OR discord_message_id ~ '^[1-9][0-9]{0,19}$'
    ),
    terminal_at TIMESTAMPTZ,
    CHECK ((delivery_state = 'pending') = (terminal_at IS NULL)),
    CHECK (delivery_state = 'delivered' OR discord_message_id IS NULL),
    CHECK (delivery_state <> 'delivered' OR discord_message_id IS NOT NULL)
);
CREATE INDEX audit_log_events_pending_idx
    ON audit_log_events (event_id)
    WHERE delivery_state = 'pending';
CREATE INDEX audit_log_events_occurred_at_idx ON audit_log_events (occurred_at DESC);
CREATE INDEX audit_log_events_category_idx ON audit_log_events (category, occurred_at DESC);
CREATE INDEX audit_log_events_actor_idx
    ON audit_log_events (actor_user_id, occurred_at DESC)
    WHERE actor_user_id IS NOT NULL;
CREATE INDEX audit_log_events_target_idx
    ON audit_log_events (target_user_id, occurred_at DESC)
    WHERE target_user_id IS NOT NULL;
CREATE INDEX audit_log_events_channel_idx
    ON audit_log_events (channel_id, occurred_at DESC)
    WHERE channel_id IS NOT NULL;
CREATE TEMP TABLE audit_attachment_cache (
    attachment_id TEXT PRIMARY KEY CHECK (attachment_id ~ '^[1-9][0-9]{0,19}$'),
    message_id TEXT NOT NULL CHECK (message_id ~ '^[1-9][0-9]{0,19}$'),
    channel_id TEXT NOT NULL CHECK (channel_id ~ '^[1-9][0-9]{0,19}$'),
    filename TEXT NOT NULL CHECK (octet_length(filename) BETWEEN 1 AND 256),
    content_type TEXT,
    size_bytes BIGINT NOT NULL CHECK (size_bytes >= 0),
    sha256 TEXT CHECK (sha256 IS NULL OR sha256 ~ '^[0-9a-f]{64}$'),
    data BYTEA,
    skip_reason TEXT CHECK (
        skip_reason IS NULL OR skip_reason IN (
            'blocked_file_type', 'too_large', 'message_budget_exceeded',
            'untrusted_url', 'fetch_failed'
        )
    ),
    retained_for_delivery BOOLEAN NOT NULL DEFAULT false,
    cached_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK ((data IS NULL) <> (skip_reason IS NULL))
);
CREATE INDEX audit_attachment_cache_message_idx ON audit_attachment_cache (message_id);
CREATE INDEX audit_attachment_cache_cached_at_idx
    ON audit_attachment_cache (cached_at)
    WHERE NOT retained_for_delivery;
ALTER TABLE audit_message_cache ADD COLUMN poll JSONB;
ALTER TABLE audit_log_events
    ADD COLUMN source_channel_id TEXT CHECK (
        source_channel_id IS NULL OR source_channel_id ~ '^[1-9][0-9]{0,19}$'
    ),
    ADD COLUMN actor_inferred BOOLEAN NOT NULL DEFAULT false,
    ADD CONSTRAINT audit_inferred_actor_present CHECK (NOT actor_inferred OR actor_user_id IS NOT NULL);

CREATE INDEX audit_log_events_source_channel_idx
    ON audit_log_events (source_channel_id, occurred_at DESC)
    WHERE source_channel_id IS NOT NULL;
