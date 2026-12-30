-- Checksums por tabela (Fase 9 §9.4/§9.5): contagem + hash de linhas ordenadas
-- por todas as colunas em texto. Aplicar identicamente nos dois bancos gêmeos
-- (antes e depois da suíte) e comparar as saídas.
\pset tuples_only on
\pset footer off
SELECT 'admin|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM admin a
UNION ALL
SELECT 'admin_password_reset_token|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM admin_password_reset_token a
UNION ALL
SELECT 'admin_permission|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM admin_permission a
UNION ALL
SELECT 'admin_setup_password_token|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM admin_setup_password_token a
UNION ALL
SELECT 'audit_event|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM audit_event a
UNION ALL
SELECT 'ban_history|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM ban_history a
UNION ALL
SELECT 'friend|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM friend a
UNION ALL
SELECT 'game|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM game a
UNION ALL
SELECT 'item_definition|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM item_definition a
UNION ALL
SELECT 'level|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM level a
UNION ALL
SELECT 'level_reward|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM level_reward a
UNION ALL
SELECT 'match_players|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM match_players a
UNION ALL
SELECT 'match_spectators|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM match_spectators a
UNION ALL
SELECT 'matches|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM matches a
UNION ALL
SELECT 'offer|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM offer a
UNION ALL
SELECT 'offer_reward|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM offer_reward a
UNION ALL
SELECT 'password_reset_code|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM password_reset_code a
UNION ALL
SELECT 'ticket|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM ticket a
UNION ALL
SELECT 'transaction|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM "transaction" a
UNION ALL
SELECT '"user"|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM "user" a
UNION ALL
SELECT 'user_active_effect|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM user_active_effect a
UNION ALL
SELECT 'user_item|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM user_item a
UNION ALL
SELECT 'user_session|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM user_session a
UNION ALL
SELECT 'user_stats|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM user_stats a
UNION ALL
SELECT 'user_wallet|' || count(*) || '|' || coalesce(md5(string_agg(to_jsonb(a)::text, ',' ORDER BY to_jsonb(a)::text)), '<empty>')
  FROM user_wallet a;
