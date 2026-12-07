package br.com.assiduidade.presencas;

import static br.com.assiduidade.presencas.PresencaAdminDtos.*;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/presencas")
public class PresencaAdminController {
    private final PresencaAdminService service;

    public PresencaAdminController(PresencaAdminService service) {
        this.service = service;
    }

    @GetMapping("/treinamentos/{treinamentoId}")
    public ListaParticipantesResponse listarParticipantes(
        @PathVariable Long treinamentoId
    ) {
        return service.listarParticipantes(treinamentoId);
    }

    @PutMapping("/treinamentos/{treinamentoId}/presencas")
    public void alterarPresenca(
        @PathVariable Long treinamentoId,
        @Valid @RequestBody AlterarPresencaRequest request
    ) {
        service.alterarPresenca(treinamentoId, request);
    }
}
