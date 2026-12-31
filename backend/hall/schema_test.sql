SET search_path = pg_temp;
CREATE TEMP TABLE _sqlx_migrations(version bigint primary key, success boolean not null, checksum bytea not null);
CREATE TEMP TABLE bridge_webhooks (webhook_id text primary key, guild_id text not null, channel_id text not null, application_id text not null);
CREATE TEMP TABLE identity_links (
  discord_user_id text primary key, minecraft_uuid uuid not null unique, minecraft_username text not null,
  linked_at timestamptz not null default now(), updated_at timestamptz not null default now()
);
CREATE TEMP TABLE link_attempts (
  id UUID PRIMARY KEY,
  discord_user_id TEXT NOT NULL CHECK (discord_user_id ~ '^[1-9][0-9]{0,19}$'),
  link_token_hash BYTEA NOT NULL UNIQUE CHECK (octet_length(link_token_hash) = 32),
  browser_session_hash BYTEA UNIQUE CHECK (
    browser_session_hash IS NULL OR octet_length(browser_session_hash) = 32
  ),
  oauth_state_hash BYTEA UNIQUE CHECK (
    oauth_state_hash IS NULL OR octet_length(oauth_state_hash) = 32
  ),
  pkce_verifier TEXT,
  csrf_token_hash BYTEA CHECK (csrf_token_hash IS NULL OR octet_length(csrf_token_hash) = 32),
  oauth_code_hash BYTEA UNIQUE CHECK (
    oauth_code_hash IS NULL OR octet_length(oauth_code_hash) = 32
  ),
  oauth_profiles JSONB,
  selected_minecraft_uuid UUID,
  created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
  expires_at TIMESTAMPTZ NOT NULL,
  link_token_consumed_at TIMESTAMPTZ,
  oauth_completed_at TIMESTAMPTZ,
  completed_at TIMESTAMPTZ,
  oauth_state_consumed_at timestamptz,
  CHECK (expires_at > created_at)
);
CREATE TEMP TABLE minecraft_auth_challenges (
  challenge_hash bytea primary key check (length(challenge_hash)=32), server_id char(40) not null unique,
  client_ip inet not null, created_at timestamptz not null default now(), expires_at timestamptz not null,
  consumed_at timestamptz, check(expires_at > created_at)
);
CREATE TEMP TABLE minecraft_sessions (
  token_hash bytea primary key check(length(token_hash)=32),
  minecraft_uuid uuid not null references identity_links(minecraft_uuid) on delete cascade,
  created_at timestamptz not null default now(), expires_at timestamptz not null, revoked_at timestamptz,
  check(expires_at > created_at)
);
CREATE TEMP TABLE bridge_events (
  event_id uuid primary key, source text not null, source_discord_id text unique, origin_guild_uuid uuid,
  author_discord_id text, author_minecraft_uuid uuid, canonical_minecraft_name text, wynn_rank text,
  normalized_body_hash bytea not null check(length(normalized_body_hash)=32), body text,
  confidence text check(confidence in ('self','corroborated','single_observer')),
  delivery_state text not null check(delivery_state in ('pending','retry','delivered','failed','not_applicable')),
  retry_at timestamptz, first_delivery_attempt_at timestamptz, terminal_at timestamptz,
  discord_webhook_message_id text, created_at timestamptz not null default now(),
  accepted_at timestamptz not null default now(), redacted_at timestamptz,
  delivery_attempts integer not null default 0, item_shares jsonb not null default '[]',
  guild_event jsonb, delivery_channel text not null default 'bridge', item_image_sources jsonb,
  check (source='discord' and source_discord_id is not null and delivery_state='not_applicable'
    or source='wynn' and origin_guild_uuid is not null and author_minecraft_uuid is not null
    or source='guild_event' and origin_guild_uuid is not null
       and (author_minecraft_uuid is null)=(canonical_minecraft_name is null)
       and (author_minecraft_uuid is null)=(wynn_rank is null))
);
CREATE TEMP TABLE bridge_event_observers (
  event_id uuid not null references bridge_events on delete cascade, reporter_minecraft_uuid uuid not null,
  client_observation_id uuid not null unique, observed_at timestamptz not null default now(), client_version text,
  primary key(event_id,reporter_minecraft_uuid)
);
CREATE TEMP TABLE guild_activity (
  event_id uuid primary key, guild_uuid uuid not null, accepted_at timestamptz not null,
  event jsonb not null, kind text generated always as (event->>'type') stored not null,
  confidence text not null check(confidence in ('single_observer','corroborated')),
  actor_minecraft_uuid uuid, actor_minecraft_name text, actor_wynn_rank text
);
INSERT INTO _sqlx_migrations VALUES
(1,true,decode('fcd8e01420726a95c67b696e7a4b8ae7c16a613453ea3af4c745e0f6f477b632e1d24a5eb61c55c7106bd7a3af8f011e','hex')),
(2,true,decode('77a48fd39cec9b3d78655682fda5847cc71cb0d72c122b0558a650a70ab26f8a0f6566ad27f379b99f4ce89dc3afebc9','hex')),
(3,true,decode('99fe0e1fea3d4e79b95dc864d1ed24040c935f3af08a8a870fd72026a24782197153b22b42481cbf8d209ccf92588751','hex')),
(4,true,decode('e2827c98bf69962488986687fc87ac00569d6f5ee30d47ebe0cb6419551c51267171d3d372a5080ae52d724f5d1ab796','hex')),
(5,true,decode('c04c865538b8d7d1b141a0f3085a5ca8c131076e9d7f8615a73c1dfdadd38d335569069346332a72a7b7eb59e0dbfe1c','hex')),
(6,true,decode('76c92e8fc08090c7706fa7cef950ae57f10053042090e092f076ad9056df20cfb2ae44e4c1fb46a5ee3883a4d8605221','hex')),
(7,true,decode('8bf8e7125c532e5403781baa85204c693464f86d04bace7d8bf1bfba44fa58324fe9b7433e6a0ade081cf3a06f5aee43','hex')),
(8,true,decode('0f48cb85969ff14bf508f2a5f3f43c3b3dbb11d25b908146c6b9c29060cf472a0114568013fe8473e068b95360f2020f','hex')),
(9,true,decode('376ff8dd0af22ee9d3d77d528072bb0b22aed25cd3a139c16346e168ce1482de965d1b20dd3ce6dad9bdbaafe85be461','hex')),
(10,true,decode('c63a86a91c980bffda59b972b362da6ba892485131ac03e62066cab4dcb131469761187c8a655e46956d22dd4b1aa45e','hex')),
(11,true,decode('695de9d649f970e69df9156fd858e602d29fad4c58e4082e2293ebbbea8da8ce545d3e92bf1275b1008a6287f6c8ce56','hex')),
(12,true,decode('fc4da13d07ec987e9af95f964f2e43ed7da46001f583c3a6e1346884ca8cabfc1dd71edd024953d4edded8e2dfbb6c07','hex')),
(13,true,decode('4f0457f52677bbf618bc5c0f0ace99316db5ffc893358b9dcb85a152cdf9684518e078084649460dbe5cdff3776d7bc7','hex')),
(14,true,decode('451093866018535b1eddf1ce4e537881aa6ba0a33790b5e8ab49a5b9d849b26d6f0401d170e7286416c660640fbd79ec','hex')),
(15,true,decode('5ba69299938507addf42ed5904c7fb1bf47795cd6098b11113782a47665a386c13b68a6605206533535a3906c592f950','hex')),
(16,true,decode('b15184958bae802281149c276b35e413016c29e187a5275668749d6e7f1b8e79805745331495605ed7ba84a4a73546ca','hex')),
(17,true,decode('944f990e3e1d9c770cfaf133a121701392facb534e28ab56d50ecd460246a001ba903efdeeb9708ebfd8fbfb21109907','hex')),
(18,true,decode('7f7becb91c2d45c125688b1c5c9f281f885ef0d28002f64bac48b4c1a40578b1958cdc7e8dffe0ed2bb4a78210013204','hex')),
(19,true,decode('28b91be59d80f0f7f0758d24182792815b447272649b0e81f15b4409356627b521da5f5535a0ecab1fd878412f92708b','hex')),
(20,true,decode('1cd2b0d4a10be6a542a3d160c5c4a5e6a113df0e035ac94c52f30a2ced2ef23421465cde008dad8bd9cc28dd179b7751','hex')),
(21,true,decode('13758a8d9b43229523286cd8dfbaba3dce106746576913e1ecf27ba1c6d3215595a64b654ab92a75620c3e178719d3b3','hex')),
(22,true,decode('55ebc60b074e9578c96476d1e56db41fe5b334bb39f5bf5f6b225ee9c8f560c7eeb82cd47e10c9988c1f51befd2b56ea','hex')),
(23,true,decode('31f418d61290ce9f001a2735f3621f7df56f22dd8bcbf962a0edc0dd02075376aacc1d9868c50cf9bd6c30d051aeb98c','hex')),
(24,true,decode('22c94e6372b3bbfd561b27a372b88d7b6da9e5c2b97e78205a90d1a07e7221536f886f816e11963fa7e9f8c4b56fefa0','hex')),
(27,true,decode('0387b7020a0d837867833caa2fa5e572e2b6a84cb0ad7c733c79767b1ec13de65617d91d0485d8a81d0347b654da9d53','hex')),
(28,true,decode('e35e4c70736d3f14ea9851ad5edddd10207fe2499b9ca3f078093ef1b3c265304b4c765c800e9f5e47533fea3fb0e482','hex')),
(29,true,decode('b11c58e9545c9479d34fd463e351e71276476f9162160fdb416bb4a21eb7497d4afb13aeee5f9ee8b0c1a507faa15e61','hex')),
(30,true,decode('0e5ff672a2d2159c335d9b115ad30ff221ab3d93a16d60f500fad94064578d62c2fc1fde0a513c413e482f5a78c3bddc','hex')),
(31,true,decode('0575b2e090ba8c9b826deaf3170f3d517129afc306509caca7a1e16b3d2b06c51eba87f34b53ca415a6c4d7cef3e8e43','hex')),
(32,true,decode('42e8e7fcbf33cbcd1e3e507c22390ccb70824b29be7299c11d57a06386d705f262da29ed4ef1f5718e343c0636552491','hex')),
(33,true,decode('787dc7810bf48b1e484e075c4e5f739fa35c3bb77e072e994c1f3b5e2d4b7c3e9a3f781b8797a2faaf7f7a06a7cbc7aa','hex'));
CREATE TEMP TABLE automation_messages (
    client_id TEXT NOT NULL,
    destination TEXT NOT NULL,
    idempotency_key TEXT NOT NULL,
    request_sha256 TEXT NOT NULL,
    channel_id TEXT NOT NULL,
    message_id TEXT,
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    PRIMARY KEY (client_id, destination, idempotency_key),
    CHECK (request_sha256 ~ '^[0-9a-f]{64}$'),
    CHECK (channel_id ~ '^[1-9][0-9]*$'),
    CHECK (message_id IS NULL OR message_id ~ '^[1-9][0-9]*$'),
    CHECK (verified_at IS NULL OR message_id IS NOT NULL)
);
CREATE TEMP TABLE prune_access (
    guild_id TEXT PRIMARY KEY,
    role_ids TEXT[] NOT NULL DEFAULT '{}' CHECK (cardinality(role_ids) <= 32)
);
CREATE TEMP TABLE role_panels (
    panel TEXT PRIMARY KEY CHECK (panel ~ '^[a-z][a-z0-9-]{0,31}$'),
    guild_id TEXT NOT NULL CHECK (guild_id ~ '^[1-9][0-9]{0,19}$'),
    channel_id TEXT NOT NULL CHECK (channel_id ~ '^[1-9][0-9]{0,19}$'),
    request_sha256 TEXT NOT NULL CHECK (request_sha256 ~ '^[0-9a-f]{64}$'),
    nonce TEXT NOT NULL CHECK (nonce ~ '^[0-9a-f]{25}$'),
    behaviour_sha256 TEXT CHECK (behaviour_sha256 ~ '^[0-9a-f]{64}$'),
    message_id TEXT CHECK (message_id ~ '^[1-9][0-9]{0,19}$'),
    verified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
    CHECK (verified_at IS NULL OR (message_id IS NOT NULL AND behaviour_sha256 IS NOT NULL))
);
