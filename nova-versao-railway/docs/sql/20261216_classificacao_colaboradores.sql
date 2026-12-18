-- Executar uma única vez no SQL Editor do Supabase antes de iniciar a versão atualizada.
-- A alteração é aditiva: preserva os colaboradores e todos os vínculos existentes.
ALTER TABLE public.colaboradores
    ADD COLUMN IF NOT EXISTS unidade VARCHAR(40),
    ADD COLUMN IF NOT EXISTS especialidade VARCHAR(80);

CREATE INDEX IF NOT EXISTS idx_colaboradores_unidade_ativo
    ON public.colaboradores (unidade, ativo);

CREATE INDEX IF NOT EXISTS idx_colaboradores_especialidade_ativo
    ON public.colaboradores (especialidade, ativo);
