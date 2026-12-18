# Migração Supabase → Railway PostgreSQL

Este diretório contém um executor isolado para a migração lógica do schema `public`.

## Proteções

- Não executa sem `RUN_MIGRATION=YES`.
- Testa a conectividade antes de qualquer escrita.
- Aborta se o schema `public` do destino já contiver objetos.
- Faz dump em formato custom com PostgreSQL 18 e restaura em transação única.
- Compara a contagem de registros de todas as tabelas públicas, além da quantidade de FKs e índices.
- Não apaga nem altera a origem.

## Variáveis necessárias no serviço temporário

- `SUPABASE_SOURCE_URL`: URI PostgreSQL do Supabase usando Session Pooler (host do pooler, porta 5432). Configurar como segredo no Railway; não compartilhar em chat.
- `TARGET_DATABASE_URL`: referência Railway `${{Postgres.DATABASE_URL}}`.
- `PGSSLMODE=require`.
- `RUN_MIGRATION=NO` inicialmente. Alterar para `YES` apenas após confirmar as duas conexões e a origem correta.

## Execução

O serviço deve usar este diretório como Root Directory, Dockerfile `Dockerfile`, e política de reinício `Never`. Após a execução, verificar o log final `MIGRAÇÃO CONCLUÍDA E VALIDADA.` e conferir as contagens. Manter o Supabase ativo até validar login, colaboradores, treinamentos, presenças internas/externas, relatórios, Anexo 0185 e dashboard no backend apontando para Railway.

Não conectar este executor à produção do backend nem aceitar alterações pendentes do backend como parte da migração. O deploy normal do backend deve ocorrer somente depois da cópia validada.
