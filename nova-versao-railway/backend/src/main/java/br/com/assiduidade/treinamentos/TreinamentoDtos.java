package br.com.assiduidade.treinamentos;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class TreinamentoDtos {
    private TreinamentoDtos() {}

    public record TreinamentoRequest(
        @NotBlank String titulo,
        @NotNull LocalDate data,
        LocalDate dataDia2,
        @NotNull LocalTime horaInicio,
        @NotNull LocalTime horaFim,
        @NotNull @DecimalMin("0.25") Double cargaHoraria,
        @NotBlank String publico,
        @NotBlank String situacao,
        String observacoes,
        List<Long> colaboradorIds
    ) {}

    public record TreinamentoResponse(
        Long id,
        String titulo,
        LocalDate data,
        LocalDate dataDia2,
        LocalTime horaInicio,
        LocalTime horaFim,
        Double cargaHoraria,
        String publico,
        String situacao,
        String observacoes,
        int totalElegiveis,
        List<Long> colaboradorIds
    ) {}

    public record SituacaoRequest(@NotBlank String situacao) {}
}
