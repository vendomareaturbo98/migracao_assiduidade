package br.com.assiduidade.presencas;

import java.util.List;

public final class PresencaAdminDtos {
    private PresencaAdminDtos() {}

    public record ParticipanteResponse(
        String tipoParticipante,
        Long colaboradorId,
        Long membroExternoId,
        String nome,
        String matricula,
        String cargo,
        String vinculo,
        boolean presente,
        String atualizadoEm,
        String observacao
    ) {}

    public record ListaParticipantesResponse(
        Long treinamentoId,
        String treinamento,
        int totalElegiveis,
        int totalPresentes,
        List<ParticipanteResponse> participantes
    ) {}

    public record AlterarPresencaRequest(
        String tipoParticipante,
        Long participanteId,
        Boolean presente,
        String motivo
    ) {}

    public record AdicionarNaoElegivelRequest(Long colaboradorId, String motivo) {}
}
