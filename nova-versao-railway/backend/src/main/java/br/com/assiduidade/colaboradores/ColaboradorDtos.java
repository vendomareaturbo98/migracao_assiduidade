package br.com.assiduidade.colaboradores;

import jakarta.validation.constraints.NotBlank;
import java.util.List;

public final class ColaboradorDtos {
    private ColaboradorDtos() {}
    public record ColaboradorRequest(@NotBlank String nome, String matricula, @NotBlank String cargo,
                                     String unidade, String especialidade) {}
    public record ColaboradorResponse(Long id, String nome, String matricula, String cargo,
                                      boolean ativo, String unidade, String especialidade) {}
    public record LinhaImportacao(String nome, String matricula, String cargo, String chave,
                                  String unidade, String especialidade, String problema) {}
    public record ResultadoImportacao(List<LinhaImportacao> importaveis,
                                       List<LinhaImportacao> excluidosRju,
                                       List<LinhaImportacao> ambiguos,
                                       List<LinhaImportacao> pendentes) {}
    public record ConfirmacaoImportacao(List<LinhaImportacao> registros) {}
    public record ResumoImportacao(int inseridos, int atualizados) {}
}