package br.com.assiduidade.relatorios;

import java.time.LocalDate;
import java.util.List;

public final class RelatorioDtos {
    private RelatorioDtos() {}

    public record TreinamentoOpcao(Long id, String titulo, LocalDate data) {}

    public record ColaboradorResumo(
        Long colaboradorId, String nome, String matricula, String cargo,
        long presencas, long faltas, long participacoes, double taxaAssiduidade
    ) {}

    public record EvolucaoMensal(
        String mes, long presencas, long faltas, double taxaAssiduidade
    ) {}

    public record ResumoResponse(
        long totalTreinamentos, long totalParticipacoes, long totalPresencas,
        long totalFaltas, double taxaAssiduidade, long colaboradoresAbaixo30,
        List<ColaboradorResumo> colaboradores, List<EvolucaoMensal> evolucao
    ) {}

    public record ParticipacaoResponse(
        Long treinamentoId, String treinamento, LocalDate data, LocalDate dataFim,
        boolean presente, String resultado
    ) {}

    public record DetalheResponse(
        Long colaboradorId, String nome, String matricula, String cargo,
        long totalParticipacoes, long totalPresencas, long totalFaltas,
        double taxaAssiduidade, List<ParticipacaoResponse> historico
    ) {}
}
