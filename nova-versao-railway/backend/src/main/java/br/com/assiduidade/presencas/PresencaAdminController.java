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

    @PostMapping("/treinamentos/{treinamentoId}/nao-elegiveis")
    public void adicionarNaoElegivel(
        @PathVariable Long treinamentoId,
        @RequestBody AdicionarNaoElegivelRequest request
    ) {
        service.adicionarColaboradorNaoElegivel(treinamentoId, request.colaboradorId(), request.motivo());
    }

    @PutMapping("/treinamentos/{treinamentoId}/presencas")
    public void alterarPresenca(
        @PathVariable Long treinamentoId,
        @Valid @RequestBody AlterarPresencaRequest request
    ) {
        service.alterarPresenca(treinamentoId, request);
    }
}
