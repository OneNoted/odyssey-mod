SET search_path = pg_temp;
CREATE TEMP TABLE application_settings (
    singleton BOOLEAN PRIMARY KEY DEFAULT true CHECK (singleton),
    revision BIGINT NOT NULL DEFAULT 0 CHECK (revision >= 0),
    document JSONB NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_by TEXT CHECK (updated_by ~ '^[1-9][0-9]{0,19}$')
);

CREATE TEMP TABLE application_forms (
    track TEXT NOT NULL CHECK (track IN ('northbound', 'hearthbound', 'community')),
    version INTEGER NOT NULL CHECK (version > 0),
    definition JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    created_by TEXT CHECK (created_by ~ '^[1-9][0-9]{0,19}$'),
    PRIMARY KEY (track, version)
);

CREATE TEMP TABLE applications (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    track TEXT NOT NULL,
    form_version INTEGER NOT NULL,
    discord_user_id TEXT NOT NULL CHECK (discord_user_id ~ '^[1-9][0-9]{0,19}$'),
    state TEXT NOT NULL DEFAULT 'draft' CHECK (state IN (
        'draft', 'submitted', 'queued', 'accepted', 'invited', 'joined', 'declined', 'withdrawn', 'expired'
    )),
    lane TEXT CHECK (lane IN ('priority', 'guild')),
    minecraft_username TEXT,
    minecraft_uuid UUID,
    profile JSONB,
    profile_fetched_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    submitted_at TIMESTAMPTZ,
    queued_at TIMESTAMPTZ,
    decided_at TIMESTAMPTZ,
    invite_sent_at TIMESTAMPTZ,
    joined_at TIMESTAMPTZ,
    withdrawn_at TIMESTAMPTZ,
    expired_at TIMESTAMPTZ,
    decision TEXT CHECK (decision IN ('invite', 'accept', 'priority_queue', 'guild_queue', 'reject')),
    decided_by TEXT CHECK (decided_by ~ '^[1-9][0-9]{0,19}$'),
    decline_reason TEXT,
    decline_note TEXT,
    decline_shared BOOLEAN NOT NULL DEFAULT false,
    invite_sent_by TEXT CHECK (invite_sent_by ~ '^[1-9][0-9]{0,19}$'),
    applicant_thread_id TEXT CHECK (applicant_thread_id ~ '^[1-9][0-9]{0,19}$'),
    status_message_id TEXT CHECK (status_message_id ~ '^[1-9][0-9]{0,19}$'),
    staff_channel_id TEXT CHECK (staff_channel_id ~ '^[1-9][0-9]{0,19}$'),
    staff_message_id TEXT CHECK (staff_message_id ~ '^[1-9][0-9]{0,19}$'),
    staff_thread_id TEXT CHECK (staff_thread_id ~ '^[1-9][0-9]{0,19}$'),
    revision BIGINT NOT NULL DEFAULT 1 CHECK (revision > 0),
    review_cycle INTEGER NOT NULL DEFAULT 0 CHECK (review_cycle >= 0),
    applicant_rendered_revision BIGINT NOT NULL DEFAULT 0 CHECK (applicant_rendered_revision BETWEEN 0 AND revision),
    staff_rendered_revision BIGINT NOT NULL DEFAULT 0 CHECK (staff_rendered_revision BETWEEN 0 AND revision),
    roles_applied_at TIMESTAMPTZ,
    role_grant_error TEXT,
    FOREIGN KEY (track, form_version) REFERENCES application_forms (track, version),
    CHECK ((state = 'queued') = (lane IS NOT NULL)),
    CHECK (track <> 'community' OR state NOT IN ('queued', 'invited', 'joined'))
);

CREATE UNIQUE INDEX applications_open_user_track ON applications (discord_user_id, track)
    WHERE state IN ('draft', 'submitted', 'queued', 'accepted', 'invited');

CREATE INDEX applications_draft_expiry ON applications (updated_at) WHERE state = 'draft';

CREATE INDEX applications_accepted_expiry ON applications (decided_at)
    WHERE state IN ('accepted', 'invited') AND track <> 'community';

CREATE TEMP TABLE application_answers (
    application_id UUID NOT NULL REFERENCES applications (id),
    question_key TEXT NOT NULL,
    value JSONB NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (application_id, question_key)
);

CREATE TEMP TABLE application_votes (
    application_id UUID NOT NULL REFERENCES applications (id),
    voter_id TEXT NOT NULL CHECK (voter_id ~ '^[1-9][0-9]{0,19}$'),
    vote TEXT CHECK (vote IN ('up', 'down')),
    cleared_vote TEXT CHECK (cleared_vote IN ('up', 'down')),
    CHECK ((vote IS NULL) <> (cleared_vote IS NULL)),
    voted_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (application_id, voter_id)
);

CREATE TEMP TABLE application_events (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    application_id UUID REFERENCES applications (id),
    kind TEXT NOT NULL,
    actor_id TEXT CHECK (actor_id ~ '^[1-9][0-9]{0,19}$'),
    data JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE INDEX application_events_history ON application_events (application_id, created_at);

CREATE TEMP TABLE application_reminders (
    application_id UUID NOT NULL REFERENCES applications (id),
    reminder TEXT NOT NULL CHECK (char_length(reminder) BETWEEN 1 AND 64),
    round INTEGER NOT NULL CHECK (round >= 0),
    sent_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (application_id, reminder, round)
);
CREATE TEMP TABLE application_form_drafts (
    track TEXT PRIMARY KEY,
    base_version INTEGER NOT NULL,
    definition JSONB NOT NULL,
    FOREIGN KEY (track, base_version) REFERENCES application_forms (track, version)
);
CREATE TEMP TABLE application_outcomes (
    application_id UUID NOT NULL REFERENCES applications(id) ON DELETE CASCADE,
    review_cycle INTEGER NOT NULL,
    role_retry_at TIMESTAMPTZ,
    role_attempts INTEGER NOT NULL DEFAULT 0,
    role_settings_revision BIGINT,
    invite_message_id TEXT,
    invite_confirmed BOOLEAN NOT NULL DEFAULT false,
    presence_checked_at TIMESTAMPTZ,
    presence_failures INTEGER NOT NULL DEFAULT 0,
    online_since TIMESTAMPTZ,
    online_server TEXT,
    slot_open_since TIMESTAMPTZ,
    ready_windows JSONB NOT NULL DEFAULT '{}',
    PRIMARY KEY (application_id, review_cycle)
);

ALTER TABLE application_reminders
    ADD COLUMN delivered BOOLEAN NOT NULL DEFAULT true,
    ADD COLUMN posted_message_id TEXT,
    ADD COLUMN rejections INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN first_claimed_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    ADD COLUMN marker INTEGER GENERATED ALWAYS AS IDENTITY (START WITH 1000000);
ALTER TABLE application_reminders ALTER COLUMN delivered SET DEFAULT false;
CREATE TEMP TABLE application_panels (
    channel_id TEXT PRIMARY KEY,
    message_id TEXT NOT NULL
);

ALTER TABLE applications
    ADD COLUMN staff_refresh_at TIMESTAMPTZ,
    ADD COLUMN background_message_id TEXT,
    ADD COLUMN status_content JSONB,
    ADD COLUMN background_content JSONB,
    ADD COLUMN last_staff_edit BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN member_left BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN member_joined_at BIGINT,
    ADD COLUMN membership_checked_at TIMESTAMPTZ,
    ADD COLUMN threads_closed BOOLEAN NOT NULL DEFAULT false,
    ADD COLUMN closed_cycle INTEGER,
    ADD COLUMN closed_state TEXT,
    ADD COLUMN private_nonce TEXT,
    ADD COLUMN private_parent TEXT,
    ADD COLUMN staff_nonce TEXT,
    ADD COLUMN staff_pending_since TIMESTAMPTZ,
    ADD COLUMN queue_position BIGINT,
    ADD COLUMN delivered_revision BIGINT NOT NULL DEFAULT 0;

CREATE INDEX applications_refresh_due ON applications (staff_refresh_at) WHERE staff_refresh_at IS NOT NULL;
CREATE INDEX applications_previous ON applications (discord_user_id, submitted_at) WHERE submitted_at IS NOT NULL;
CREATE INDEX applications_queue_order ON applications (track, (lane = 'guild'), queued_at, id) WHERE state = 'queued';

CREATE TEMP TABLE application_review_inputs (
    application_id UUID REFERENCES applications(id) ON DELETE CASCADE,
    review_cycle INTEGER NOT NULL,
    actor_id TEXT NOT NULL,
    action TEXT NOT NULL,
    note TEXT NOT NULL,
    choice TEXT,
    share BOOLEAN NOT NULL,
    PRIMARY KEY (application_id, review_cycle, actor_id, action)
);
ALTER TABLE applications
    ADD COLUMN member_display_name TEXT,
    ADD COLUMN member_avatar TEXT,
    ADD COLUMN player_card_filename TEXT,
    ADD COLUMN player_card_attachment TEXT,
    ADD COLUMN answer_posts JSONB NOT NULL DEFAULT '[]';
ALTER TABLE application_settings
    ADD COLUMN card_layout_version INTEGER NOT NULL DEFAULT 0;
ALTER TABLE applications
    ADD COLUMN applicant_answer_posts JSONB NOT NULL DEFAULT '[]';
ALTER TABLE applications
    ADD COLUMN input_answers JSONB,
    ADD COLUMN input_revision BIGINT NOT NULL DEFAULT 0,
    ADD COLUMN input_picks JSONB NOT NULL DEFAULT '{}';
