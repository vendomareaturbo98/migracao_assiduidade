package br.com.assiduidade.presencas;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class PresencaExternaDtos {
    private PresencaExternaDtos() {}

    public record ConsultaRequest(
        @NotBlank String nome,
        @NotBlank String matricula,
        @NotBlank String cargo,
        @NotBlank String vinculo
    ) {}

    public record ConfirmacaoRequest(
        @NotBlank String nome,
        @NotBlank String matricula,
        @NotBlank String cargo,
        @NotBlank String vinculo,
        @NotNull Long treinamentoId
    ) {}

    public record TreinamentoDisponivel(
        Long id,
        String titulo,
        LocalDate data,
        LocalDate dataDia2,
        LocalTime horaInicio,
        LocalTime horaFim,
        Double cargaHoraria,
        boolean confirmada
    ) {}

    public record ConsultaResponse(List<TreinamentoDisponivel> treinamentos) {}

    public record ConfirmacaoResponse(String mensagem, String treinamento) {}
}
