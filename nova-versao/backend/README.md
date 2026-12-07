# Backend — Spring Boot

## Requisitos
- JDK 21
- Maven 3.9+
- PostgreSQL local para testes de integração

## Configuração local
O backend utiliza PostgreSQL por meio das variáveis:
- `DATABASE_URL` (padrão: `jdbc:postgresql://localhost:5432/assiduidade`)
- `DB_USERNAME`
- `DB_PASSWORD`

Configure somente um banco local/de desenvolvimento. Não utilize credenciais ou endereço do banco de produção nesta etapa. O backend não cria nem altera tabelas automaticamente; o schema precisa existir antes de executar consultas do módulo.

## Executar
Na pasta `nova-versao/backend`:

```bash
mvn test
mvn spring-boot:run
```

Verificação: `GET http://localhost:8080/api/health`.

## API de colaboradores
- `GET /api/colaboradores?ativos=true` — lista ativos; use `ativos=false` para listar todos.
- `GET /api/colaboradores/{id}` — consulta um colaborador.
- `POST /api/colaboradores` — cadastro manual; JSON com `nome`, `matricula` e `cargo`.
- `PUT /api/colaboradores/{id}` — edição.
- `PATCH /api/colaboradores/{id}/status?ativo=false` — inativa sem excluir histórico; `ativo=true` reativa.
- `POST /api/colaboradores/importacao/abas` — multipart com campo `arquivo`; retorna as abas disponíveis de uma planilha Excel.
- `POST /api/colaboradores/importacao/analisar` — multipart com campo `arquivo` (CSV, XLS ou XLSX) e parâmetro opcional `aba` para Excel. Não grava dados.
- `POST /api/colaboradores/importacao/confirmar` — recebe `{"registros":[...]}` com os registros aprovados na análise e grava em transação.

A análise de importação retorna três grupos: `importaveis`, `excluidosRju` e `ambiguos`. Somente a confirmação executa gravações. A importação atualiza colaboradores existentes pela chave normalizada e os reativa.


## API de afastamentos
Antes de iniciar a nova versão, execute manualmente no projeto Supabase **assiduidade-dev** o script `src/main/resources/db/migration/V2__afastamentos_datas_opcionais.sql`. Ele torna a data final opcional e adiciona a data de encerramento, preservando os registros existentes. O script não deve ser executado no banco de produção.

- `GET /api/afastamentos/colaboradores` — lista colaboradores ativos e o regime identificado pelo sufixo RJU no cargo.
- `GET /api/afastamentos/motivos?colaboradorId={id}` — retorna o catálogo de motivos conforme o regime.
- `GET /api/afastamentos` — lista afastamentos vigentes hoje. A data final é inclusiva: o colaborador permanece afastado durante o último dia informado e retorna à lista no dia seguinte.
- `GET /api/afastamentos?historico=true` — lista registros encerrados, períodos já finalizados e afastamentos futuros agendados.
- `POST /api/afastamentos` — registra afastamento com `colaboradorId`, `tipo`, `dataInicio`, `dataFim` (opcional) e `observacoes`.
- `PATCH /api/afastamentos/{id}/encerrar` — encerra manualmente um afastamento sem apagar seu histórico.

O catálogo RJU utiliza a Lei nº 8.112/1990 como referência. Para empregados Ebserh, os motivos são referências administrativas e devem ser conferidos com a CLT, ACT vigente e normas internas. O sistema não calcula concessão, duração legal ou elegibilidade; esses dados devem ser validados pela gestão de pessoas.
