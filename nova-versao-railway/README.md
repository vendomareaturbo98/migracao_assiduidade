# Nova versão — Sistema de Assiduidade

## Estrutura
- `backend/`: API Spring Boot (Java 21).
- `frontend/`: interface React + Vite.

## Executar no GitHub Codespaces

Abra dois terminais na raiz do repositório.

### 1. Backend
```bash
cd nova-versao/backend
mvn test
mvn spring-boot:run
```

A API inicia na porta 8080. Configure `DATABASE_URL`, `DB_USERNAME` e `DB_PASSWORD` para apontar exclusivamente para um PostgreSQL local/de desenvolvimento que já tenha o schema do sistema.

### 2. Frontend
Em outro terminal:
```bash
cd nova-versao/frontend
npm install
npm run build
npm run dev
```

Abra a porta 5173 no Codespaces. O Vite encaminha automaticamente as chamadas `/api` para `http://localhost:8080`. Se o backend estiver em outra porta, defina `VITE_BACKEND_PROXY` antes de iniciar o Vite.

## Primeiro fluxo para validar
1. Acesse **Colaboradores**.
2. Confira a listagem.
3. Cadastre um colaborador de teste com nome e cargo.
4. Edite o registro.
5. Inative e reative o mesmo registro.
6. Teste uma planilha CSV/XLSX com poucos registros; primeiro analise, confira os grupos e só então confirme.

Use dados fictícios ou uma cópia local do banco. Não configure credenciais de produção.
