package br.com.assiduidade.presencas;

import static br.com.assiduidade.presencas.PresencaExternaDtos.*;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/presenca/externo")
public class PresencaExternaController {
    private final PresencaExternaService service;

    public PresencaExternaController(PresencaExternaService service) {
        this.service = service;
    }

    @GetMapping("/treinamentos")
    public ConsultaResponse consultar(
        @RequestParam String nome,
        @RequestParam String matricula,
        @RequestParam String cargo,
        @RequestParam String vinculo
    ) {
        return service.consultar(nome, matricula, cargo, vinculo);
    }

    @PostMapping("/confirmar")
    @ResponseStatus(HttpStatus.OK)
    public ConfirmacaoResponse confirmar(@Valid @RequestBody ConfirmacaoRequest request) {
        return service.confirmar(request);
    }
}
