-- Executar somente no banco assiduidade-dev.
-- Mantém todos os treinamentos existentes; data_dia2 nula representa um dia.
ALTER TABLE treinamentos
    ADD COLUMN IF NOT EXISTS data_dia2 TEXT;

CREATE INDEX IF NOT EXISTS idx_treinamentos_data_dia2
    ON treinamentos (data_dia2);
