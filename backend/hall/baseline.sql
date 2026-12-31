CREATE SEQUENCE territory_list_tickets;

CREATE TABLE application_answers (
    application_id uuid NOT NULL,
    question_key text NOT NULL,
    value jsonb NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT application_answers_pkey PRIMARY KEY (application_id, question_key)
);

CREATE TABLE application_events (
    id bigint GENERATED ALWAYS AS IDENTITY,
    application_id uuid,
    kind text NOT NULL,
    actor_id text,
    data jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT application_events_actor_id_check CHECK ((actor_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT application_events_pkey PRIMARY KEY (id)
);

CREATE TABLE application_form_drafts (
    track text NOT NULL,
    base_version integer NOT NULL,
    definition jsonb NOT NULL,
    CONSTRAINT application_form_drafts_pkey PRIMARY KEY (track)
);

CREATE TABLE application_forms (
    track text NOT NULL,
    version integer NOT NULL,
    definition jsonb NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    created_by text,
    CONSTRAINT application_forms_created_by_check CHECK ((created_by ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT application_forms_pkey PRIMARY KEY (track, version),
    CONSTRAINT application_forms_version_check CHECK ((version > 0))
);

CREATE TABLE application_outcomes (
    application_id uuid NOT NULL,
    review_cycle integer NOT NULL,
    role_retry_at timestamp with time zone,
    role_attempts integer DEFAULT 0 NOT NULL,
    role_settings_revision bigint,
    invite_message_id text,
    invite_confirmed boolean DEFAULT false NOT NULL,
    presence_checked_at timestamp with time zone,
    presence_failures integer DEFAULT 0 NOT NULL,
    online_since timestamp with time zone,
    online_server text,
    slot_open_since timestamp with time zone,
    ready_windows jsonb DEFAULT '{}'::jsonb NOT NULL,
    CONSTRAINT application_outcomes_pkey PRIMARY KEY (application_id, review_cycle)
);

CREATE TABLE application_page_inputs (
    application_id uuid NOT NULL,
    page integer NOT NULL,
    answers jsonb NOT NULL,
    CONSTRAINT application_page_inputs_pkey PRIMARY KEY (application_id, page)
);

CREATE TABLE application_panels (
    channel_id text NOT NULL,
    message_id text NOT NULL,
    CONSTRAINT application_panels_pkey PRIMARY KEY (channel_id)
);

CREATE TABLE application_reminders (
    application_id uuid NOT NULL,
    reminder text NOT NULL,
    round integer NOT NULL,
    sent_at timestamp with time zone DEFAULT now() NOT NULL,
    delivered boolean DEFAULT false NOT NULL,
    posted_message_id text,
    rejections integer DEFAULT 0 NOT NULL,
    first_claimed_at timestamp with time zone DEFAULT now() NOT NULL,
    marker integer GENERATED ALWAYS AS IDENTITY (START WITH 1000000),
    CONSTRAINT application_reminders_pkey PRIMARY KEY (application_id, reminder, round),
    CONSTRAINT application_reminders_reminder_check CHECK (((char_length(reminder) >= 1) AND (char_length(reminder) <= 64))),
    CONSTRAINT application_reminders_round_check CHECK ((round >= 0))
);

CREATE TABLE application_review_inputs (
    application_id uuid NOT NULL,
    review_cycle integer NOT NULL,
    actor_id text NOT NULL,
    action text NOT NULL,
    note text NOT NULL,
    choice text,
    share boolean NOT NULL,
    CONSTRAINT application_review_inputs_pkey PRIMARY KEY (application_id, review_cycle, actor_id, action)
);

CREATE TABLE application_settings (
    singleton boolean DEFAULT true NOT NULL,
    revision bigint DEFAULT 0 NOT NULL,
    document jsonb NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_by text,
    card_layout_version integer DEFAULT 0 NOT NULL,
    CONSTRAINT application_settings_pkey PRIMARY KEY (singleton),
    CONSTRAINT application_settings_revision_check CHECK ((revision >= 0)),
    CONSTRAINT application_settings_singleton_check CHECK (singleton),
    CONSTRAINT application_settings_updated_by_check CHECK ((updated_by ~ '^[1-9][0-9]{0,19}$'::text))
);

CREATE TABLE application_votes (
    application_id uuid NOT NULL,
    voter_id text NOT NULL,
    vote text,
    cleared_vote text,
    voted_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT application_votes_check CHECK (((vote IS NULL) <> (cleared_vote IS NULL))),
    CONSTRAINT application_votes_cleared_vote_check CHECK ((cleared_vote = ANY (ARRAY['up'::text, 'down'::text]))),
    CONSTRAINT application_votes_pkey PRIMARY KEY (application_id, voter_id),
    CONSTRAINT application_votes_vote_check CHECK ((vote = ANY (ARRAY['up'::text, 'down'::text]))),
    CONSTRAINT application_votes_voter_id_check CHECK ((voter_id ~ '^[1-9][0-9]{0,19}$'::text))
);

CREATE TABLE applications (
    id uuid DEFAULT gen_random_uuid() NOT NULL,
    track text NOT NULL,
    form_version integer NOT NULL,
    discord_user_id text NOT NULL,
    state text DEFAULT 'draft'::text NOT NULL,
    lane text,
    minecraft_username text,
    minecraft_uuid uuid,
    profile jsonb,
    profile_fetched_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    submitted_at timestamp with time zone,
    queued_at timestamp with time zone,
    decided_at timestamp with time zone,
    invite_sent_at timestamp with time zone,
    joined_at timestamp with time zone,
    withdrawn_at timestamp with time zone,
    expired_at timestamp with time zone,
    decision text,
    decided_by text,
    decline_reason text,
    decline_note text,
    decline_shared boolean DEFAULT false NOT NULL,
    invite_sent_by text,
    applicant_thread_id text,
    status_message_id text,
    staff_channel_id text,
    staff_message_id text,
    staff_thread_id text,
    revision bigint DEFAULT 1 NOT NULL,
    review_cycle integer DEFAULT 0 NOT NULL,
    applicant_rendered_revision bigint DEFAULT 0 NOT NULL,
    staff_rendered_revision bigint DEFAULT 0 NOT NULL,
    roles_applied_at timestamp with time zone,
    role_grant_error text,
    staff_refresh_at timestamp with time zone,
    background_message_id text,
    status_content jsonb,
    background_content jsonb,
    last_staff_edit bigint DEFAULT 0 NOT NULL,
    member_left boolean DEFAULT false NOT NULL,
    member_joined_at bigint,
    membership_checked_at timestamp with time zone,
    threads_closed boolean DEFAULT false NOT NULL,
    closed_cycle integer,
    closed_state text,
    private_nonce text,
    private_parent text,
    staff_nonce text,
    staff_pending_since timestamp with time zone,
    queue_position bigint,
    delivered_revision bigint DEFAULT 0 NOT NULL,
    member_display_name text,
    member_avatar text,
    player_card_filename text,
    player_card_attachment text,
    answer_posts jsonb DEFAULT '[]'::jsonb NOT NULL,
    applicant_answer_posts jsonb DEFAULT '[]'::jsonb NOT NULL,
    input_answers jsonb,
    input_revision bigint DEFAULT 0 NOT NULL,
    input_picks jsonb DEFAULT '{}'::jsonb NOT NULL,
    CONSTRAINT applications_applicant_thread_id_check CHECK ((applicant_thread_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT applications_check CHECK (((applicant_rendered_revision >= 0) AND (applicant_rendered_revision <= revision))),
    CONSTRAINT applications_check1 CHECK (((staff_rendered_revision >= 0) AND (staff_rendered_revision <= revision))),
    CONSTRAINT applications_check2 CHECK (((state = 'queued'::text) = (lane IS NOT NULL))),
    CONSTRAINT applications_decided_by_check CHECK ((decided_by ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT applications_decision_check CHECK ((decision = ANY (ARRAY['invite'::text, 'accept'::text, 'priority_queue'::text, 'guild_queue'::text, 'reject'::text]))),
    CONSTRAINT applications_discord_user_id_check CHECK ((discord_user_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT applications_invite_sent_by_check CHECK ((invite_sent_by ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT applications_lane_check CHECK ((lane = ANY (ARRAY['priority'::text, 'guild'::text]))),
    CONSTRAINT applications_pkey PRIMARY KEY (id),
    CONSTRAINT applications_review_cycle_check CHECK ((review_cycle >= 0)),
    CONSTRAINT applications_revision_check CHECK ((revision > 0)),
    CONSTRAINT applications_staff_channel_id_check CHECK ((staff_channel_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT applications_staff_message_id_check CHECK ((staff_message_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT applications_staff_thread_id_check CHECK ((staff_thread_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT applications_state_check CHECK ((state = ANY (ARRAY['draft'::text, 'submitted'::text, 'queued'::text, 'accepted'::text, 'invited'::text, 'joined'::text, 'declined'::text, 'withdrawn'::text, 'expired'::text]))),
    CONSTRAINT applications_status_message_id_check CHECK ((status_message_id ~ '^[1-9][0-9]{0,19}$'::text))
);

CREATE TABLE audit_attachment_cache (
    attachment_id text NOT NULL,
    message_id text NOT NULL,
    channel_id text NOT NULL,
    filename text NOT NULL,
    content_type text,
    size_bytes bigint NOT NULL,
    sha256 text,
    data bytea,
    skip_reason text,
    retained_for_delivery boolean DEFAULT false NOT NULL,
    cached_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT audit_attachment_cache_attachment_id_check CHECK ((attachment_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT audit_attachment_cache_channel_id_check CHECK ((channel_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT audit_attachment_cache_check CHECK (((data IS NULL) <> (skip_reason IS NULL))),
    CONSTRAINT audit_attachment_cache_filename_check CHECK (((octet_length(filename) >= 1) AND (octet_length(filename) <= 256))),
    CONSTRAINT audit_attachment_cache_message_id_check CHECK ((message_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT audit_attachment_cache_pkey PRIMARY KEY (attachment_id),
    CONSTRAINT audit_attachment_cache_sha256_check CHECK (((sha256 IS NULL) OR (sha256 ~ '^[0-9a-f]{64}$'::text))),
    CONSTRAINT audit_attachment_cache_size_bytes_check CHECK ((size_bytes >= 0)),
    CONSTRAINT audit_attachment_cache_skip_reason_check CHECK (((skip_reason IS NULL) OR (skip_reason = ANY (ARRAY['blocked_file_type'::text, 'too_large'::text, 'message_budget_exceeded'::text, 'untrusted_url'::text, 'fetch_failed'::text]))))
);

CREATE TABLE audit_log_events (
    event_id bigint GENERATED ALWAYS AS IDENTITY,
    occurred_at timestamp with time zone DEFAULT now() NOT NULL,
    category text NOT NULL,
    event_type text NOT NULL,
    actor_user_id text,
    target_user_id text,
    channel_id text,
    message_id text,
    summary text NOT NULL,
    payload jsonb NOT NULL,
    delivery_state text DEFAULT 'pending'::text NOT NULL,
    delivery_attempts integer DEFAULT 0 NOT NULL,
    next_attempt_at timestamp with time zone DEFAULT now() NOT NULL,
    lease_until timestamp with time zone,
    discord_message_id text,
    terminal_at timestamp with time zone,
    source_channel_id text,
    actor_inferred boolean DEFAULT false NOT NULL,
    CONSTRAINT audit_inferred_actor_present CHECK (((NOT actor_inferred) OR (actor_user_id IS NOT NULL))),
    CONSTRAINT audit_log_events_actor_user_id_check CHECK (((actor_user_id IS NULL) OR (actor_user_id ~ '^[1-9][0-9]{0,19}$'::text))),
    CONSTRAINT audit_log_events_category_check CHECK ((category = ANY (ARRAY['messages'::text, 'reactions'::text, 'members'::text, 'moderation'::text, 'voice'::text, 'channels'::text, 'roles'::text, 'server'::text, 'invites'::text, 'webhooks'::text, 'emojis'::text, 'automod'::text, 'events'::text, 'polls'::text]))),
    CONSTRAINT audit_log_events_channel_id_check CHECK (((channel_id IS NULL) OR (channel_id ~ '^[1-9][0-9]{0,19}$'::text))),
    CONSTRAINT audit_log_events_check CHECK (((delivery_state = 'pending'::text) = (terminal_at IS NULL))),
    CONSTRAINT audit_log_events_check1 CHECK (((delivery_state = 'delivered'::text) OR (discord_message_id IS NULL))),
    CONSTRAINT audit_log_events_check2 CHECK (((delivery_state <> 'delivered'::text) OR (discord_message_id IS NOT NULL))),
    CONSTRAINT audit_log_events_delivery_attempts_check CHECK ((delivery_attempts >= 0)),
    CONSTRAINT audit_log_events_delivery_state_check CHECK ((delivery_state = ANY (ARRAY['pending'::text, 'delivered'::text, 'rejected'::text]))),
    CONSTRAINT audit_log_events_discord_message_id_check CHECK (((discord_message_id IS NULL) OR (discord_message_id ~ '^[1-9][0-9]{0,19}$'::text))),
    CONSTRAINT audit_log_events_event_type_check CHECK ((event_type ~ '^[a-z][a-z0-9_]{0,63}$'::text)),
    CONSTRAINT audit_log_events_message_id_check CHECK (((message_id IS NULL) OR (message_id ~ '^[1-9][0-9]{0,19}$'::text))),
    CONSTRAINT audit_log_events_pkey PRIMARY KEY (event_id),
    CONSTRAINT audit_log_events_source_channel_id_check CHECK (((source_channel_id IS NULL) OR (source_channel_id ~ '^[1-9][0-9]{0,19}$'::text))),
    CONSTRAINT audit_log_events_summary_check CHECK (((octet_length(summary) >= 1) AND (octet_length(summary) <= 512))),
    CONSTRAINT audit_log_events_target_user_id_check CHECK (((target_user_id IS NULL) OR (target_user_id ~ '^[1-9][0-9]{0,19}$'::text)))
);

CREATE TABLE audit_log_settings (
    guild_id text NOT NULL,
    disabled_categories text[] DEFAULT '{}'::text[] NOT NULL,
    ignored_channel_ids text[] DEFAULT '{}'::text[] NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT audit_log_settings_disabled_categories_check CHECK (((array_position(disabled_categories, NULL::text) IS NULL) AND (COALESCE(array_length(disabled_categories, 1), 0) <= 32))),
    CONSTRAINT audit_log_settings_guild_id_check CHECK ((guild_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT audit_log_settings_ignored_channel_ids_check CHECK (((array_position(ignored_channel_ids, NULL::text) IS NULL) AND (COALESCE(array_length(ignored_channel_ids, 1), 0) <= 128))),
    CONSTRAINT audit_log_settings_pkey PRIMARY KEY (guild_id)
);

CREATE TABLE audit_member_cache (
    guild_id text NOT NULL,
    user_id text NOT NULL,
    membership_token uuid DEFAULT gen_random_uuid() NOT NULL,
    username text NOT NULL,
    global_name text,
    nick text,
    role_ids text[] DEFAULT '{}'::text[] NOT NULL,
    avatar_hash text,
    joined_at timestamp with time zone,
    premium_since timestamp with time zone,
    communication_disabled_until timestamp with time zone,
    pending boolean DEFAULT false NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT audit_member_cache_guild_id_check CHECK ((guild_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT audit_member_cache_pkey PRIMARY KEY (guild_id, user_id),
    CONSTRAINT audit_member_cache_role_ids_check CHECK ((array_position(role_ids, NULL::text) IS NULL)),
    CONSTRAINT audit_member_cache_user_id_check CHECK ((user_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT audit_member_cache_username_check CHECK (((octet_length(username) >= 1) AND (octet_length(username) <= 128)))
);

CREATE TABLE audit_message_cache (
    message_id text NOT NULL,
    channel_id text NOT NULL,
    author_id text NOT NULL,
    author_name text NOT NULL,
    author_avatar_url text,
    author_is_bot boolean DEFAULT false NOT NULL,
    webhook_id text,
    content text DEFAULT ''::text NOT NULL,
    attachments jsonb DEFAULT '[]'::jsonb NOT NULL,
    stickers text[] DEFAULT '{}'::text[] NOT NULL,
    reply_to_message_id text,
    created_at timestamp with time zone NOT NULL,
    edited_at timestamp with time zone,
    cached_at timestamp with time zone DEFAULT now() NOT NULL,
    poll jsonb,
    CONSTRAINT audit_message_cache_author_id_check CHECK ((author_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT audit_message_cache_author_name_check CHECK (((octet_length(author_name) >= 1) AND (octet_length(author_name) <= 256))),
    CONSTRAINT audit_message_cache_channel_id_check CHECK ((channel_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT audit_message_cache_message_id_check CHECK ((message_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT audit_message_cache_pkey PRIMARY KEY (message_id),
    CONSTRAINT audit_message_cache_reply_to_message_id_check CHECK (((reply_to_message_id IS NULL) OR (reply_to_message_id ~ '^[1-9][0-9]{0,19}$'::text))),
    CONSTRAINT audit_message_cache_webhook_id_check CHECK (((webhook_id IS NULL) OR (webhook_id ~ '^[1-9][0-9]{0,19}$'::text)))
);

CREATE TABLE automation_messages (
    client_id text NOT NULL,
    destination text NOT NULL,
    idempotency_key text NOT NULL,
    request_sha256 text NOT NULL,
    channel_id text NOT NULL,
    message_id text,
    verified_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT automation_messages_channel_id_check CHECK ((channel_id ~ '^[1-9][0-9]*$'::text)),
    CONSTRAINT automation_messages_check CHECK (((verified_at IS NULL) OR (message_id IS NOT NULL))),
    CONSTRAINT automation_messages_message_id_check CHECK (((message_id IS NULL) OR (message_id ~ '^[1-9][0-9]*$'::text))),
    CONSTRAINT automation_messages_pkey PRIMARY KEY (client_id, destination, idempotency_key),
    CONSTRAINT automation_messages_request_sha256_check CHECK ((request_sha256 ~ '^[0-9a-f]{64}$'::text))
);

CREATE TABLE bridge_event_observers (
    event_id uuid NOT NULL,
    reporter_minecraft_uuid uuid NOT NULL,
    client_observation_id uuid NOT NULL,
    observed_at timestamp with time zone DEFAULT now() NOT NULL,
    client_version text,
    CONSTRAINT bridge_event_observers_client_observation_id_key UNIQUE (client_observation_id),
    CONSTRAINT bridge_event_observers_client_version_check CHECK (((client_version IS NULL) OR ((octet_length(client_version) >= 1) AND (octet_length(client_version) <= 64)))),
    CONSTRAINT bridge_event_observers_pkey PRIMARY KEY (event_id, reporter_minecraft_uuid)
);

CREATE TABLE bridge_events (
    event_id uuid NOT NULL,
    source text NOT NULL,
    source_discord_id text,
    origin_guild_uuid uuid,
    author_discord_id text,
    author_minecraft_uuid uuid,
    canonical_minecraft_name text,
    wynn_rank text,
    normalized_body_hash bytea NOT NULL,
    body text,
    confidence text,
    delivery_state text NOT NULL,
    retry_at timestamp with time zone,
    first_delivery_attempt_at timestamp with time zone,
    terminal_at timestamp with time zone,
    discord_webhook_message_id text,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    accepted_at timestamp with time zone DEFAULT now() NOT NULL,
    redacted_at timestamp with time zone,
    delivery_attempts integer DEFAULT 0 NOT NULL,
    item_shares jsonb DEFAULT '[]'::jsonb NOT NULL,
    guild_event jsonb,
    delivery_channel text DEFAULT 'bridge'::text NOT NULL,
    item_image_sources jsonb,
    CONSTRAINT bridge_events_author_discord_id_check CHECK (((author_discord_id IS NULL) OR (author_discord_id ~ '^[1-9][0-9]{0,19}$'::text))),
    CONSTRAINT bridge_events_check CHECK ((((source = 'discord'::text) AND (source_discord_id IS NOT NULL) AND (origin_guild_uuid IS NULL) AND (delivery_state = 'not_applicable'::text)) OR ((source = 'wynn'::text) AND (source_discord_id IS NULL) AND (origin_guild_uuid IS NOT NULL) AND (author_minecraft_uuid IS NOT NULL) AND (confidence IS NOT NULL) AND (delivery_state <> 'not_applicable'::text)) OR ((source = 'guild_event'::text) AND (source_discord_id IS NULL) AND (origin_guild_uuid IS NOT NULL) AND ((author_minecraft_uuid IS NULL) = (canonical_minecraft_name IS NULL)) AND ((author_minecraft_uuid IS NULL) = (wynn_rank IS NULL)) AND (confidence IS NOT NULL) AND (delivery_state <> 'not_applicable'::text)))),
    CONSTRAINT bridge_events_confidence_check CHECK ((confidence = ANY (ARRAY['self'::text, 'corroborated'::text, 'single_observer'::text]))),
    CONSTRAINT bridge_events_delivery_attempts_check CHECK ((delivery_attempts >= 0)),
    CONSTRAINT bridge_events_delivery_channel_check CHECK ((delivery_channel = ANY (ARRAY['bridge'::text, 'eco'::text]))),
    CONSTRAINT bridge_events_delivery_state_check CHECK ((delivery_state = ANY (ARRAY['not_applicable'::text, 'pending'::text, 'retry'::text, 'delivered'::text, 'failed'::text]))),
    CONSTRAINT bridge_events_discord_webhook_message_id_check CHECK (((discord_webhook_message_id IS NULL) OR (discord_webhook_message_id ~ '^[1-9][0-9]{0,19}$'::text))),
    CONSTRAINT bridge_events_eco_source CHECK (((delivery_channel = 'bridge'::text) OR (source = 'guild_event'::text))),
    CONSTRAINT bridge_events_guild_event_source CHECK (((guild_event IS NULL) OR (source = 'guild_event'::text))),
    CONSTRAINT bridge_events_item_image_sources_shape CHECK ( CASE     WHEN (item_image_sources IS NULL) THEN true     WHEN (jsonb_typeof(item_image_sources) = 'array'::text) THEN (jsonb_array_length(item_image_sources) <= 3)     ELSE false END),
    CONSTRAINT bridge_events_item_shares_shape CHECK ( CASE     WHEN (jsonb_typeof(item_shares) = 'array'::text) THEN (jsonb_array_length(item_shares) <= 3)     ELSE false END),
    CONSTRAINT bridge_events_normalized_body_hash_check CHECK ((octet_length(normalized_body_hash) = 32)),
    CONSTRAINT bridge_events_pkey PRIMARY KEY (event_id),
    CONSTRAINT bridge_events_source_check CHECK ((source = ANY (ARRAY['discord'::text, 'wynn'::text, 'guild_event'::text]))),
    CONSTRAINT bridge_events_source_discord_id_check CHECK (((source_discord_id IS NULL) OR (source_discord_id ~ '^[1-9][0-9]{0,19}$'::text))),
    CONSTRAINT bridge_events_source_discord_id_key UNIQUE (source_discord_id)
);

CREATE TABLE bridge_webhooks (
    webhook_id text NOT NULL,
    guild_id text NOT NULL,
    channel_id text NOT NULL,
    application_id text NOT NULL,
    CONSTRAINT bridge_webhooks_pkey PRIMARY KEY (webhook_id)
);

CREATE TABLE guild_activity (
    event_id uuid NOT NULL,
    guild_uuid uuid NOT NULL,
    accepted_at timestamp with time zone NOT NULL,
    event jsonb NOT NULL,
    kind text GENERATED ALWAYS AS ((event ->> 'type'::text)) STORED NOT NULL,
    confidence text NOT NULL,
    actor_minecraft_uuid uuid,
    actor_minecraft_name text,
    actor_wynn_rank text,
    CONSTRAINT guild_activity_check CHECK ((((actor_minecraft_uuid IS NULL) = (actor_minecraft_name IS NULL)) AND ((actor_minecraft_uuid IS NULL) = (actor_wynn_rank IS NULL)))),
    CONSTRAINT guild_activity_confidence_check CHECK ((confidence = ANY (ARRAY['corroborated'::text, 'single_observer'::text]))),
    CONSTRAINT guild_activity_event_check CHECK ((jsonb_typeof(event) = 'object'::text)),
    CONSTRAINT guild_activity_pkey PRIMARY KEY (event_id)
);

CREATE TABLE identity_links (
    discord_user_id text NOT NULL,
    minecraft_uuid uuid NOT NULL,
    minecraft_username text NOT NULL,
    linked_at timestamp with time zone DEFAULT now() NOT NULL,
    updated_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT identity_links_discord_user_id_check CHECK ((discord_user_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT identity_links_minecraft_username_check CHECK ((minecraft_username <> ''::text)),
    CONSTRAINT identity_links_minecraft_uuid_key UNIQUE (minecraft_uuid),
    CONSTRAINT identity_links_pkey PRIMARY KEY (discord_user_id)
);

CREATE TABLE link_attempts (
    id uuid NOT NULL,
    discord_user_id text NOT NULL,
    link_token_hash bytea NOT NULL,
    browser_session_hash bytea,
    oauth_state_hash bytea,
    pkce_verifier text,
    csrf_token_hash bytea,
    oauth_code_hash bytea,
    oauth_profiles jsonb,
    selected_minecraft_uuid uuid,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    link_token_consumed_at timestamp with time zone,
    oauth_completed_at timestamp with time zone,
    completed_at timestamp with time zone,
    oauth_state_consumed_at timestamp with time zone,
    CONSTRAINT link_attempts_browser_session_hash_check CHECK (((browser_session_hash IS NULL) OR (octet_length(browser_session_hash) = 32))),
    CONSTRAINT link_attempts_browser_session_hash_key UNIQUE (browser_session_hash),
    CONSTRAINT link_attempts_check CHECK ((expires_at > created_at)),
    CONSTRAINT link_attempts_csrf_token_hash_check CHECK (((csrf_token_hash IS NULL) OR (octet_length(csrf_token_hash) = 32))),
    CONSTRAINT link_attempts_discord_user_id_check CHECK ((discord_user_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT link_attempts_link_token_hash_check CHECK ((octet_length(link_token_hash) = 32)),
    CONSTRAINT link_attempts_link_token_hash_key UNIQUE (link_token_hash),
    CONSTRAINT link_attempts_oauth_code_hash_check CHECK (((oauth_code_hash IS NULL) OR (octet_length(oauth_code_hash) = 32))),
    CONSTRAINT link_attempts_oauth_code_hash_key UNIQUE (oauth_code_hash),
    CONSTRAINT link_attempts_oauth_state_hash_check CHECK (((oauth_state_hash IS NULL) OR (octet_length(oauth_state_hash) = 32))),
    CONSTRAINT link_attempts_oauth_state_hash_key UNIQUE (oauth_state_hash),
    CONSTRAINT link_attempts_pkey PRIMARY KEY (id)
);

CREATE TABLE minecraft_auth_challenges (
    challenge_hash bytea NOT NULL,
    server_id character(40) NOT NULL,
    client_ip inet NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    consumed_at timestamp with time zone,
    CONSTRAINT minecraft_auth_challenges_challenge_hash_check CHECK ((octet_length(challenge_hash) = 32)),
    CONSTRAINT minecraft_auth_challenges_check CHECK ((expires_at > created_at)),
    CONSTRAINT minecraft_auth_challenges_pkey PRIMARY KEY (challenge_hash),
    CONSTRAINT minecraft_auth_challenges_server_id_check CHECK ((server_id ~ '^[0-9a-f]{40}$'::text)),
    CONSTRAINT minecraft_auth_challenges_server_id_key UNIQUE (server_id)
);

CREATE TABLE minecraft_sessions (
    token_hash bytea NOT NULL,
    minecraft_uuid uuid NOT NULL,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    expires_at timestamp with time zone NOT NULL,
    revoked_at timestamp with time zone,
    CONSTRAINT minecraft_sessions_check CHECK ((expires_at > created_at)),
    CONSTRAINT minecraft_sessions_pkey PRIMARY KEY (token_hash),
    CONSTRAINT minecraft_sessions_token_hash_check CHECK ((octet_length(token_hash) = 32))
);

CREATE TABLE prune_access (
    guild_id text NOT NULL,
    role_ids text[] DEFAULT '{}'::text[] NOT NULL,
    CONSTRAINT prune_access_pkey PRIMARY KEY (guild_id),
    CONSTRAINT prune_access_role_ids_check CHECK ((cardinality(role_ids) <= 32))
);

CREATE TABLE role_panels (
    panel text NOT NULL,
    guild_id text NOT NULL,
    channel_id text NOT NULL,
    request_sha256 text NOT NULL,
    nonce text NOT NULL,
    behaviour_sha256 text,
    message_id text,
    verified_at timestamp with time zone,
    created_at timestamp with time zone DEFAULT now() NOT NULL,
    CONSTRAINT role_panels_behaviour_sha256_check CHECK ((behaviour_sha256 ~ '^[0-9a-f]{64}$'::text)),
    CONSTRAINT role_panels_channel_id_check CHECK ((channel_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT role_panels_check CHECK (((verified_at IS NULL) OR ((message_id IS NOT NULL) AND (behaviour_sha256 IS NOT NULL)))),
    CONSTRAINT role_panels_guild_id_check CHECK ((guild_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT role_panels_message_id_check CHECK ((message_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT role_panels_nonce_check CHECK ((nonce ~ '^[0-9a-f]{25}$'::text)),
    CONSTRAINT role_panels_panel_check CHECK ((panel ~ '^[a-z][a-z0-9-]{0,31}$'::text)),
    CONSTRAINT role_panels_pkey PRIMARY KEY (panel),
    CONSTRAINT role_panels_request_sha256_check CHECK ((request_sha256 ~ '^[0-9a-f]{64}$'::text))
);

CREATE TABLE territory_alert_mentions (
    singleton boolean DEFAULT true NOT NULL,
    transition_id bigint NOT NULL,
    attempted_at timestamp with time zone NOT NULL,
    CONSTRAINT territory_alert_mentions_pkey PRIMARY KEY (singleton),
    CONSTRAINT territory_alert_mentions_singleton_check CHECK (singleton)
);

CREATE TABLE territory_ffa (
    territory text NOT NULL,
    CONSTRAINT territory_ffa_pkey PRIMARY KEY (territory),
    CONSTRAINT territory_ffa_territory_check CHECK (((octet_length(territory) >= 1) AND (octet_length(territory) <= 100)))
);

CREATE TABLE territory_guild_colors (
    guild_uuid uuid NOT NULL,
    rgb integer NOT NULL,
    CONSTRAINT territory_guild_colors_pkey PRIMARY KEY (guild_uuid),
    CONSTRAINT territory_guild_colors_rgb_check CHECK (((rgb >= 0) AND (rgb <= 16777215)))
);

CREATE TABLE territory_list_watermark (
    singleton boolean DEFAULT true NOT NULL,
    ticket bigint NOT NULL,
    CONSTRAINT territory_list_watermark_pkey PRIMARY KEY (singleton),
    CONSTRAINT territory_list_watermark_singleton_check CHECK (singleton)
);

CREATE TABLE territory_owners (
    territory text NOT NULL,
    guild_uuid uuid,
    guild_name text,
    guild_prefix text,
    acquired_at timestamp with time zone,
    observed_at timestamp with time zone NOT NULL,
    location jsonb,
    is_hq boolean,
    CONSTRAINT territory_owners_check CHECK ((((guild_uuid IS NULL) = (guild_name IS NULL)) AND ((guild_uuid IS NULL) = (guild_prefix IS NULL)))),
    CONSTRAINT territory_owners_pkey PRIMARY KEY (territory),
    CONSTRAINT territory_owners_territory_check CHECK (((octet_length(territory) >= 1) AND (octet_length(territory) <= 100)))
);

CREATE TABLE territory_transitions (
    transition_id bigint GENERATED ALWAYS AS IDENTITY,
    territory text NOT NULL,
    change text NOT NULL,
    previous_guild_uuid uuid,
    previous_guild_name text,
    previous_guild_prefix text,
    previous_guild_territories integer,
    current_guild_uuid uuid,
    current_guild_name text,
    current_guild_prefix text,
    current_guild_territories integer,
    acquired_at timestamp with time zone NOT NULL,
    observed_at timestamp with time zone NOT NULL,
    delivery_state text DEFAULT 'pending'::text NOT NULL,
    delivery_attempts integer DEFAULT 0 NOT NULL,
    next_attempt_at timestamp with time zone DEFAULT now() NOT NULL,
    lease_until timestamp with time zone,
    unconfirmed_since timestamp with time zone,
    discord_message_id text,
    terminal_at timestamp with time zone,
    alert_role_id text,
    alert_allowed boolean,
    map_section jsonb,
    previous_hq boolean,
    current_hq boolean,
    ffa_at_capture boolean,
    previous_acquired_at timestamp with time zone,
    CONSTRAINT territory_transitions_alert_decided_with_role CHECK (((alert_allowed IS NULL) OR (alert_role_id IS NOT NULL))),
    CONSTRAINT territory_transitions_alert_on_loss CHECK (((alert_role_id IS NULL) OR (change = 'loss'::text))),
    CONSTRAINT territory_transitions_alert_role_id_check CHECK ((alert_role_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT territory_transitions_change_check CHECK ((change = ANY (ARRAY['gain'::text, 'loss'::text, 'transfer'::text]))),
    CONSTRAINT territory_transitions_check CHECK ((((previous_guild_uuid IS NULL) = (previous_guild_name IS NULL)) AND ((previous_guild_uuid IS NULL) = (previous_guild_prefix IS NULL)) AND ((previous_guild_uuid IS NULL) = (previous_guild_territories IS NULL)))),
    CONSTRAINT territory_transitions_check1 CHECK ((((current_guild_uuid IS NULL) = (current_guild_name IS NULL)) AND ((current_guild_uuid IS NULL) = (current_guild_prefix IS NULL)) AND ((current_guild_uuid IS NULL) = (current_guild_territories IS NULL)))),
    CONSTRAINT territory_transitions_check2 CHECK ((previous_guild_uuid IS DISTINCT FROM current_guild_uuid)),
    CONSTRAINT territory_transitions_check3 CHECK (((change = 'gain'::text) OR (previous_guild_uuid IS NOT NULL))),
    CONSTRAINT territory_transitions_check4 CHECK (((change = 'loss'::text) OR (current_guild_uuid IS NOT NULL))),
    CONSTRAINT territory_transitions_check5 CHECK (((delivery_state = 'pending'::text) = (terminal_at IS NULL))),
    CONSTRAINT territory_transitions_check6 CHECK (((delivery_state = 'delivered'::text) OR (discord_message_id IS NULL))),
    CONSTRAINT territory_transitions_check7 CHECK (((delivery_state <> 'delivered'::text) OR (discord_message_id IS NOT NULL))),
    CONSTRAINT territory_transitions_current_guild_territories_check CHECK ((current_guild_territories >= 0)),
    CONSTRAINT territory_transitions_delivery_attempts_check CHECK ((delivery_attempts >= 0)),
    CONSTRAINT territory_transitions_delivery_state_check CHECK ((delivery_state = ANY (ARRAY['pending'::text, 'delivered'::text, 'rejected'::text]))),
    CONSTRAINT territory_transitions_discord_message_id_check CHECK ((discord_message_id ~ '^[1-9][0-9]{0,19}$'::text)),
    CONSTRAINT territory_transitions_pkey PRIMARY KEY (transition_id),
    CONSTRAINT territory_transitions_previous_guild_territories_check CHECK ((previous_guild_territories >= 0)),
    CONSTRAINT territory_transitions_territory_check CHECK (((octet_length(territory) >= 1) AND (octet_length(territory) <= 100)))
);

CREATE TABLE territory_war_estimates (
    transition_id bigint NOT NULL,
    evaluated_at timestamp with time zone DEFAULT now() NOT NULL,
    observable boolean NOT NULL,
    candidates jsonb NOT NULL,
    CONSTRAINT territory_war_estimates_check CHECK (((jsonb_typeof(candidates) = 'array'::text) AND (jsonb_array_length(candidates) <= 5) AND (observable OR (candidates = '[]'::jsonb)))),
    CONSTRAINT territory_war_estimates_pkey PRIMARY KEY (transition_id)
);

ALTER TABLE application_answers ADD CONSTRAINT application_answers_application_id_fkey FOREIGN KEY (application_id) REFERENCES applications(id);
ALTER TABLE application_events ADD CONSTRAINT application_events_application_id_fkey FOREIGN KEY (application_id) REFERENCES applications(id);
ALTER TABLE application_form_drafts ADD CONSTRAINT application_form_drafts_track_base_version_fkey FOREIGN KEY (track, base_version) REFERENCES application_forms(track, version);
ALTER TABLE application_outcomes ADD CONSTRAINT application_outcomes_application_id_fkey FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE;
ALTER TABLE application_page_inputs ADD CONSTRAINT application_page_inputs_application_id_fkey FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE;
ALTER TABLE application_reminders ADD CONSTRAINT application_reminders_application_id_fkey FOREIGN KEY (application_id) REFERENCES applications(id);
ALTER TABLE application_review_inputs ADD CONSTRAINT application_review_inputs_application_id_fkey FOREIGN KEY (application_id) REFERENCES applications(id) ON DELETE CASCADE;
ALTER TABLE application_votes ADD CONSTRAINT application_votes_application_id_fkey FOREIGN KEY (application_id) REFERENCES applications(id);
ALTER TABLE applications ADD CONSTRAINT applications_track_form_version_fkey FOREIGN KEY (track, form_version) REFERENCES application_forms(track, version);
ALTER TABLE bridge_event_observers ADD CONSTRAINT bridge_event_observers_event_id_fkey FOREIGN KEY (event_id) REFERENCES bridge_events(event_id) ON DELETE CASCADE;
ALTER TABLE minecraft_sessions ADD CONSTRAINT minecraft_sessions_minecraft_uuid_fkey FOREIGN KEY (minecraft_uuid) REFERENCES identity_links(minecraft_uuid) ON DELETE CASCADE;
ALTER TABLE territory_alert_mentions ADD CONSTRAINT territory_alert_mentions_transition_id_fkey FOREIGN KEY (transition_id) REFERENCES territory_transitions(transition_id);
ALTER TABLE territory_war_estimates ADD CONSTRAINT territory_war_estimates_transition_id_fkey FOREIGN KEY (transition_id) REFERENCES territory_transitions(transition_id) ON DELETE CASCADE;

CREATE INDEX application_events_history ON application_events USING btree (application_id, created_at);
CREATE INDEX applications_accepted_expiry ON applications USING btree (decided_at) WHERE ((state = ANY (ARRAY['accepted'::text, 'invited'::text])));
CREATE INDEX applications_draft_expiry ON applications USING btree (updated_at) WHERE (state = 'draft'::text);
CREATE INDEX applications_previous ON applications USING btree (discord_user_id, submitted_at) WHERE (submitted_at IS NOT NULL);
CREATE INDEX applications_queue_order ON applications USING btree (track, ((lane = 'guild'::text)), queued_at, id) WHERE (state = 'queued'::text);
CREATE INDEX applications_refresh_due ON applications USING btree (staff_refresh_at) WHERE (staff_refresh_at IS NOT NULL);
CREATE UNIQUE INDEX applications_open_user_track ON applications USING btree (discord_user_id, track) WHERE (state = ANY (ARRAY['draft'::text, 'submitted'::text, 'queued'::text, 'accepted'::text, 'invited'::text]));
CREATE INDEX audit_attachment_cache_cached_at_idx ON audit_attachment_cache USING btree (cached_at) WHERE (NOT retained_for_delivery);
CREATE INDEX audit_attachment_cache_message_idx ON audit_attachment_cache USING btree (message_id);
CREATE INDEX audit_log_events_actor_idx ON audit_log_events USING btree (actor_user_id, occurred_at DESC) WHERE (actor_user_id IS NOT NULL);
CREATE INDEX audit_log_events_category_idx ON audit_log_events USING btree (category, occurred_at DESC);
CREATE INDEX audit_log_events_channel_idx ON audit_log_events USING btree (channel_id, occurred_at DESC) WHERE (channel_id IS NOT NULL);
CREATE INDEX audit_log_events_occurred_at_idx ON audit_log_events USING btree (occurred_at DESC);
CREATE INDEX audit_log_events_pending_idx ON audit_log_events USING btree (event_id) WHERE (delivery_state = 'pending'::text);
CREATE INDEX audit_log_events_source_channel_idx ON audit_log_events USING btree (source_channel_id, occurred_at DESC) WHERE (source_channel_id IS NOT NULL);
CREATE INDEX audit_log_events_target_idx ON audit_log_events USING btree (target_user_id, occurred_at DESC) WHERE (target_user_id IS NOT NULL);
CREATE INDEX audit_message_cache_cached_at_idx ON audit_message_cache USING btree (cached_at);
CREATE INDEX audit_message_cache_channel_idx ON audit_message_cache USING btree (channel_id);
CREATE INDEX bridge_events_delivery_idx ON bridge_events USING btree (retry_at, created_at) WHERE (delivery_state = ANY (ARRAY['pending'::text, 'retry'::text]));
CREATE INDEX bridge_events_retention_idx ON bridge_events USING btree (terminal_at, created_at);
CREATE INDEX bridge_events_webhook_receipt_idx ON bridge_events USING btree (discord_webhook_message_id) WHERE (discord_webhook_message_id IS NOT NULL);
CREATE INDEX guild_activity_guild_time_idx ON guild_activity USING btree (guild_uuid, accepted_at);
CREATE INDEX link_attempts_discord_user_id_idx ON link_attempts USING btree (discord_user_id);
CREATE INDEX link_attempts_expires_at_idx ON link_attempts USING btree (expires_at);
CREATE INDEX minecraft_auth_challenges_expires_at_idx ON minecraft_auth_challenges USING btree (expires_at);
CREATE INDEX minecraft_sessions_expires_at_idx ON minecraft_sessions USING btree (expires_at);
CREATE INDEX minecraft_sessions_minecraft_uuid_idx ON minecraft_sessions USING btree (minecraft_uuid);
CREATE INDEX territory_transitions_capture_time ON territory_transitions USING btree (acquired_at);
CREATE INDEX territory_transitions_message_idx ON territory_transitions USING btree (discord_message_id) WHERE (discord_message_id IS NOT NULL);
CREATE INDEX territory_transitions_pending_idx ON territory_transitions USING btree (transition_id) WHERE (delivery_state = 'pending'::text);
