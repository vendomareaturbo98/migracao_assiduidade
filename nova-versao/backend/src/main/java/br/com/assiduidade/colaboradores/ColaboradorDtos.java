package br.com.assiduidade.colaboradores;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public final class ColaboradorDtos {
    private ColaboradorDtos() {}
    public record ColaboradorRequest(@NotBlank String nome, String matricula, @NotBlank String cargo) {}
    public record ColaboradorResponse(Long id, String nome, String matricula, String cargo, boolean ativo) {}
    public record LinhaImportacao(String nome, String matricula, String cargo, String chave) {}
    public record ResultadoImportacao(List<LinhaImportacao> importaveis, List<LinhaImportacao> excluidosRju, List<LinhaImportacao> ambiguos) {}
    public record ConfirmacaoImportacao(List<LinhaImportacao> registros) {}
    public record ResumoImportacao(int inseridos, int atualizados) {}
}