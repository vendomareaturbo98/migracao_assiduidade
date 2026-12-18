package br.com.assiduidade.relatorios;

import static br.com.assiduidade.relatorios.RelatorioDtos.*;

import java.time.LocalDate;

import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/relatorios")
public class RelatorioController {
    private final RelatorioService service;

    public RelatorioController(RelatorioService service) {
        this.service = service;
    }

    @GetMapping("/resumo")
    public ResumoResponse resumo(
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim,
        @RequestParam(defaultValue = "false") boolean apenasAtivos
    ) {
        return service.resumo(dataInicio, dataFim, apenasAtivos);
    }

    @GetMapping("/colaboradores/{id}")
    public DetalheResponse detalhe(
        @PathVariable Long id,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim
    ) {
        return service.detalhe(id, dataInicio, dataFim);
    }

    @GetMapping("/exportar")
    public ResponseEntity<byte[]> exportar(
        @RequestParam(defaultValue = "xlsx") String formato,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataInicio,
        @RequestParam(required = false)
        @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dataFim
    ) {
        String nome;
        byte[] arquivo;
        MediaType tipo;
        if ("csv".equalsIgnoreCase(formato)) {
            nome = "relatorio-assiduidade.csv";
            arquivo = service.exportarCsv(dataInicio, dataFim);
            tipo = new MediaType("text", "csv", java.nio.charset.StandardCharsets.UTF_8);
        } else if ("xlsx".equalsIgnoreCase(formato)) {
            nome = "relatorio-assiduidade.xlsx";
            arquivo = service.exportarExcel(dataInicio, dataFim);
            tipo = MediaType.parseMediaType(
                "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"
            );
        } else {
            throw new IllegalArgumentException("Formato inválido. Utilize csv ou xlsx.");
        }
        return ResponseEntity.ok()
            .contentType(tipo)
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename(nome).build().toString())
            .body(arquivo);
    }
}
