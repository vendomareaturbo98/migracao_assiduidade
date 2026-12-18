-- Presença de membros externos e trilha de alterações administrativas
CREATE TABLE IF NOT EXISTS membros_externos (
    id BIGSERIAL PRIMARY KEY,
    matricula TEXT NOT NULL UNIQUE,
    cargo TEXT NOT NULL CHECK (cargo IN (
        'Enfermeiro',
        'Técnico de Enfermagem',
        'Auxiliar de Enfermagem',
        'Acadêmico de Enfermagem',
        'Acadêmico de Técnico de Enfermagem'
    )),
    vinculo TEXT NOT NULL CHECK (vinculo IN ('Ebserh', 'UFU', 'ESTES')),
    criado_em TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP::text
);

CREATE TABLE IF NOT EXISTS presencas_externos (
    id BIGSERIAL PRIMARY KEY,
    treinamento_id BIGINT NOT NULL REFERENCES treinamentos(id),
    membro_externo_id BIGINT NOT NULL REFERENCES membros_externos(id),
    presente INTEGER NOT NULL DEFAULT 1,
    observacao TEXT NOT NULL DEFAULT '',
    atualizado_em TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP::text,
    CONSTRAINT uq_presencas_externos_treinamento_membro
        UNIQUE (treinamento_id, membro_externo_id)
);

CREATE INDEX IF NOT EXISTS idx_presencas_externos_treinamento
    ON presencas_externos (treinamento_id);

CREATE TABLE IF NOT EXISTS presencas_admin_auditoria (
    id BIGSERIAL PRIMARY KEY,
    treinamento_id BIGINT NOT NULL,
    tipo_participante TEXT NOT NULL CHECK (tipo_participante IN ('COLABORADOR', 'EXTERNO')),
    participante_id BIGINT NOT NULL,
    matricula TEXT NOT NULL,
    acao TEXT NOT NULL CHECK (acao IN ('ADICIONOU', 'REMOVEU')),
    motivo TEXT NOT NULL,
    criado_em TEXT NOT NULL DEFAULT CURRENT_TIMESTAMP::text
);
