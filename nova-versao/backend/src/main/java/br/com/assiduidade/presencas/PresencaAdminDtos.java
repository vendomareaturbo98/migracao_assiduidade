package br.com.assiduidade.presencas;

import java.util.List;

public final class PresencaAdminDtos {
    private PresencaAdminDtos() {}

    public record ParticipanteResponse(
        Long colaboradorId,
        String nome,
        String matricula,
        String cargo,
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
}
