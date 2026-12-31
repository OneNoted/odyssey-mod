CREATE TEMP TABLE territory_owners (
    territory TEXT PRIMARY KEY CHECK (octet_length(territory) BETWEEN 1 AND 100),
    guild_uuid UUID,
    guild_name TEXT,
    guild_prefix TEXT,
    acquired_at TIMESTAMPTZ,
    observed_at TIMESTAMPTZ NOT NULL,
    CHECK ((guild_uuid IS NULL) = (guild_name IS NULL)
        AND (guild_uuid IS NULL) = (guild_prefix IS NULL))
);

CREATE TEMP SEQUENCE territory_list_tickets;
CREATE TEMP TABLE territory_list_watermark (
    singleton BOOLEAN PRIMARY KEY DEFAULT true CHECK (singleton),
    ticket BIGINT NOT NULL
);

CREATE TEMP TABLE territory_transitions (
    transition_id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    territory TEXT NOT NULL CHECK (octet_length(territory) BETWEEN 1 AND 100),
    change TEXT NOT NULL CHECK (change IN ('gain', 'loss', 'transfer')),
    previous_guild_uuid UUID,
    previous_guild_name TEXT,
    previous_guild_prefix TEXT,
    previous_guild_territories INTEGER CHECK (previous_guild_territories >= 0),
    current_guild_uuid UUID,
    current_guild_name TEXT,
    current_guild_prefix TEXT,
    current_guild_territories INTEGER CHECK (current_guild_territories >= 0),
    acquired_at TIMESTAMPTZ NOT NULL,
    observed_at TIMESTAMPTZ NOT NULL,
    delivery_state TEXT NOT NULL DEFAULT 'pending'
        CHECK (delivery_state IN ('pending', 'delivered', 'rejected')),
    delivery_attempts INTEGER NOT NULL DEFAULT 0 CHECK (delivery_attempts >= 0),
    next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    lease_until TIMESTAMPTZ,
    unconfirmed_since TIMESTAMPTZ,
    discord_message_id TEXT CHECK (discord_message_id ~ '^[1-9][0-9]{0,19}$'),
    terminal_at TIMESTAMPTZ,
    CHECK ((previous_guild_uuid IS NULL) = (previous_guild_name IS NULL)
        AND (previous_guild_uuid IS NULL) = (previous_guild_prefix IS NULL)
        AND (previous_guild_uuid IS NULL) = (previous_guild_territories IS NULL)),
    CHECK ((current_guild_uuid IS NULL) = (current_guild_name IS NULL)
        AND (current_guild_uuid IS NULL) = (current_guild_prefix IS NULL)
        AND (current_guild_uuid IS NULL) = (current_guild_territories IS NULL)),
    CHECK (previous_guild_uuid IS DISTINCT FROM current_guild_uuid),
    CHECK (change = 'gain' OR previous_guild_uuid IS NOT NULL),
    CHECK (change = 'loss' OR current_guild_uuid IS NOT NULL),
    CHECK ((delivery_state = 'pending') = (terminal_at IS NULL)),
    CHECK (delivery_state = 'delivered' OR discord_message_id IS NULL),
    CHECK (delivery_state <> 'delivered' OR discord_message_id IS NOT NULL)
);
CREATE INDEX territory_transitions_pending_idx
    ON territory_transitions (transition_id) WHERE delivery_state = 'pending';
ALTER TABLE territory_transitions
    ADD COLUMN alert_role_id TEXT CHECK (alert_role_id ~ '^[1-9][0-9]{0,19}$'),
    ADD COLUMN alert_allowed BOOLEAN,
    ADD CONSTRAINT territory_transitions_alert_on_loss
        CHECK (alert_role_id IS NULL OR change = 'loss'),
    ADD CONSTRAINT territory_transitions_alert_decided_with_role
        CHECK (alert_allowed IS NULL OR alert_role_id IS NOT NULL);

CREATE TEMP TABLE territory_alert_mentions (
    singleton BOOLEAN PRIMARY KEY DEFAULT true CHECK (singleton),
    transition_id BIGINT NOT NULL REFERENCES territory_transitions,
    attempted_at TIMESTAMPTZ NOT NULL
);
CREATE TEMP TABLE territory_ffa (
    territory TEXT PRIMARY KEY CHECK (octet_length(territory) BETWEEN 1 AND 100)
);


ALTER TABLE territory_owners ADD COLUMN location JSONB;

CREATE INDEX territory_transitions_message_idx ON territory_transitions (discord_message_id)
    WHERE discord_message_id IS NOT NULL;

ALTER TABLE territory_transitions ADD COLUMN map_section JSONB;

CREATE TEMP TABLE territory_guild_colors (
    guild_uuid UUID PRIMARY KEY,
    rgb INTEGER NOT NULL CHECK (rgb BETWEEN 0 AND 16777215)
);
ALTER TABLE territory_owners ADD COLUMN is_hq BOOLEAN;
ALTER TABLE territory_transitions
    ADD COLUMN previous_hq BOOLEAN,
    ADD COLUMN current_hq BOOLEAN,
    ADD COLUMN ffa_at_capture BOOLEAN;
ALTER TABLE territory_transitions ADD COLUMN previous_acquired_at TIMESTAMPTZ;
