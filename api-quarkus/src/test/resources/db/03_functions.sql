-- 03_functions.sql
-- Funcoes de leitura (estado final consolidado).

CREATE OR REPLACE FUNCTION sp_user_find_by_id(p_user_id UUID)
RETURNS TABLE(
    user_id UUID,
    username VARCHAR(15),
    email VARCHAR(50),
    password_hash VARCHAR(100),
    google_id VARCHAR(100),
    token_version UUID,
    current_game_id UUID,
    ban_type VARCHAR(50),
    ban_reason VARCHAR(500),
    ban_expires_at TIMESTAMP,
    total_matches INT,
    total_wins INT,
    win_streak INT,
    level INT,
    experience INT,
    ranking_points INT,
    soft_coins BIGINT,
    hard_gems BIGINT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        u.user_id,
        u.username,
        u.email,
        u.password_hash,
        u.google_id,
        u.token_version,
        u.current_game_id,
        b.type::VARCHAR(50) AS ban_type,
        b.reason::VARCHAR(500) AS ban_reason,
        b.expires_at AS ban_expires_at,
        s.total_matches,
        s.total_wins,
        s.win_streak,
        s.level,
        s.experience,
        s.ranking_points,
        w.soft_coins,
        w.hard_gems,
        u.created_at
    FROM "user" u
    JOIN user_stats s ON s.user_id = u.user_id
    JOIN user_wallet w ON w.user_id = u.user_id
    LEFT JOIN ban_history b ON b.user_id = u.user_id
        AND b.removed_at IS NULL
        AND (b.expires_at IS NULL OR b.expires_at > NOW())
    WHERE u.user_id = p_user_id;
END;
$$;

CREATE OR REPLACE FUNCTION sp_user_find_by_username(p_username VARCHAR)
RETURNS TABLE(
    user_id UUID,
    username VARCHAR(15),
    email VARCHAR(50),
    password_hash VARCHAR(100),
    google_id VARCHAR(100),
    token_version UUID,
    current_game_id UUID,
    ban_type VARCHAR(50),
    ban_reason VARCHAR(500),
    ban_expires_at TIMESTAMP,
    total_matches INT,
    total_wins INT,
    win_streak INT,
    level INT,
    experience INT,
    ranking_points INT,
    soft_coins BIGINT,
    hard_gems BIGINT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        u.user_id,
        u.username,
        u.email,
        u.password_hash,
        u.google_id,
        u.token_version,
        u.current_game_id,
        b.type::VARCHAR(50) AS ban_type,
        b.reason::VARCHAR(500) AS ban_reason,
        b.expires_at AS ban_expires_at,
        s.total_matches,
        s.total_wins,
        s.win_streak,
        s.level,
        s.experience,
        s.ranking_points,
        w.soft_coins,
        w.hard_gems,
        u.created_at
    FROM "user" u
    JOIN user_stats s ON s.user_id = u.user_id
    JOIN user_wallet w ON w.user_id = u.user_id
    LEFT JOIN ban_history b ON b.user_id = u.user_id
        AND b.removed_at IS NULL
        AND (b.expires_at IS NULL OR b.expires_at > NOW())
    WHERE u.username = p_username;
END;
$$;

CREATE OR REPLACE FUNCTION sp_user_find_by_email(p_email VARCHAR)
RETURNS TABLE(
    user_id UUID,
    username VARCHAR(15),
    email VARCHAR(50),
    password_hash VARCHAR(100),
    google_id VARCHAR(100),
    token_version UUID,
    current_game_id UUID,
    ban_type VARCHAR(50),
    ban_reason VARCHAR(500),
    ban_expires_at TIMESTAMP,
    total_matches INT,
    total_wins INT,
    win_streak INT,
    level INT,
    experience INT,
    ranking_points INT,
    soft_coins BIGINT,
    hard_gems BIGINT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        u.user_id,
        u.username,
        u.email,
        u.password_hash,
        u.google_id,
        u.token_version,
        u.current_game_id,
        b.type::VARCHAR(50) AS ban_type,
        b.reason::VARCHAR(500) AS ban_reason,
        b.expires_at AS ban_expires_at,
        s.total_matches,
        s.total_wins,
        s.win_streak,
        s.level,
        s.experience,
        s.ranking_points,
        w.soft_coins,
        w.hard_gems,
        u.created_at
    FROM "user" u
    JOIN user_stats s ON s.user_id = u.user_id
    JOIN user_wallet w ON w.user_id = u.user_id
    LEFT JOIN ban_history b ON b.user_id = u.user_id
        AND b.removed_at IS NULL
        AND (b.expires_at IS NULL OR b.expires_at > NOW())
    WHERE u.email = p_email;
END;
$$;

CREATE OR REPLACE FUNCTION sp_user_find_by_google_id(p_google_id VARCHAR)
RETURNS TABLE(
    user_id UUID,
    username VARCHAR(15),
    email VARCHAR(50),
    password_hash VARCHAR(100),
    google_id VARCHAR(100),
    token_version UUID,
    current_game_id UUID,
    ban_type VARCHAR(50),
    ban_reason VARCHAR(500),
    ban_expires_at TIMESTAMP,
    total_matches INT,
    total_wins INT,
    win_streak INT,
    level INT,
    experience INT,
    ranking_points INT,
    soft_coins BIGINT,
    hard_gems BIGINT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        u.user_id,
        u.username,
        u.email,
        u.password_hash,
        u.google_id,
        u.token_version,
        u.current_game_id,
        b.type::VARCHAR(50) AS ban_type,
        b.reason::VARCHAR(500) AS ban_reason,
        b.expires_at AS ban_expires_at,
        s.total_matches,
        s.total_wins,
        s.win_streak,
        s.level,
        s.experience,
        s.ranking_points,
        w.soft_coins,
        w.hard_gems,
        u.created_at
    FROM "user" u
    JOIN user_stats s ON s.user_id = u.user_id
    JOIN user_wallet w ON w.user_id = u.user_id
    LEFT JOIN ban_history b ON b.user_id = u.user_id
        AND b.removed_at IS NULL
        AND (b.expires_at IS NULL OR b.expires_at > NOW())
    WHERE u.google_id = p_google_id;
END;
$$;

CREATE OR REPLACE FUNCTION sp_user_find_by_ids(p_user_ids UUID[])
RETURNS TABLE(
    user_id UUID,
    username VARCHAR(15),
    email VARCHAR(50),
    password_hash VARCHAR(100),
    google_id VARCHAR(100),
    token_version UUID,
    current_game_id UUID,
    ban_type VARCHAR(50),
    ban_reason VARCHAR(500),
    ban_expires_at TIMESTAMP,
    total_matches INT,
    total_wins INT,
    win_streak INT,
    level INT,
    experience INT,
    ranking_points INT,
    soft_coins BIGINT,
    hard_gems BIGINT,
    created_at TIMESTAMPTZ
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        u.user_id,
        u.username,
        u.email,
        u.password_hash,
        u.google_id,
        u.token_version,
        u.current_game_id,
        b.type::VARCHAR(50) AS ban_type,
        b.reason::VARCHAR(500) AS ban_reason,
        b.expires_at AS ban_expires_at,
        s.total_matches,
        s.total_wins,
        s.win_streak,
        s.level,
        s.experience,
        s.ranking_points,
        w.soft_coins,
        w.hard_gems,
        u.created_at
    FROM "user" u
    JOIN user_stats s ON s.user_id = u.user_id
    JOIN user_wallet w ON w.user_id = u.user_id
    LEFT JOIN ban_history b ON b.user_id = u.user_id
        AND b.removed_at IS NULL
        AND (b.expires_at IS NULL OR b.expires_at > NOW())
    WHERE u.user_id = ANY (p_user_ids);
END;
$$;

CREATE OR REPLACE FUNCTION sp_user_find_page(
    p_limit INT,
    p_offset INT
)
RETURNS TABLE(
    user_id UUID,
    username VARCHAR(15),
    email VARCHAR(50),
    password_hash VARCHAR(100),
    google_id VARCHAR(100),
    token_version UUID,
    current_game_id UUID,
    ban_type VARCHAR(50),
    ban_reason VARCHAR(500),
    ban_expires_at TIMESTAMP,
    total_matches INT,
    total_wins INT,
    win_streak INT,
    level INT,
    experience INT,
    ranking_points INT,
    soft_coins BIGINT,
    hard_gems BIGINT,
    created_at TIMESTAMPTZ,
    total_count BIGINT
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        u.user_id,
        u.username,
        u.email,
        u.password_hash,
        u.google_id,
        u.token_version,
        u.current_game_id,
        b.type::VARCHAR(50) AS ban_type,
        b.reason::VARCHAR(500) AS ban_reason,
        b.expires_at AS ban_expires_at,
        s.total_matches,
        s.total_wins,
        s.win_streak,
        s.level,
        s.experience,
        s.ranking_points,
        w.soft_coins,
        w.hard_gems,
        u.created_at,
        COUNT(*) OVER() AS total_count
    FROM "user" u
    JOIN user_stats s ON s.user_id = u.user_id
    JOIN user_wallet w ON w.user_id = u.user_id
    LEFT JOIN ban_history b ON b.user_id = u.user_id
        AND b.removed_at IS NULL
        AND (b.expires_at IS NULL OR b.expires_at > NOW())
    ORDER BY u.created_at ASC
    LIMIT p_limit OFFSET p_offset;
END;
$$;

CREATE OR REPLACE FUNCTION sp_offer_find_by_id(p_offer_id UUID)
RETURNS TABLE(
    offer_id UUID,
    title VARCHAR(100),
    coin_type VARCHAR(50),
    price NUMERIC(10,2),
    active BOOLEAN,
    repeatable BOOLEAN,
    has_expiration BOOLEAN,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ,
    rewards JSONB
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        o.offer_id,
        o.title,
        o.coin_type,
        o.price,
        o.active,
        o.repeatable,
        o.has_expiration,
        o.expires_at,
        o.created_at,
        COALESCE(
            (SELECT jsonb_agg(jsonb_build_object(
                'offer_reward_id', orw.offer_reward_id,
                'offer_id', orw.offer_id,
                'reward_type', orw.reward_type,
                'reward_reference', orw.reward_reference,
                'quantity', orw.quantity,
                'item', CASE WHEN orw.reward_type = 'ITEM' THEN
                    jsonb_build_object(
                        'item_id', d.item_id,
                        'name', d.name,
                        'kind', d.kind,
                        'category', d.category,
                        'available', d.available
                    ) ELSE NULL END
            ))
            FROM offer_reward orw
            LEFT JOIN item_definition d ON d.item_id = orw.reward_reference AND orw.reward_type = 'ITEM'
            WHERE orw.offer_id = o.offer_id),
            '[]'::JSONB
        ) AS rewards
    FROM offer o
    WHERE o.offer_id = p_offer_id;
END;
$$;

CREATE OR REPLACE FUNCTION sp_offer_find_active()
RETURNS TABLE(
    offer_id UUID,
    title VARCHAR(100),
    coin_type VARCHAR(50),
    price NUMERIC(10,2),
    active BOOLEAN,
    repeatable BOOLEAN,
    has_expiration BOOLEAN,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ,
    rewards JSONB
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        o.offer_id,
        o.title,
        o.coin_type,
        o.price,
        o.active,
        o.repeatable,
        o.has_expiration,
        o.expires_at,
        o.created_at,
        COALESCE(
            (SELECT jsonb_agg(jsonb_build_object(
                'offer_reward_id', orw.offer_reward_id,
                'offer_id', orw.offer_id,
                'reward_type', orw.reward_type,
                'reward_reference', orw.reward_reference,
                'quantity', orw.quantity,
                'item', CASE WHEN orw.reward_type = 'ITEM' THEN
                    jsonb_build_object(
                        'item_id', d.item_id,
                        'name', d.name,
                        'kind', d.kind,
                        'category', d.category,
                        'available', d.available
                    ) ELSE NULL END
            ))
            FROM offer_reward orw
            LEFT JOIN item_definition d ON d.item_id = orw.reward_reference AND orw.reward_type = 'ITEM'
            WHERE orw.offer_id = o.offer_id),
            '[]'::JSONB
        ) AS rewards
    FROM offer o
    WHERE o.active = TRUE;
END;
$$;

CREATE OR REPLACE FUNCTION sp_offer_find_page(
    p_limit INT,
    p_offset INT,
    p_sort_field VARCHAR(50) DEFAULT 'created_at',
    p_sort_dir VARCHAR(4) DEFAULT 'ASC'
)
RETURNS TABLE(
    offer_id UUID,
    title VARCHAR(100),
    coin_type VARCHAR(50),
    price NUMERIC(10,2),
    active BOOLEAN,
    repeatable BOOLEAN,
    has_expiration BOOLEAN,
    expires_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ,
    rewards JSONB,
    total_count BIGINT
)
LANGUAGE plpgsql AS $$
DECLARE
    v_dir TEXT := CASE WHEN UPPER(p_sort_dir) = 'DESC' THEN 'DESC' ELSE 'ASC' END;
BEGIN
    RETURN QUERY
    EXECUTE format(
        'SELECT
            o.offer_id,
            o.title,
            o.coin_type,
            o.price,
            o.active,
            o.repeatable,
            o.has_expiration,
            o.expires_at,
            o.created_at,
            COALESCE(
                (SELECT jsonb_agg(jsonb_build_object(
                    ''offer_reward_id'', orw.offer_reward_id,
                    ''offer_id'', orw.offer_id,
                    ''reward_type'', orw.reward_type,
                    ''reward_reference'', orw.reward_reference,
                    ''quantity'', orw.quantity,
                    ''item'', CASE WHEN orw.reward_type = ''ITEM'' THEN
                        jsonb_build_object(
                            ''item_id'', d.item_id,
                            ''name'', d.name,
                            ''kind'', d.kind,
                            ''category'', d.category,
                            ''available'', d.available
                        ) ELSE NULL END
                ))
                FROM offer_reward orw
                LEFT JOIN item_definition d ON d.item_id = orw.reward_reference AND orw.reward_type = ''ITEM''
                WHERE orw.offer_id = o.offer_id),
                ''[]''::JSONB
            ) AS rewards,
            COUNT(*) OVER() AS total_count
        FROM offer o
        ORDER BY o.%I %s NULLS LAST
        LIMIT $1 OFFSET $2',
        CASE
            WHEN p_sort_field IN ('title', 'price', 'created_at', 'expires_at', 'active') THEN p_sort_field
            ELSE 'created_at'
        END,
        v_dir
    )
    USING p_limit, p_offset;
END;
$$;

CREATE OR REPLACE FUNCTION sp_level_find_by_id(p_level_id UUID)
RETURNS TABLE(
    level_id UUID,
    level_value INT,
    rewards JSONB
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        l.level_id,
        l.level AS level_value,
        COALESCE(
            (SELECT jsonb_agg(jsonb_build_object(
                'level_reward_id', lrw.level_reward_id,
                'level_id', lrw.level_id,
                'reward_type', lrw.reward_type,
                'reward_reference', lrw.reward_reference,
                'quantity', lrw.quantity,
                'item', CASE WHEN lrw.reward_type = 'ITEM' THEN
                    jsonb_build_object(
                        'item_id', d.item_id,
                        'name', d.name,
                        'kind', d.kind,
                        'category', d.category,
                        'available', d.available
                    ) ELSE NULL END
            ))
            FROM level_reward lrw
            LEFT JOIN item_definition d ON d.item_id = lrw.reward_reference AND lrw.reward_type = 'ITEM'
            WHERE lrw.level_id = l.level_id),
            '[]'::JSONB
        ) AS rewards
    FROM level l
    WHERE l.level_id = p_level_id;
END;
$$;

CREATE OR REPLACE FUNCTION sp_level_find_by_value(p_level_value INT)
RETURNS TABLE(
    level_id UUID,
    level_value INT,
    rewards JSONB
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        l.level_id,
        l.level AS level_value,
        COALESCE(
            (SELECT jsonb_agg(jsonb_build_object(
                'level_reward_id', lrw.level_reward_id,
                'level_id', lrw.level_id,
                'reward_type', lrw.reward_type,
                'reward_reference', lrw.reward_reference,
                'quantity', lrw.quantity,
                'item', CASE WHEN lrw.reward_type = 'ITEM' THEN
                    jsonb_build_object(
                        'item_id', d.item_id,
                        'name', d.name,
                        'kind', d.kind,
                        'category', d.category,
                        'available', d.available
                    ) ELSE NULL END
            ))
            FROM level_reward lrw
            LEFT JOIN item_definition d ON d.item_id = lrw.reward_reference AND lrw.reward_type = 'ITEM'
            WHERE lrw.level_id = l.level_id),
            '[]'::JSONB
        ) AS rewards
    FROM level l
    WHERE l.level = p_level_value;
END;
$$;

CREATE OR REPLACE FUNCTION sp_level_find_page(
    p_limit INT,
    p_offset INT,
    p_sort_field VARCHAR(50) DEFAULT 'level',
    p_sort_dir VARCHAR(4) DEFAULT 'ASC'
)
RETURNS TABLE(
    level_id UUID,
    level_value INT,
    rewards JSONB,
    total_count BIGINT
)
LANGUAGE plpgsql AS $$
DECLARE
    v_dir TEXT := CASE WHEN UPPER(p_sort_dir) = 'DESC' THEN 'DESC' ELSE 'ASC' END;
BEGIN
    RETURN QUERY
    EXECUTE format(
        'SELECT
            l.level_id,
            l.level AS level_value,
            COALESCE(
                (SELECT jsonb_agg(jsonb_build_object(
                    ''level_reward_id'', lrw.level_reward_id,
                    ''level_id'', lrw.level_id,
                    ''reward_type'', lrw.reward_type,
                    ''reward_reference'', lrw.reward_reference,
                    ''quantity'', lrw.quantity,
                    ''item'', CASE WHEN lrw.reward_type = ''ITEM'' THEN
                        jsonb_build_object(
                            ''item_id'', d.item_id,
                            ''name'', d.name,
                            ''kind'', d.kind,
                            ''category'', d.category,
                            ''available'', d.available
                        ) ELSE NULL END
                ))
                FROM level_reward lrw
                LEFT JOIN item_definition d ON d.item_id = lrw.reward_reference AND lrw.reward_type = ''ITEM''
                WHERE lrw.level_id = l.level_id),
                ''[]''::JSONB
            ) AS rewards,
            COUNT(*) OVER() AS total_count
        FROM level l
        ORDER BY l.%I %s NULLS LAST
        LIMIT $1 OFFSET $2',
        CASE
            WHEN p_sort_field IN ('level', 'created_at') THEN p_sort_field
            ELSE 'level'
        END,
        v_dir
    )
    USING p_limit, p_offset;
END;
$$;

CREATE OR REPLACE FUNCTION sp_level_find_biggest()
RETURNS INT
LANGUAGE plpgsql AS $$
DECLARE v_max INT;
BEGIN
    SELECT MAX(level) INTO v_max FROM level;
    RETURN COALESCE(v_max, 0);
END;
$$;

CREATE OR REPLACE FUNCTION sp_admin_find_by_id(p_admin_id UUID)
RETURNS TABLE(
    admin_id UUID,
    name VARCHAR(50),
    email VARCHAR(50),
    password_hash VARCHAR(100),
    token_version UUID,
    is_super BOOLEAN,
    created_at TIMESTAMPTZ,
    permissions JSONB
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        a.admin_id,
        a.name,
        a.email,
        a.password_hash,
        a.token_version,
        a.is_super,
        a.created_at,
        COALESCE(
            (SELECT jsonb_agg(jsonb_build_object('permission_key', ap.permission_key, 'action', ap.action))
             FROM admin_permission ap WHERE ap.admin_id = a.admin_id),
            '[]'::JSONB
        ) AS permissions
    FROM admin a WHERE a.admin_id = p_admin_id;
END;
$$;

CREATE OR REPLACE FUNCTION sp_admin_find_by_email(p_email VARCHAR)
RETURNS TABLE(
    admin_id UUID,
    name VARCHAR(50),
    email VARCHAR(50),
    password_hash VARCHAR(100),
    token_version UUID,
    is_super BOOLEAN,
    created_at TIMESTAMPTZ,
    permissions JSONB
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        a.admin_id,
        a.name,
        a.email,
        a.password_hash,
        a.token_version,
        a.is_super,
        a.created_at,
        COALESCE(
            (SELECT jsonb_agg(jsonb_build_object('permission_key', ap.permission_key, 'action', ap.action))
             FROM admin_permission ap WHERE ap.admin_id = a.admin_id),
            '[]'::JSONB
        ) AS permissions
    FROM admin a WHERE a.email = p_email;
END;
$$;

CREATE OR REPLACE FUNCTION sp_admin_find_page(p_limit INT, p_offset INT)
RETURNS TABLE(
    admin_id UUID,
    name VARCHAR(50),
    email VARCHAR(50),
    password_hash VARCHAR(100),
    token_version UUID,
    is_super BOOLEAN,
    created_at TIMESTAMPTZ,
    permissions JSONB,
    total_count BIGINT
)
LANGUAGE plpgsql AS $$
BEGIN
    RETURN QUERY
    SELECT
        a.admin_id,
        a.name,
        a.email,
        a.password_hash,
        a.token_version,
        a.is_super,
        a.created_at,
        COALESCE(
            (SELECT jsonb_agg(jsonb_build_object('permission_key', ap.permission_key, 'action', ap.action))
             FROM admin_permission ap WHERE ap.admin_id = a.admin_id),
            '[]'::JSONB
        ) AS permissions,
        COUNT(*) OVER() AS total_count
    FROM admin a
    ORDER BY a.created_at ASC
    LIMIT p_limit OFFSET p_offset;
END;
$$;
