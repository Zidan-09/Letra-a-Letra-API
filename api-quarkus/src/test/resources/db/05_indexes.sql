-- 05_indexes.sql
-- Índices para performance (estado final)

-- Game
CREATE INDEX IF NOT EXISTS idx_game_room_code_active ON "game" ("room_code") WHERE status = 'WAITING';
CREATE INDEX IF NOT EXISTS idx_game_version ON "game" ("version");

-- Matches
CREATE INDEX IF NOT EXISTS idx_match_game_id ON "matches" ("game_id");
CREATE INDEX IF NOT EXISTS idx_match_version ON "matches" ("version");

-- Match players / spectators
CREATE INDEX IF NOT EXISTS idx_match_players_user ON "match_players" ("user_id");
CREATE INDEX IF NOT EXISTS idx_match_spectators_user ON "match_spectators" ("user_id");
CREATE INDEX IF NOT EXISTS idx_match_spectators_match ON "match_spectators" ("match_id");

-- User stats
CREATE INDEX IF NOT EXISTS idx_user_stats_wins ON "user_stats" ("total_wins" DESC);

-- User
CREATE INDEX IF NOT EXISTS idx_user_email ON "user" ("email");
CREATE INDEX IF NOT EXISTS idx_user_username ON "user" ("username");
CREATE INDEX IF NOT EXISTS idx_user_guest ON "user" ("created_at")
    WHERE "email" IS NULL AND "password_hash" IS NULL AND "google_id" IS NULL;

-- User session
CREATE INDEX IF NOT EXISTS idx_user_session_current_hash ON "user_session" ("current_token_hash");
CREATE INDEX IF NOT EXISTS idx_user_session_previous_hash ON "user_session" ("previous_token_hash");

-- Item definition
CREATE INDEX IF NOT EXISTS idx_item_def_kind_cat ON "item_definition" ("kind", "category");
CREATE INDEX IF NOT EXISTS idx_item_def_available ON "item_definition" ("available") WHERE "available";
CREATE INDEX IF NOT EXISTS idx_item_def_name_trgm ON "item_definition" USING gin (lower("name") gin_trgm_ops);

-- User item
CREATE INDEX IF NOT EXISTS idx_user_item_user ON "user_item" ("user_id");
CREATE INDEX IF NOT EXISTS idx_user_item_equipped ON "user_item" ("user_id") WHERE "equipped";

-- Offer reward
CREATE INDEX IF NOT EXISTS idx_offer_reward_offer ON "offer_reward" ("offer_id");

-- Ban history
CREATE INDEX IF NOT EXISTS idx_ban_history_user_expires ON "ban_history" ("user_id", "expires_at") WHERE removed_at IS NULL;

-- Transaction
CREATE INDEX IF NOT EXISTS idx_transaction_user_created ON "transaction" ("user_id", "created_at" DESC);
CREATE INDEX IF NOT EXISTS idx_transaction_reference ON "transaction" ("reference_id");
CREATE INDEX IF NOT EXISTS idx_transaction_user_shop ON "transaction" ("user_id", "reference_id") WHERE reason = 'SHOP_PURCHASE';

-- Audit event
CREATE INDEX IF NOT EXISTS idx_audit_user_time ON "audit_event" ("target_user_id", "occurred_at" DESC);
CREATE INDEX IF NOT EXISTS idx_audit_resource ON "audit_event" ("resource_type", "resource_id", "occurred_at" DESC);
CREATE INDEX IF NOT EXISTS idx_audit_type_time ON "audit_event" ("event_type", "occurred_at" DESC);
CREATE INDEX IF NOT EXISTS idx_audit_operation ON "audit_event" ("operation_id") WHERE "operation_id" IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_audit_request ON "audit_event" ("request_id") WHERE "request_id" IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_audit_transaction ON "audit_event" ("transaction_id") WHERE "transaction_id" IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_audit_correlation ON "audit_event" ("correlation_id");
CREATE INDEX IF NOT EXISTS idx_audit_actor ON "audit_event" ("actor_id", "occurred_at" DESC);

-- Ticket
CREATE INDEX IF NOT EXISTS idx_ticket_user_created ON "ticket" ("user_id", "created_at" DESC);
CREATE INDEX IF NOT EXISTS idx_ticket_status_created ON "ticket" ("status", "created_at" DESC);

-- Friend
CREATE UNIQUE INDEX uq_friend_unordered_pair ON "friend" (LEAST("user_id_1", "user_id_2"), GREATEST("user_id_1", "user_id_2"));
CREATE INDEX idx_friend_receiver_status ON "friend" ("user_id_2", "status");
CREATE INDEX idx_friend_sender_status ON "friend" ("user_id_1", "status");