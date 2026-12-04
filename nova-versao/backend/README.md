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
