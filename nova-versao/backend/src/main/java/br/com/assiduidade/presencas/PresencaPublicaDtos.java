package br.com.assiduidade.presencas;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.time.LocalDate;
import java.time.LocalTime;
import java.util.List;

public final class PresencaPublicaDtos {
    private PresencaPublicaDtos() {}

    public record ConfirmacaoRequest(
        @NotBlank String matricula,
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

    public record ConfirmacaoResponse(
        String mensagem,
        String treinamento
    ) {}
    
    public record ConsultaResponse(
        String nome,
        List<TreinamentoDisponivel> treinamentos
    ) {}
}