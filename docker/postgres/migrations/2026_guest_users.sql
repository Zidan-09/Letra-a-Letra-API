-- 2026_guest_users.sql — convidados: email anulavel + invariante de identidade.
-- Idempotente: pode ser reexecutado apos falha parcial sem erro.
-- Aplicar com ON_ERROR_STOP=1 (ver docs/GUEST_USERS_PLAN.md §7.4.1): qualquer erro aborta o deploy.
-- Banco novo: NAO aplicar (schema ja nasce dos consolidados 01..05 atualizados).
-- Banco existente: backup verificado antes, auditoria pre zerada, verificacoes pos depois.

-- 0) Auditoria PRE (esperado: 0 linhas em todas; se alguma retornar >0, PARAR e tratar como incidente de dados)
SELECT count(*) FROM "user" WHERE email IS NULL OR btrim(email) = '';
SELECT count(*) FROM "user" WHERE password_hash IS NOT NULL AND google_id IS NOT NULL;
SELECT lower(email), count(*) FROM "user" GROUP BY 1 HAVING count(*) > 1;

-- 1) DDL (idempotente)
ALTER TABLE "user" ALTER COLUMN email DROP NOT NULL;
ALTER TABLE "user" DROP CONSTRAINT IF EXISTS check_auth_method;
ALTER TABLE "user" DROP CONSTRAINT IF EXISTS check_account_identity;
ALTER TABLE "user" ADD CONSTRAINT check_account_identity CHECK (
       (email IS NULL AND password_hash IS NULL AND google_id IS NULL)
    OR (email IS NOT NULL AND password_hash IS NOT NULL AND google_id IS NULL)
    OR (email IS NOT NULL AND password_hash IS NULL AND google_id IS NOT NULL)
);
CREATE INDEX IF NOT EXISTS idx_user_guest ON "user" ("created_at")
    WHERE email IS NULL AND password_hash IS NULL AND google_id IS NULL;
