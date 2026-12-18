package br.com.assiduidade.presencas;

import static br.com.assiduidade.presencas.PresencaPublicaDtos.*;

import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/presenca")
public class PresencaPublicaController {
    private final PresencaPublicaService service;

    public PresencaPublicaController(PresencaPublicaService service) {
        this.service = service;
    }

    @GetMapping("/treinamentos")
    public ConsultaResponse consultar(@RequestParam String matricula) {
        return service.consultar(matricula);
    }

    @PostMapping("/confirmar")
    @ResponseStatus(HttpStatus.OK)
    public ConfirmacaoResponse confirmar(@Valid @RequestBody ConfirmacaoRequest request) {
        return service.confirmar(request);
    }
}