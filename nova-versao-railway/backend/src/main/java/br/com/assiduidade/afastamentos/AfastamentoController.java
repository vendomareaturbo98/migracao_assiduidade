package br.com.assiduidade.afastamentos;

import static br.com.assiduidade.afastamentos.AfastamentoDtos.*;

import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/afastamentos")
public class AfastamentoController {
    private final AfastamentoService service;
    public AfastamentoController(AfastamentoService service) { this.service = service; }

    @GetMapping("/colaboradores")
    public List<ColaboradorOpcao> colaboradores() { return service.listarColaboradores(); }

    @GetMapping("/motivos")
    public List<Motivo> motivos(@RequestParam Long colaboradorId) {
        return service.listarMotivos(colaboradorId);
    }

    @GetMapping
    public List<AfastamentoResponse> listar(@RequestParam(defaultValue="false") boolean historico) {
        return service.listar(historico);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public AfastamentoResponse criar(@RequestBody AfastamentoRequest request) {
        return service.criar(request);
    }

    @PatchMapping("/{id}/encerrar")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void encerrar(@PathVariable Long id) { service.encerrar(id); }
}
