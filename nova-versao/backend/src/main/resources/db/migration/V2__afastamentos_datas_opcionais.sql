-- Executar somente no banco assiduidade-dev.
-- Mantém os registros existentes e permite afastamentos sem previsão de retorno.
ALTER TABLE afastamentos ALTER COLUMN data_fim DROP NOT NULL;
ALTER TABLE afastamentos ADD COLUMN IF NOT EXISTS data_encerramento DATE;
CREATE INDEX IF NOT EXISTS idx_afastamentos_ativo_datas
    ON afastamentos (ativo, data_inicio, data_fim);
