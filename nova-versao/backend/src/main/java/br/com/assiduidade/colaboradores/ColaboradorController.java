package br.com.assiduidade.colaboradores;

import static br.com.assiduidade.colaboradores.ColaboradorDtos.*;

import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/colaboradores")
public class ColaboradorController {
    private final ColaboradorService service;
    public ColaboradorController(ColaboradorService service) { this.service = service; }

    @GetMapping
    public List<ColaboradorResponse> listar(@RequestParam(defaultValue="true") boolean ativos) {
        return service.listar(ativos);
    }
    @GetMapping("/{id}")
    public ColaboradorResponse buscar(@PathVariable Long id) { return service.buscar(id); }
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ColaboradorResponse criar(@Valid @RequestBody ColaboradorRequest request) { return service.criar(request); }
    @PutMapping("/{id}")
    public ColaboradorResponse atualizar(@PathVariable Long id, @Valid @RequestBody ColaboradorRequest request) {
        return service.atualizar(id, request);
    }
    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void excluir(@PathVariable Long id) { service.excluir(id); }

    @PatchMapping("/{id}/status")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void alterarStatus(@PathVariable Long id, @RequestParam boolean ativo) { service.alterarStatus(id, ativo); }
    @PostMapping(value="/importacao/abas", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public List<String> listarAbas(@RequestPart("arquivo") MultipartFile arquivo) {
        return service.listarAbas(arquivo);
    }

    @PostMapping(value="/importacao/analisar", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResultadoImportacao analisar(@RequestPart("arquivo") MultipartFile arquivo,
                                         @RequestParam(defaultValue="0") int aba) {
        return service.analisar(arquivo, aba);
    }
    @PostMapping("/importacao/confirmar")
    public ResumoImportacao confirmar(@Valid @RequestBody ConfirmacaoImportacao request) {
        if (request == null) throw new IllegalArgumentException("Informe os registros aprovados para importação.");
        return service.importar(request.registros());
    }
}
