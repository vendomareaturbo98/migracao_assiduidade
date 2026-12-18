#!/usr/bin/env bash
set -Eeuo pipefail

log() { printf '[migration] %s\n' "$*"; }
fail() { log "ERRO: $*"; exit 1; }

[[ "${RUN_MIGRATION:-}" == "YES" ]] || fail "Execução bloqueada. Defina RUN_MIGRATION=YES somente após revisar as variáveis."
[[ -n "${SUPABASE_SOURCE_URL:-}" ]] || fail "SUPABASE_SOURCE_URL não configurada."
[[ -n "${TARGET_DATABASE_URL:-}" ]] || fail "TARGET_DATABASE_URL não configurada."

export PGCONNECT_TIMEOUT=15
export PGSSLMODE="${PGSSLMODE:-require}"

log "Testando conexão com a origem Supabase..."
psql "$SUPABASE_SOURCE_URL" -X -v ON_ERROR_STOP=1 -Atqc "SELECT version();" >/dev/null
log "Origem acessível."

log "Testando conexão com o PostgreSQL Railway..."
psql "$TARGET_DATABASE_URL" -X -v ON_ERROR_STOP=1 -Atqc "SELECT version();" >/dev/null
log "Destino acessível."

TARGET_OBJECTS="$(psql "$TARGET_DATABASE_URL" -X -v ON_ERROR_STOP=1 -Atqc "SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace WHERE n.nspname='public' AND c.relkind IN ('r','p','v','m','S','f');")"
[[ "$TARGET_OBJECTS" == "0" ]] || fail "O schema public do destino não está vazio ($TARGET_OBJECTS objetos). Nada foi sobrescrito."

log "Contando registros da origem antes da cópia..."
psql "$SUPABASE_SOURCE_URL" -X -v ON_ERROR_STOP=1 -Atq > /tmp/source-counts.txt <<'SQL'
SELECT format(
  'SELECT %L || ''|'' || count(*) FROM %I.%I;',
  schemaname || '.' || tablename, schemaname, tablename
)
FROM pg_tables
WHERE schemaname = 'public'
ORDER BY tablename
\gexec
SQL

log "Gerando backup lógico PostgreSQL 18..."
pg_dump "$SUPABASE_SOURCE_URL" --format=custom --schema=public --no-owner --no-acl --verbose --file=/tmp/supabase.dump

log "Restaurando no PostgreSQL Railway..."
pg_restore --dbname="$TARGET_DATABASE_URL" --no-owner --no-acl --exit-on-error --single-transaction /tmp/supabase.dump

log "Validando contagem de registros de todas as tabelas..."
psql "$TARGET_DATABASE_URL" -X -v ON_ERROR_STOP=1 -Atq > /tmp/target-counts.txt <<'SQL'
SELECT format(
  'SELECT %L || ''|'' || count(*) FROM %I.%I;',
  schemaname || '.' || tablename, schemaname, tablename
)
FROM pg_tables
WHERE schemaname = 'public'
ORDER BY tablename
\gexec
SQL

diff -u /tmp/source-counts.txt /tmp/target-counts.txt || fail "As contagens não coincidem. Mantenha o Supabase como banco oficial e investigue a diferença."

log "Validando constraints e índices..."
SOURCE_FKS="$(psql "$SUPABASE_SOURCE_URL" -X -v ON_ERROR_STOP=1 -Atqc "SELECT count(*) FROM information_schema.table_constraints WHERE constraint_schema='public' AND constraint_type='FOREIGN KEY';")"
TARGET_FKS="$(psql "$TARGET_DATABASE_URL" -X -v ON_ERROR_STOP=1 -Atqc "SELECT count(*) FROM information_schema.table_constraints WHERE constraint_schema='public' AND constraint_type='FOREIGN KEY';")"
SOURCE_INDEXES="$(psql "$SUPABASE_SOURCE_URL" -X -v ON_ERROR_STOP=1 -Atqc "SELECT count(*) FROM pg_indexes WHERE schemaname='public';")"
TARGET_INDEXES="$(psql "$TARGET_DATABASE_URL" -X -v ON_ERROR_STOP=1 -Atqc "SELECT count(*) FROM pg_indexes WHERE schemaname='public';")"

[[ "$SOURCE_FKS" == "$TARGET_FKS" ]] || fail "Quantidade de chaves estrangeiras divergente: origem=$SOURCE_FKS destino=$TARGET_FKS."
[[ "$SOURCE_INDEXES" == "$TARGET_INDEXES" ]] || fail "Quantidade de índices divergente: origem=$SOURCE_INDEXES destino=$TARGET_INDEXES."

log "MIGRAÇÃO CONCLUÍDA E VALIDADA."
log "Tabelas e contagens:"
cat /tmp/source-counts.txt
log "Chaves estrangeiras: $TARGET_FKS | Índices: $TARGET_INDEXES"
