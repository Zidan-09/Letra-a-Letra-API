-- 01_extensions.sql
-- Extensões necessárias para geração de UUID e funções criptográficas

CREATE EXTENSION IF NOT EXISTS "pgcrypto";
CREATE EXTENSION IF NOT EXISTS "pg_trgm";
