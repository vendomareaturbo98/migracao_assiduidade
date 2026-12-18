package br.com.assiduidade.treinamentos;

import static br.com.assiduidade.treinamentos.TreinamentoDtos.*;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/treinamentos")
public class TreinamentoController {
    private final TreinamentoService service;

    public TreinamentoController(TreinamentoService service) {
        this.service = service;
    }

    @GetMapping
    public List<TreinamentoResponse> listar() {
        return service.listar();
    }

    @GetMapping("/{id}")
    public TreinamentoResponse buscar(@PathVariable Long id) {
        return service.buscar(id);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TreinamentoResponse criar(@Valid @RequestBody TreinamentoRequest request) {
        return service.criar(request);
    }

    @PutMapping("/{id}")
    public TreinamentoResponse atualizar(@PathVariable Long id,
                                         @Valid @RequestBody TreinamentoRequest request) {
        return service.atualizar(id, request);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) { service.excluir(id); }

    @PatchMapping("/{id}/situacao")
    public TreinamentoResponse alterarSituacao(@PathVariable Long id,
                                                @Valid @RequestBody SituacaoRequest request) {
        return service.alterarSituacao(id, request);
    }
}
