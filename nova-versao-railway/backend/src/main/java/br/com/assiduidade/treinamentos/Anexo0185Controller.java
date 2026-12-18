package br.com.assiduidade.treinamentos;

import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/treinamentos")
public class Anexo0185Controller {
    private static final MediaType DOCX = MediaType.parseMediaType(
        "application/vnd.openxmlformats-officedocument.wordprocessingml.document"
    );
    private final Anexo0185Service service;

    public Anexo0185Controller(Anexo0185Service service) {
        this.service = service;
    }

    @GetMapping("/{id}/anexo-0185")
    public ResponseEntity<byte[]> gerar(@PathVariable Long id) {
        byte[] arquivo = service.gerar(id);
        return ResponseEntity.ok()
            .contentType(DOCX)
            .header(HttpHeaders.CONTENT_DISPOSITION,
                ContentDisposition.attachment().filename("anexo-0185-treinamento-" + id + ".docx").build().toString())
            .body(arquivo);
    }
}
