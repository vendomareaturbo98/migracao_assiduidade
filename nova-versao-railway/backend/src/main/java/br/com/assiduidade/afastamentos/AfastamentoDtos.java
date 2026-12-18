package br.com.assiduidade.afastamentos;

import java.time.LocalDate;
import java.util.List;

public final class AfastamentoDtos {
    private AfastamentoDtos() {}

    public record Motivo(String codigo, String descricao) {}
    public record ColaboradorOpcao(Long id, String nome, String cargo, String regime) {}
    public record AfastamentoRequest(Long colaboradorId, String tipo, LocalDate dataInicio,
                                     LocalDate dataFim, String observacoes) {}
    public record AfastamentoResponse(Long id, Long colaboradorId, String colaboradorNome,
                                      String cargo, String regime, String tipo,
                                      LocalDate dataInicio, LocalDate dataFim,
                                      LocalDate dataEncerramento, String observacoes,
                                      boolean ativo, boolean vigente) {}
    public record ResumoAfastamentos(List<AfastamentoResponse> afastamentos, int total) {}
}
