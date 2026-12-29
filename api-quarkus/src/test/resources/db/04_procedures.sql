-- 04_procedures.sql
-- Procedimentos de escrita e rotinas de dominio (estado final consolidado).

CREATE OR REPLACE PROCEDURE sp_user_save(
    p_user_id UUID,
    p_username VARCHAR(15),
    p_email VARCHAR(50),
    p_password_hash VARCHAR(100),
    p_token_version UUID,
    p_google_id VARCHAR(100),
    p_current_game_id UUID,
    p_created_at TIMESTAMPTZ,
    p_total_matches INT,
    p_total_wins INT,
    p_win_streak INT,
    p_level INT,
    p_experience INT,
    p_ranking_points INT,
    p_soft_coins BIGINT,
    p_hard_gems BIGINT
)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO "user" (user_id, username, email, password_hash, token_version, google_id, current_game_id, created_at)
    VALUES (p_user_id, p_username, p_email, p_password_hash, p_token_version, p_google_id, p_current_game_id, COALESCE(p_created_at, NOW()))
    ON CONFLICT (user_id) DO UPDATE SET
        username = EXCLUDED.username,
        email = EXCLUDED.email,
        password_hash = EXCLUDED.password_hash,
        token_version = EXCLUDED.token_version,
        google_id = EXCLUDED.google_id,
        current_game_id = EXCLUDED.current_game_id;

    INSERT INTO user_stats (user_id, total_matches, total_wins, win_streak, level, experience, ranking_points)
    VALUES (p_user_id, p_total_matches, p_total_wins, p_win_streak, p_level, p_experience, p_ranking_points)
    ON CONFLICT (user_id) DO UPDATE SET
        total_matches = EXCLUDED.total_matches,
        total_wins = EXCLUDED.total_wins,
        win_streak = EXCLUDED.win_streak,
        level = EXCLUDED.level,
        experience = EXCLUDED.experience,
        ranking_points = EXCLUDED.ranking_points;

    INSERT INTO user_wallet (user_id, soft_coins, hard_gems)
    VALUES (p_user_id, p_soft_coins, p_hard_gems)
    ON CONFLICT (user_id) DO UPDATE SET
        soft_coins = EXCLUDED.soft_coins,
        hard_gems = EXCLUDED.hard_gems;
END;
$$;

CREATE OR REPLACE PROCEDURE sp_offer_save(
    p_offer_id UUID,
    p_title VARCHAR(100),
    p_coin_type VARCHAR(50),
    p_price NUMERIC(10,2),
    p_active BOOLEAN,
    p_repeatable BOOLEAN,
    p_has_expiration BOOLEAN,
    p_expires_at TIMESTAMPTZ,
    p_created_at TIMESTAMPTZ,
    p_rewards JSONB
)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO offer (offer_id, title, coin_type, price, active, repeatable, has_expiration, expires_at, created_at)
    VALUES (p_offer_id, p_title, p_coin_type, p_price, p_active, p_repeatable, p_has_expiration, p_expires_at, p_created_at)
    ON CONFLICT (offer_id) DO UPDATE SET
        title = EXCLUDED.title,
        coin_type = EXCLUDED.coin_type,
        price = EXCLUDED.price,
        active = EXCLUDED.active,
        repeatable = EXCLUDED.repeatable,
        has_expiration = EXCLUDED.has_expiration,
        expires_at = EXCLUDED.expires_at,
        created_at = EXCLUDED.created_at;

    DELETE FROM offer_reward WHERE offer_id = p_offer_id;

    IF p_rewards IS NOT NULL AND jsonb_array_length(p_rewards) > 0 THEN
        INSERT INTO offer_reward (offer_reward_id, offer_id, reward_type, reward_reference, quantity)
        SELECT
            COALESCE((elem->>'offer_reward_id')::UUID, gen_random_uuid()),
            p_offer_id,
            elem->>'reward_type',
            CASE WHEN elem->>'reward_reference' IS NOT NULL AND elem->>'reward_reference' != 'null' AND elem->>'reward_reference' != ''
                 THEN (elem->>'reward_reference')::UUID ELSE NULL END,
            COALESCE((elem->>'quantity')::INT, 1)
        FROM jsonb_array_elements(p_rewards) AS elem;
    END IF;
END;
$$;

CREATE OR REPLACE PROCEDURE sp_level_save(
    p_level_id UUID,
    p_level_value INT,
    p_rewards JSONB
)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO level (level_id, level)
    VALUES (p_level_id, p_level_value)
    ON CONFLICT (level_id) DO UPDATE SET
        level = EXCLUDED.level;

    DELETE FROM level_reward WHERE level_id = p_level_id;

    IF p_rewards IS NOT NULL AND jsonb_array_length(p_rewards) > 0 THEN
        INSERT INTO level_reward (level_reward_id, level_id, reward_type, reward_reference, quantity)
        SELECT
            COALESCE((elem->>'level_reward_id')::UUID, gen_random_uuid()),
            p_level_id,
            elem->>'reward_type',
            CASE WHEN elem->>'reward_reference' IS NOT NULL AND elem->>'reward_reference' != 'null' AND elem->>'reward_reference' != ''
                 THEN (elem->>'reward_reference')::UUID ELSE NULL END,
            COALESCE((elem->>'quantity')::INT, 1)
        FROM jsonb_array_elements(p_rewards) AS elem;
    END IF;
END;
$$;

CREATE OR REPLACE PROCEDURE sp_ban_user(
    p_ban_history_id UUID,
    p_user_id UUID,
    p_admin_id UUID,
    p_reason VARCHAR(500),
    p_type VARCHAR(50),
    p_expires_at TIMESTAMP
)
LANGUAGE plpgsql AS $$
BEGIN
    IF EXISTS (SELECT 1 FROM ban_history WHERE user_id = p_user_id AND removed_at IS NULL AND (expires_at IS NULL OR expires_at > NOW())) THEN
        RAISE EXCEPTION 'UserAlreadyWasBanned' USING ERRCODE = 'P0010';
    END IF;
    INSERT INTO ban_history (ban_history_id, user_id, admin_id, reason, type, expires_at, created_at)
    VALUES (p_ban_history_id, p_user_id, p_admin_id, p_reason, p_type, p_expires_at, NOW());
END;
$$;

CREATE OR REPLACE PROCEDURE sp_unban_user(
    p_user_id UUID,
    p_admin_id UUID
)
LANGUAGE plpgsql AS $$
DECLARE v_ban_id UUID;
BEGIN
    SELECT ban_history_id INTO v_ban_id FROM ban_history
    WHERE user_id = p_user_id AND removed_at IS NULL AND (expires_at IS NULL OR expires_at > NOW())
    FOR UPDATE;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'UserDoesNotHaveBan' USING ERRCODE = 'P0011';
    END IF;
    UPDATE ban_history SET removed_at = NOW(), removed_by = p_admin_id WHERE ban_history_id = v_ban_id;
END;
$$;

CREATE OR REPLACE PROCEDURE sp_change_nickname(
    p_user_id UUID,
    p_new_username VARCHAR(15)
)
LANGUAGE plpgsql AS $$
BEGIN
    IF NOT FOUND THEN
        RAISE EXCEPTION 'UserNotFound' USING ERRCODE = 'P0005';
    END IF;
    IF EXISTS (SELECT 1 FROM "user" WHERE username = p_new_username) THEN
        RAISE EXCEPTION 'NicknameAlreadyInUse' USING ERRCODE = 'P0013';
    END IF;
    UPDATE "user" SET username = p_new_username WHERE user_id = p_user_id;
EXCEPTION WHEN unique_violation THEN
    RAISE EXCEPTION 'NicknameAlreadyInUse' USING ERRCODE = 'P0013';
END;
$$;

CREATE OR REPLACE PROCEDURE sp_refresh_token(
    p_user_id UUID,
    p_token_version UUID
)
LANGUAGE plpgsql AS $$
BEGIN
    UPDATE "user" SET token_version = p_token_version WHERE user_id = p_user_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'UserNotFound' USING ERRCODE = 'P0005';
    END IF;
END;
$$;

CREATE OR REPLACE PROCEDURE sp_admin_save(
    p_admin_id UUID,
    p_name VARCHAR(50),
    p_email VARCHAR(50),
    p_password_hash VARCHAR(100),
    p_token_version UUID,
    p_is_super BOOLEAN,
    p_permissions JSONB
)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO admin (admin_id, name, email, password_hash, token_version, is_super, created_at)
    VALUES (p_admin_id, p_name, p_email, p_password_hash, p_token_version, p_is_super, NOW())
    ON CONFLICT (admin_id) DO UPDATE SET
        name = EXCLUDED.name,
        email = EXCLUDED.email,
        password_hash = EXCLUDED.password_hash,
        token_version = EXCLUDED.token_version,
        is_super = EXCLUDED.is_super;

    DELETE FROM admin_permission WHERE admin_id = p_admin_id;

    IF p_permissions IS NOT NULL AND jsonb_array_length(p_permissions) > 0 THEN
        INSERT INTO admin_permission (admin_id, permission_key, action)
        SELECT
            p_admin_id,
            elem->>'permission_key',
            elem->>'action'
        FROM jsonb_array_elements(p_permissions) AS elem;
    END IF;
EXCEPTION WHEN unique_violation THEN
    RAISE EXCEPTION 'EmailAlreadyInUse' USING ERRCODE = 'P0014';
END;
$$;

CREATE OR REPLACE FUNCTION sp_buy_offer(
    p_user_id UUID,
    p_offer_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql AS $$
DECLARE
    v_coin_type VARCHAR(50);
    v_price NUMERIC(10,2);
    v_active BOOLEAN;
    v_repeatable BOOLEAN;
    v_has_expiration BOOLEAN;
    v_expires_at TIMESTAMPTZ;
    v_title VARCHAR(100);
    v_soft_coins BIGINT;
    v_hard_gems BIGINT;
    v_price_int BIGINT;
    v_balance_before BIGINT;
    v_balance_after BIGINT;
    v_transaction_id UUID;
    v_new_soft BIGINT;
    v_new_hard BIGINT;
    v_rewards JSONB;
    v_elem JSONB;
    v_reward_type VARCHAR(50);
    v_reward_ref UUID;
    v_quantity INT;
    v_result JSONB;
    v_transaction_ids JSONB := '[]'::JSONB;
BEGIN
    SELECT coin_type, price, active, repeatable, has_expiration, expires_at, title
    INTO v_coin_type, v_price, v_active, v_repeatable, v_has_expiration, v_expires_at, v_title
    FROM offer WHERE offer_id = p_offer_id FOR SHARE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'OfferNotFound' USING ERRCODE = 'P0001';
    END IF;

    IF NOT v_active THEN
        RAISE EXCEPTION 'InvalidOfferStatus' USING ERRCODE = 'P0002';
    END IF;

    IF v_has_expiration AND v_expires_at IS NOT NULL AND v_expires_at <= NOW() THEN
        RAISE EXCEPTION 'InvalidOfferStatus' USING ERRCODE = 'P0002';
    END IF;

    IF v_coin_type = 'REAL' THEN
        RAISE EXCEPTION 'InvalidPayment' USING ERRCODE = 'P0003';
    END IF;

    IF NOT v_repeatable THEN
        IF EXISTS (SELECT 1 FROM transaction WHERE user_id = p_user_id AND reference_id = p_offer_id AND reason = 'SHOP_PURCHASE') THEN
            RAISE EXCEPTION 'OfferAlreadyPurchased' USING ERRCODE = 'P0004';
        END IF;
    END IF;

    SELECT soft_coins, hard_gems INTO v_soft_coins, v_hard_gems
    FROM user_wallet WHERE user_id = p_user_id FOR UPDATE;

    IF NOT FOUND THEN
        RAISE EXCEPTION 'UserNotFound' USING ERRCODE = 'P0005';
    END IF;

    v_price_int := v_price::BIGINT;

    IF v_coin_type = 'SOFT' THEN
        IF v_soft_coins < v_price_int THEN
            RAISE EXCEPTION 'InsufficientBalance' USING ERRCODE = 'P0006';
        END IF;
        v_balance_before := v_soft_coins;
        UPDATE user_wallet SET soft_coins = soft_coins - v_price_int WHERE user_id = p_user_id;
        v_balance_after := v_balance_before - v_price_int;
    ELSIF v_coin_type = 'HARD' THEN
        IF v_hard_gems < v_price_int THEN
            RAISE EXCEPTION 'InsufficientBalance' USING ERRCODE = 'P0006';
        END IF;
        v_balance_before := v_hard_gems;
        UPDATE user_wallet SET hard_gems = hard_gems - v_price_int WHERE user_id = p_user_id;
        v_balance_after := v_balance_before - v_price_int;
    ELSE
        RAISE EXCEPTION 'InvalidPayment' USING ERRCODE = 'P0003';
    END IF;

    v_transaction_id := gen_random_uuid();
    INSERT INTO transaction (transaction_id, user_id, coin_type, amount, balance_before, balance_after, operation, reason, reference_id)
    VALUES (v_transaction_id, p_user_id, v_coin_type, v_price_int, v_balance_before, v_balance_after, 'DEBIT', 'SHOP_PURCHASE', p_offer_id);
    v_transaction_ids := v_transaction_ids || to_jsonb(v_transaction_id::TEXT);

    SELECT jsonb_agg(jsonb_build_object(
        'reward_type', reward_type,
        'reward_reference', reward_reference,
        'quantity', quantity
    )) INTO v_rewards
    FROM offer_reward WHERE offer_id = p_offer_id;

    IF v_rewards IS NOT NULL THEN
        FOR v_elem IN SELECT * FROM jsonb_array_elements(v_rewards)
        LOOP
            v_reward_type := v_elem->>'reward_type';
            v_reward_ref := CASE WHEN v_elem->>'reward_reference' IS NOT NULL AND v_elem->>'reward_reference' != 'null' THEN (v_elem->>'reward_reference')::UUID ELSE NULL END;
            v_quantity := COALESCE((v_elem->>'quantity')::INT, 1);

            IF v_reward_type = 'COIN' THEN
                SELECT soft_coins INTO v_soft_coins FROM user_wallet WHERE user_id = p_user_id FOR UPDATE;
                v_balance_before := v_soft_coins;
                UPDATE user_wallet SET soft_coins = soft_coins + v_quantity WHERE user_id = p_user_id;
                v_balance_after := v_balance_before + v_quantity;
                v_transaction_id := gen_random_uuid();
                INSERT INTO transaction (transaction_id, user_id, coin_type, amount, balance_before, balance_after, operation, reason, reference_id)
                VALUES (v_transaction_id, p_user_id, 'SOFT', v_quantity, v_balance_before, v_balance_after, 'CREDIT', 'SHOP_PURCHASE', p_offer_id);
                v_transaction_ids := v_transaction_ids || to_jsonb(v_transaction_id::TEXT);
            ELSIF v_reward_type = 'GEMS' THEN
                SELECT hard_gems INTO v_hard_gems FROM user_wallet WHERE user_id = p_user_id FOR UPDATE;
                v_balance_before := v_hard_gems;
                UPDATE user_wallet SET hard_gems = hard_gems + v_quantity WHERE user_id = p_user_id;
                v_balance_after := v_balance_before + v_quantity;
                v_transaction_id := gen_random_uuid();
                INSERT INTO transaction (transaction_id, user_id, coin_type, amount, balance_before, balance_after, operation, reason, reference_id)
                VALUES (v_transaction_id, p_user_id, 'HARD', v_quantity, v_balance_before, v_balance_after, 'CREDIT', 'SHOP_PURCHASE', p_offer_id);
                v_transaction_ids := v_transaction_ids || to_jsonb(v_transaction_id::TEXT);
            END IF;
        END LOOP;
    END IF;

    SELECT soft_coins, hard_gems INTO v_new_soft, v_new_hard FROM user_wallet WHERE user_id = p_user_id;

    v_result := jsonb_build_object(
        'transaction_ids', v_transaction_ids,
        'new_soft_coins', v_new_soft,
        'new_hard_gems', v_new_hard
    );
    RETURN v_result;
END;
$$;

CREATE OR REPLACE FUNCTION sp_grant_wallet_reward(
    p_user_id UUID,
    p_coin_type VARCHAR(50),
    p_amount BIGINT,
    p_reason VARCHAR(50),
    p_reference_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql AS $$
DECLARE
    v_balance_before BIGINT;
    v_balance_after BIGINT;
    v_transaction_id UUID;
    v_new_soft BIGINT;
    v_new_hard BIGINT;
BEGIN
    IF p_coin_type = 'SOFT' THEN
        SELECT soft_coins INTO v_new_soft FROM user_wallet WHERE user_id = p_user_id FOR UPDATE;
        IF NOT FOUND THEN RAISE EXCEPTION 'UserNotFound' USING ERRCODE = 'P0005'; END IF;
        v_balance_before := v_new_soft;
        UPDATE user_wallet SET soft_coins = soft_coins + p_amount WHERE user_id = p_user_id;
        v_balance_after := v_balance_before + p_amount;
    ELSIF p_coin_type = 'HARD' THEN
        SELECT hard_gems INTO v_new_hard FROM user_wallet WHERE user_id = p_user_id FOR UPDATE;
        IF NOT FOUND THEN RAISE EXCEPTION 'UserNotFound' USING ERRCODE = 'P0005'; END IF;
        v_balance_before := v_new_hard;
        UPDATE user_wallet SET hard_gems = hard_gems + p_amount WHERE user_id = p_user_id;
        v_balance_after := v_balance_before + p_amount;
    ELSE
        RAISE EXCEPTION 'InvalidPayment' USING ERRCODE = 'P0003';
    END IF;

    v_transaction_id := gen_random_uuid();
    INSERT INTO transaction (transaction_id, user_id, coin_type, amount, balance_before, balance_after, operation, reason, reference_id)
    VALUES (v_transaction_id, p_user_id, p_coin_type, p_amount, v_balance_before, v_balance_after, 'CREDIT', p_reason, p_reference_id);

    SELECT soft_coins, hard_gems INTO v_new_soft, v_new_hard FROM user_wallet WHERE user_id = p_user_id;
    RETURN jsonb_build_object('transaction_id', v_transaction_id::TEXT, 'new_soft_coins', v_new_soft, 'new_hard_gems', v_new_hard);
END;
$$;

CREATE OR REPLACE FUNCTION sp_revoke_wallet(
    p_user_id UUID,
    p_coin_type VARCHAR(50),
    p_amount BIGINT,
    p_reference_id UUID
)
RETURNS JSONB
LANGUAGE plpgsql AS $$
DECLARE
    v_balance_before BIGINT;
    v_balance_after BIGINT;
    v_transaction_id UUID;
    v_soft BIGINT;
    v_hard BIGINT;
BEGIN
    IF p_coin_type = 'SOFT' THEN
        SELECT soft_coins INTO v_soft FROM user_wallet WHERE user_id = p_user_id FOR UPDATE;
        IF NOT FOUND THEN RAISE EXCEPTION 'UserNotFound' USING ERRCODE = 'P0005'; END IF;
        IF v_soft < p_amount THEN RAISE EXCEPTION 'InsufficientBalance' USING ERRCODE = 'P0006'; END IF;
        v_balance_before := v_soft;
        UPDATE user_wallet SET soft_coins = soft_coins - p_amount WHERE user_id = p_user_id;
        v_balance_after := v_balance_before - p_amount;
    ELSIF p_coin_type = 'HARD' THEN
        SELECT hard_gems INTO v_hard FROM user_wallet WHERE user_id = p_user_id FOR UPDATE;
        IF NOT FOUND THEN RAISE EXCEPTION 'UserNotFound' USING ERRCODE = 'P0005'; END IF;
        IF v_hard < p_amount THEN RAISE EXCEPTION 'InsufficientBalance' USING ERRCODE = 'P0006'; END IF;
        v_balance_before := v_hard;
        UPDATE user_wallet SET hard_gems = hard_gems - p_amount WHERE user_id = p_user_id;
        v_balance_after := v_balance_before - p_amount;
    ELSE
        RAISE EXCEPTION 'InvalidPayment' USING ERRCODE = 'P0003';
    END IF;

    v_transaction_id := gen_random_uuid();
    INSERT INTO transaction (transaction_id, user_id, coin_type, amount, balance_before, balance_after, operation, reason, reference_id)
    VALUES (v_transaction_id, p_user_id, p_coin_type, p_amount, v_balance_before, v_balance_after, 'DEBIT', 'ADMIN_REVOKE', p_reference_id);

    SELECT soft_coins, hard_gems INTO v_soft, v_hard FROM user_wallet WHERE user_id = p_user_id;
    RETURN jsonb_build_object('transaction_id', v_transaction_id::TEXT, 'new_soft_coins', v_soft, 'new_hard_gems', v_hard);
END;
$$;

CREATE OR REPLACE FUNCTION sp_item_grant(
    p_user_id UUID,
    p_item_id UUID,
    p_qty INTEGER
)
RETURNS JSONB
LANGUAGE plpgsql AS $$
DECLARE
    v_stackable BOOLEAN;
    v_max_stack INTEGER;
    v_available BOOLEAN;
    v_exists BOOLEAN;
    v_new_qty INTEGER;
    v_inserted BOOLEAN;
BEGIN
    IF p_qty IS NULL OR p_qty < 1 THEN
        RAISE EXCEPTION 'InvalidQuantity' USING ERRCODE = 'P0019';
    END IF;

    SELECT "stackable", "max_stack", "available"
    INTO v_stackable, v_max_stack, v_available
    FROM "item_definition" WHERE "item_id" = p_item_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'ItemNotFound' USING ERRCODE = 'P0015';
    END IF;

    IF NOT v_available THEN
        RAISE EXCEPTION 'ItemNotAvailable' USING ERRCODE = 'P0017';
    END IF;

    IF NOT v_stackable THEN
        IF p_qty <> 1 THEN
            RAISE EXCEPTION 'InvalidQuantity' USING ERRCODE = 'P0019';
        END IF;
        SELECT EXISTS(SELECT 1 FROM "user_item" WHERE "user_id" = p_user_id AND "item_id" = p_item_id) INTO v_exists;
        IF v_exists THEN
            RAISE EXCEPTION 'DuplicateUniqueItem' USING ERRCODE = 'P0016';
        END IF;
        INSERT INTO "user_item" ("user_id", "item_id", "quantity", "equipped", "acquired_at", "expires_at")
        VALUES (p_user_id, p_item_id, 1, FALSE, NOW(), NULL);
        RETURN jsonb_build_array(jsonb_build_object('item_id', p_item_id::TEXT, 'change', 'ACQUIRED', 'quantity_before', 0, 'quantity_after', 1));
    END IF;

    INSERT INTO "user_item" ("user_id", "item_id", "quantity", "equipped", "acquired_at", "expires_at")
    VALUES (p_user_id, p_item_id, p_qty, FALSE, NOW(), NULL)
    ON CONFLICT ("user_id", "item_id") DO UPDATE SET "quantity" = "user_item"."quantity" + EXCLUDED."quantity"
    RETURNING "quantity", ("xmax" = 0) INTO v_new_qty, v_inserted;

    IF v_max_stack IS NOT NULL AND v_new_qty > v_max_stack THEN
        RAISE EXCEPTION 'MaxStackExceeded' USING ERRCODE = 'P0018';
    END IF;

    IF v_inserted THEN
        RETURN jsonb_build_array(jsonb_build_object('item_id', p_item_id::TEXT, 'change', 'ACQUIRED', 'quantity_before', 0, 'quantity_after', v_new_qty));
    END IF;

    RETURN jsonb_build_array(jsonb_build_object('item_id', p_item_id::TEXT, 'change', 'QUANTITY_CHANGED', 'quantity_after', v_new_qty));
END;
$$;

CREATE OR REPLACE FUNCTION sp_item_consume(
    p_user_id UUID,
    p_item_id UUID,
    p_qty INTEGER,
    p_context VARCHAR(30)
)
RETURNS JSONB
LANGUAGE plpgsql AS $$
DECLARE
    v_kind VARCHAR(20);
    v_consumable BOOLEAN;
    v_applicability VARCHAR(30);
    v_exists BOOLEAN;
    v_owned INTEGER;
    v_rows INTEGER;
    v_new_qty INTEGER;
    v_movements JSONB := '[]'::JSONB;
BEGIN
    IF p_qty IS NULL OR p_qty < 1 THEN
        RAISE EXCEPTION 'InvalidQuantity' USING ERRCODE = 'P0019';
    END IF;

    SELECT "kind", "consumable", "applicability"
    INTO v_kind, v_consumable, v_applicability
    FROM "item_definition" WHERE "item_id" = p_item_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'ItemNotFound' USING ERRCODE = 'P0015';
    END IF;

    IF NOT v_consumable OR v_kind <> 'CONSUMABLE' THEN
        RAISE EXCEPTION 'NonConsumableItem' USING ERRCODE = 'P0020';
    END IF;

    IF v_applicability <> p_context THEN
        RAISE EXCEPTION 'InapplicableContext' USING ERRCODE = 'P0023';
    END IF;

    SELECT "quantity" INTO v_owned
    FROM "user_item" WHERE "user_id" = p_user_id AND "item_id" = p_item_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'ItemNotOwned' USING ERRCODE = 'P0024';
    END IF;

    IF v_owned < p_qty THEN
        RAISE EXCEPTION 'InsufficientQuantity' USING ERRCODE = 'P0022';
    END IF;

    IF v_owned = p_qty THEN
        DELETE FROM "user_item" WHERE "user_id" = p_user_id AND "item_id" = p_item_id;
        GET DIAGNOSTICS v_rows = ROW_COUNT;
        IF v_rows = 0 THEN
            RAISE EXCEPTION 'InsufficientQuantity' USING ERRCODE = 'P0022';
        END IF;
        v_movements := v_movements || jsonb_build_object('item_id', p_item_id::TEXT, 'change', 'CONSUMED', 'quantity_after', 0);
        v_movements := v_movements || jsonb_build_object('item_id', p_item_id::TEXT, 'change', 'REMOVED');
        RETURN v_movements;
    END IF;

    UPDATE "user_item" SET "quantity" = "quantity" - p_qty
    WHERE "user_id" = p_user_id AND "item_id" = p_item_id AND "quantity" >= p_qty
    RETURNING "quantity" INTO v_new_qty;
    IF NOT FOUND THEN
        SELECT EXISTS(SELECT 1 FROM "user_item" WHERE "user_id" = p_user_id AND "item_id" = p_item_id) INTO v_exists;
        IF NOT v_exists THEN
            RAISE EXCEPTION 'ItemNotOwned' USING ERRCODE = 'P0024';
        END IF;
        RAISE EXCEPTION 'InsufficientQuantity' USING ERRCODE = 'P0022';
    END IF;

    v_movements := v_movements || jsonb_build_object('item_id', p_item_id::TEXT, 'change', 'CONSUMED', 'quantity_after', v_new_qty);
    v_movements := v_movements || jsonb_build_object('item_id', p_item_id::TEXT, 'change', 'QUANTITY_CHANGED', 'quantity_after', v_new_qty);

    RETURN v_movements;
END;
$$;

CREATE OR REPLACE FUNCTION sp_item_equip(
    p_user_id UUID,
    p_item_id UUID,
    p_context VARCHAR(30)
)
RETURNS JSONB
LANGUAGE plpgsql AS $$
DECLARE
    v_kind VARCHAR(20);
    v_category VARCHAR(30);
    v_applicability VARCHAR(30);
    v_was_equipped BOOLEAN;
    v_unequipped UUID[] := '{}';
    v_id UUID;
    v_movements JSONB := '[]'::JSONB;
BEGIN
    SELECT "kind", "category", "applicability"
    INTO v_kind, v_category, v_applicability
    FROM "item_definition" WHERE "item_id" = p_item_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'ItemNotFound' USING ERRCODE = 'P0015';
    END IF;

    IF v_kind <> 'EQUIPPABLE' THEN
        RAISE EXCEPTION 'NonEquipableItem' USING ERRCODE = 'P0021';
    END IF;

    IF v_applicability <> p_context THEN
        RAISE EXCEPTION 'InapplicableContext' USING ERRCODE = 'P0023';
    END IF;

    SELECT "equipped" INTO v_was_equipped FROM "user_item" WHERE "user_id" = p_user_id AND "item_id" = p_item_id;
    IF NOT FOUND THEN
        RAISE EXCEPTION 'ItemNotOwned' USING ERRCODE = 'P0024';
    END IF;

    WITH "unequipped" AS (
        UPDATE "user_item" SET "equipped" = FALSE
        WHERE "user_id" = p_user_id AND "equipped" AND "item_id" <> p_item_id
          AND "item_id" IN (SELECT "item_id" FROM "item_definition" WHERE "category" = v_category AND "applicability" = p_context)
        RETURNING "item_id"
    )
    SELECT COALESCE(array_agg("item_id"), '{}') INTO v_unequipped FROM "unequipped";

    FOREACH v_id IN ARRAY v_unequipped LOOP
        v_movements := v_movements || jsonb_build_object('item_id', v_id::TEXT, 'change', 'UNEQUIPPED', 'was_equipped', TRUE);
    END LOOP;

    IF NOT v_was_equipped THEN
        UPDATE "user_item" SET "equipped" = TRUE WHERE "user_id" = p_user_id AND "item_id" = p_item_id;
        v_movements := v_movements || jsonb_build_object('item_id', p_item_id::TEXT, 'change', 'EQUIPPED', 'was_equipped', FALSE);
    END IF;

    RETURN v_movements;
END;
$$;

CREATE OR REPLACE PROCEDURE sp_game_save(
    p_game_id UUID,
    p_host_id UUID,
    p_room_name VARCHAR(50),
    p_created_by_id UUID,
    p_room_code VARCHAR(50),
    p_game_type VARCHAR(50),
    p_status VARCHAR(50),
    p_match_id UUID,
    p_game_mode VARCHAR(50),
    p_ended_at TIMESTAMP,
    p_players JSONB,
    p_spectators JSONB DEFAULT '[]'::JSONB,
    p_allow_spectators BOOLEAN DEFAULT TRUE,
    p_private_game BOOLEAN DEFAULT FALSE
)
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO game (game_id, host_id, room_name, created_by_id, room_code, game_type, status, allow_spectators, private_game, version)
    VALUES (p_game_id, p_host_id, p_room_name, p_created_by_id, p_room_code, p_game_type::VARCHAR, p_status::VARCHAR, COALESCE(p_allow_spectators, TRUE), COALESCE(p_private_game, FALSE), 1)
    ON CONFLICT (game_id) DO UPDATE SET
        host_id = EXCLUDED.host_id,
        room_name = EXCLUDED.room_name,
        created_by_id = EXCLUDED.created_by_id,
        room_code = EXCLUDED.room_code,
        game_type = EXCLUDED.game_type,
        status = EXCLUDED.status,
        allow_spectators = EXCLUDED.allow_spectators,
        private_game = EXCLUDED.private_game,
        version = game.version + 1;

    IF p_match_id IS NOT NULL THEN
        INSERT INTO matches (match_id, game_id, game_mode, ended_at, version)
        VALUES (p_match_id, p_game_id, p_game_mode, p_ended_at, 1)
        ON CONFLICT (match_id) DO UPDATE SET
            game_id = EXCLUDED.game_id,
            game_mode = EXCLUDED.game_mode,
            ended_at = EXCLUDED.ended_at,
            version = matches.version + 1;

        IF p_players IS NOT NULL AND jsonb_array_length(p_players) > 0 THEN
            INSERT INTO match_players (match_id, user_id, nickname, score, is_winner)
            SELECT
                p_match_id,
                (elem->>'user_id')::UUID,
                elem->>'nickname',
                COALESCE((elem->>'score')::INT, 0),
                COALESCE((elem->>'is_winner')::BOOLEAN, FALSE)
            FROM jsonb_array_elements(p_players) AS elem
            ON CONFLICT (match_id, user_id) DO UPDATE SET
                nickname = EXCLUDED.nickname,
                score = EXCLUDED.score,
                is_winner = EXCLUDED.is_winner;
        END IF;

        IF p_spectators IS NOT NULL AND jsonb_array_length(p_spectators) > 0 THEN
            INSERT INTO match_spectators (match_id, user_id, nickname)
            SELECT
                p_match_id,
                (elem->>'user_id')::UUID,
                elem->>'nickname'
            FROM jsonb_array_elements(p_spectators) AS elem
            ON CONFLICT (match_id, user_id) DO UPDATE SET
                nickname = EXCLUDED.nickname;
        END IF;
    END IF;
END;
$$;
