-- Armazena o nome informado pelo membro externo sem misturar registros com colaboradores internos.
ALTER TABLE membros_externos
    ADD COLUMN IF NOT EXISTS nome TEXT NOT NULL DEFAULT '';
