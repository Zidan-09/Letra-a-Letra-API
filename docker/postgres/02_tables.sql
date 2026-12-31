-- 02_tables.sql
-- Schema inicial consolidado (tabelas + constraints inline + índices de unicidade).
-- Ordem respeita dependências de FK.

CREATE TABLE "user" (
    "user_id" UUID PRIMARY KEY NOT NULL,
    "username" VARCHAR(15) UNIQUE NOT NULL,
    "email" VARCHAR(50) UNIQUE,
    "password_hash" VARCHAR(100),
    "token_version" UUID NOT NULL,
    "google_id" VARCHAR(100) UNIQUE,
    "current_game_id" UUID,
    "created_at" TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT check_account_identity CHECK (
           ("email" IS NULL AND "password_hash" IS NULL AND "google_id" IS NULL)
        OR ("email" IS NOT NULL AND "password_hash" IS NOT NULL AND "google_id" IS NULL)
        OR ("email" IS NOT NULL AND "password_hash" IS NULL AND "google_id" IS NOT NULL)
    )
);

CREATE TABLE "user_stats" (
    "user_id" UUID PRIMARY KEY REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "total_matches" INTEGER DEFAULT 0,
    "total_wins" INTEGER DEFAULT 0,
    "win_streak" INTEGER DEFAULT 0,
    "level" INTEGER DEFAULT 1,
    "experience" INTEGER DEFAULT 0,
    "ranking_points" INTEGER DEFAULT 0
);

CREATE TABLE "user_wallet" (
    "user_id" UUID PRIMARY KEY REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "soft_coins" BIGINT NOT NULL DEFAULT 0 CHECK ("soft_coins" >= 0),
    "hard_gems" BIGINT NOT NULL DEFAULT 0 CHECK ("hard_gems" >= 0)
);

CREATE TABLE "user_active_effect" (
    "effect_id" UUID PRIMARY KEY NOT NULL,
    "user_id" UUID NOT NULL REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "effect_type" VARCHAR(30) NOT NULL,
    "bonus_percentage" INTEGER NULL CHECK ("bonus_percentage" IS NULL OR "bonus_percentage" > 0),
    "expires_at" TIMESTAMPTZ NULL,
    "remaining_uses" INTEGER NULL CHECK ("remaining_uses" IS NULL OR "remaining_uses" >= 0)
);

CREATE TABLE "password_reset_code" (
    "password_reset_code_id" UUID PRIMARY KEY NOT NULL,
    "user_id" UUID REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "code_hash" VARCHAR(100) NOT NULL,
    "used" BOOLEAN DEFAULT FALSE,
    "attempts" INTEGER NOT NULL DEFAULT 0,
    "created_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    "expires_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE "user_session" (
    "user_session_id" UUID PRIMARY KEY NOT NULL,
    "user_id" UUID NOT NULL UNIQUE REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "current_token_hash" VARCHAR(100) NOT NULL UNIQUE,
    "previous_token_hash" VARCHAR(100),
    "previous_token_rotated_at" TIMESTAMP,
    "created_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    "last_used_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    "expires_at" TIMESTAMP NOT NULL,
    "revoked_at" TIMESTAMP,
    "revocation_reason" VARCHAR(30)
);

CREATE TABLE "game" (
    "game_id" UUID PRIMARY KEY NOT NULL,
    "host_id" UUID REFERENCES "user" ("user_id"),
    "room_name" VARCHAR(50) NOT NULL,
    "created_by_id" UUID REFERENCES "user" ("user_id"),
    "room_code" VARCHAR(50) NOT NULL,
    "game_type" VARCHAR(50) NOT NULL,
    "allow_spectators" BOOLEAN DEFAULT TRUE,
    "private_game" BOOLEAN DEFAULT FALSE,
    "created_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    "status" VARCHAR(50),
    "version" INT NOT NULL DEFAULT 0
);

CREATE TABLE "matches" (
    "match_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "game_id" UUID NOT NULL REFERENCES "game" ("game_id") ON DELETE CASCADE,
    "game_mode" VARCHAR(50) NOT NULL,
    "started_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    "ended_at" TIMESTAMP,
    "version" INT NOT NULL DEFAULT 0
);

CREATE TABLE "match_players" (
    "match_id" UUID NOT NULL REFERENCES "matches" ("match_id") ON DELETE CASCADE,
    "user_id" UUID NOT NULL REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "nickname" VARCHAR(15) NOT NULL,
    "score" INTEGER DEFAULT 0,
    "is_winner" BOOLEAN DEFAULT FALSE,
    PRIMARY KEY ("match_id", "user_id")
);

CREATE TABLE "match_spectators" (
    "match_id" UUID NOT NULL REFERENCES "matches" ("match_id") ON DELETE CASCADE,
    "user_id" UUID NOT NULL REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "nickname" VARCHAR(15) NOT NULL,
    PRIMARY KEY ("match_id", "user_id")
);

CREATE TABLE "item_definition" (
    "item_id" UUID PRIMARY KEY NOT NULL,
    "name" VARCHAR(50) UNIQUE NOT NULL,
    "kind" VARCHAR(20) NOT NULL,
    "category" VARCHAR(30) NULL,
    "applicability" VARCHAR(30) NULL,
    "stackable" BOOLEAN NOT NULL DEFAULT FALSE,
    "max_stack" INTEGER NULL CHECK ("max_stack" IS NULL OR "max_stack" >= 1),
    "consumable" BOOLEAN NOT NULL DEFAULT FALSE,
    "effect" TEXT NULL,
    "asset_path" VARCHAR(100) NULL,
    "version" INTEGER NOT NULL DEFAULT 1,
    "available" BOOLEAN NOT NULL DEFAULT TRUE,
    CHECK (("consumable" AND "kind" = 'CONSUMABLE') OR (NOT "consumable" AND "kind" = 'EQUIPPABLE')),
    CHECK ("kind" = 'CONSUMABLE' OR "asset_path" IS NOT NULL),
    CHECK ("kind" <> 'CONSUMABLE' OR ("category" IS NULL AND "applicability" IS NULL AND "asset_path" IS NULL AND "effect" IS NOT NULL)),
    CHECK ("kind" <> 'EQUIPPABLE' OR ("category" IS NOT NULL AND "applicability" IS NOT NULL AND "asset_path" IS NOT NULL AND "effect" IS NULL))
);

CREATE TABLE "user_item" (
    "user_id" UUID NOT NULL REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "item_id" UUID NOT NULL REFERENCES "item_definition" ("item_id") ON DELETE CASCADE,
    "quantity" INTEGER NOT NULL DEFAULT 1 CHECK ("quantity" >= 1),
    "equipped" BOOLEAN NOT NULL DEFAULT FALSE,
    "acquired_at" TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP,
    "expires_at" TIMESTAMPTZ NULL,
    PRIMARY KEY ("user_id", "item_id")
);

CREATE TABLE "offer" (
    "offer_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "title" VARCHAR(100) NOT NULL,
    "coin_type" VARCHAR(50) NOT NULL,
    "price" NUMERIC(10, 2) NOT NULL CHECK ("price" > 0),
    "active" BOOLEAN NOT NULL DEFAULT TRUE,
    "repeatable" BOOLEAN NOT NULL DEFAULT FALSE,
    "has_expiration" BOOLEAN NOT NULL DEFAULT TRUE,
    "expires_at" TIMESTAMPTZ,
    "created_at" TIMESTAMPTZ
);

CREATE TABLE "offer_reward" (
    "offer_reward_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "offer_id" UUID NOT NULL REFERENCES "offer" ("offer_id") ON DELETE CASCADE,
    "reward_type" VARCHAR(50) NOT NULL,
    "reward_reference" UUID REFERENCES "item_definition" ("item_id") ON DELETE SET NULL,
    "quantity" INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE "transaction" (
    "transaction_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "user_id" UUID NOT NULL REFERENCES "user" ("user_id") ON DELETE SET NULL,
    "coin_type" VARCHAR(50) NOT NULL,
    "amount" BIGINT NOT NULL,
    "balance_before" BIGINT NOT NULL,
    "balance_after" BIGINT NOT NULL,
    "operation" VARCHAR(20) NOT NULL,
    "reason" VARCHAR(50) NOT NULL,
    "reference_id" UUID NULL,
    "created_at" TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE "friend" (
    "user_id_1" UUID NOT NULL REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "user_id_2" UUID NOT NULL REFERENCES "user" ("user_id") ON DELETE CASCADE,
    "status" VARCHAR(50) NOT NULL,
    "request_date" TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    PRIMARY KEY ("user_id_1", "user_id_2"),
    CONSTRAINT chk_friend_not_self CHECK ("user_id_1" != "user_id_2"),
    CONSTRAINT fk_friend_user_1 FOREIGN KEY ("user_id_1") REFERENCES "user" ("user_id") ON DELETE CASCADE,
    CONSTRAINT fk_friend_user_2 FOREIGN KEY ("user_id_2") REFERENCES "user" ("user_id") ON DELETE CASCADE
);

CREATE TABLE "admin" (
    "admin_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "name" VARCHAR(50) NOT NULL,
    "email" VARCHAR(50) UNIQUE NOT NULL,
    "password_hash" VARCHAR(100),
    "token_version" UUID NOT NULL,
    "is_super" BOOLEAN NOT NULL DEFAULT FALSE,
    "created_at" TIMESTAMPTZ DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE "admin_permission" (
    "admin_id" UUID NOT NULL REFERENCES "admin" ("admin_id") ON DELETE CASCADE,
    "permission_key" VARCHAR(30) NOT NULL,
    "action" VARCHAR(30) NOT NULL,
    PRIMARY KEY ("admin_id", "permission_key", "action")
);

CREATE TABLE "admin_setup_password_token" (
    "token_hash" VARCHAR(100) PRIMARY KEY NOT NULL,
    "admin_id" UUID NOT NULL REFERENCES "admin" ("admin_id") ON DELETE CASCADE,
    "expires_at" TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "used" BOOLEAN NOT NULL DEFAULT FALSE
);

CREATE TABLE "admin_password_reset_token" (
    "password_reset_token_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "admin_id" UUID REFERENCES "admin" ("admin_id") ON DELETE CASCADE,
    "token_hash" VARCHAR(100) NOT NULL,
    "used" BOOLEAN DEFAULT FALSE,
    "attempts" INTEGER NOT NULL DEFAULT 0,
    "created_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    "expires_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE "ban_history" (
    "ban_history_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "user_id" UUID REFERENCES "user" ("user_id") ON DELETE SET NULL,
    "admin_id" UUID REFERENCES "admin" ("admin_id") ON DELETE SET NULL,
    "reason" VARCHAR(500) NOT NULL,
    "type" VARCHAR(50) NOT NULL,
    "created_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    "expires_at" TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    "removed_at" TIMESTAMP,
    "removed_by" UUID REFERENCES "admin" ("admin_id") ON DELETE SET NULL
);

CREATE TABLE "level" (
    "level_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "level" INTEGER NOT NULL UNIQUE
);

CREATE TABLE "level_reward" (
    "level_reward_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "level_id" UUID NOT NULL REFERENCES "level" ("level_id") ON DELETE CASCADE,
    "reward_type" VARCHAR(50) NOT NULL,
    "reward_reference" UUID REFERENCES "item_definition" ("item_id") ON DELETE SET NULL,
    "quantity" INTEGER NOT NULL DEFAULT 1
);

CREATE TABLE "audit_event" (
    "event_id" UUID PRIMARY KEY,
    "occurred_at" TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    "category" VARCHAR(30) NOT NULL,
    "event_type" VARCHAR(50) NOT NULL,
    "outcome" VARCHAR(10) NOT NULL,
    "failure_reason" TEXT NULL,
    "actor_type" VARCHAR(10) NOT NULL,
    "actor_id" UUID NULL,
    "actor_name" VARCHAR(60) NULL,
    "target_user_id" UUID NULL REFERENCES "user" ("user_id") ON DELETE SET NULL,
    "resource_type" VARCHAR(30) NOT NULL,
    "resource_id" VARCHAR(64) NOT NULL,
    "before_state" JSONB NULL,
    "after_state" JSONB NULL,
    "delta" JSONB NULL,
    "reason_code" VARCHAR(50) NULL,
    "request_id" VARCHAR(64) NULL,
    "operation_id" UUID NULL,
    "correlation_id" VARCHAR(64) NULL,
    "source_type" VARCHAR(20) NOT NULL,
    "source_detail" VARCHAR(200) NULL,
    "transaction_id" UUID NULL,
    "metadata" JSONB NULL
);

CREATE TABLE "ticket" (
    "ticket_id" UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    "user_id" UUID NOT NULL REFERENCES "user" ("user_id"),
    "category" VARCHAR(30) NOT NULL,
    "status" VARCHAR(20) NOT NULL,
    "subject" VARCHAR(100) NOT NULL,
    "description" VARCHAR(4000) NOT NULL,
    "resolution_note" VARCHAR(1000),
    "resolved_by_admin_id" UUID REFERENCES "admin" ("admin_id") ON DELETE SET NULL,
    "resolved_at" TIMESTAMPTZ,
    "created_at" TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
