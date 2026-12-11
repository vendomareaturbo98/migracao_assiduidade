package br.com.assiduidade.treinamentos;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

import org.apache.poi.xwpf.usermodel.XWPFDocument;
import org.apache.poi.xwpf.usermodel.XWPFParagraph;
import org.apache.poi.xwpf.usermodel.XWPFRun;
import org.apache.poi.xwpf.usermodel.XWPFTable;
import org.apache.poi.xwpf.usermodel.XWPFTableCell;
import org.apache.poi.xwpf.usermodel.XWPFTableRow;
import org.openxmlformats.schemas.wordprocessingml.x2006.main.CTRow;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class Anexo0185Service {
    private final JdbcTemplate jdbc;

    private record Participante(String nome, String cargo, String instituicao, String vinculo) {}

    public Anexo0185Service(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public byte[] gerar(Long treinamentoId) {
        List<String> titulos = jdbc.query(
            "SELECT titulo FROM treinamentos WHERE id = ?",
            (rs, row) -> rs.getString("titulo"),
            treinamentoId
        );
        if (titulos.isEmpty()) {
            throw new java.util.NoSuchElementException("Treinamento não encontrado.");
        }

        List<Participante> participantes = new ArrayList<>();
        participantes.addAll(jdbc.query(
            """
            SELECT c.nome, COALESCE(c.cargo, '') AS cargo, 'UCM/MI' AS instituicao,
                   CASE
                     WHEN RIGHT(UPPER(TRIM(COALESCE(c.cargo, ''))), 3) = 'RJU'
                       THEN 'UFU' ELSE 'EBSERH'
                   END AS vinculo
            FROM presencas p
            JOIN colaboradores c ON c.id = p.colaborador_id
            WHERE p.treinamento_id = ? AND p.presente = 1 AND c.ativo = 1
            ORDER BY c.nome
            """,
            (rs, row) -> new Participante(
                rs.getString("nome"), rs.getString("cargo"),
                rs.getString("instituicao"), rs.getString("vinculo")
            ),
            treinamentoId
        ));
        participantes.addAll(jdbc.query(
            """
            SELECT m.nome, COALESCE(m.cargo, '') AS cargo,
                   COALESCE(m.vinculo, '') AS instituicao,
                   COALESCE(m.vinculo, '') AS vinculo
            FROM public.presencas_externos px
            INNER JOIN public.membros_externos m
                ON m.id = px.membro_externo_id
            WHERE px.treinamento_id = ? AND px.presente = 1
            ORDER BY m.nome
            """,
            (rs, row) -> new Participante(
                rs.getString("nome"), rs.getString("cargo"),
                rs.getString("instituicao"), rs.getString("vinculo")
            ),
            treinamentoId
        ));

        if (participantes.isEmpty()) {
            throw new IllegalArgumentException("Não há presenças confirmadas para este treinamento.");
        }

        try (InputStream modelo = new ClassPathResource("modelo_anexo_0185.docx").getInputStream();
             XWPFDocument documento = new XWPFDocument(modelo);
             ByteArrayOutputStream saida = new ByteArrayOutputStream()) {
            for (XWPFTable tabela : documento.getTables()) {
                for (XWPFTableRow linha : tabela.getRows()) {
                    for (XWPFTableCell celula : linha.getTableCells()) {
                        String original = celula.getText().trim();
                        if (original.contains("Atividade:")) {
                            substituirTexto(celula, "Atividade: " + titulos.get(0));
                        } else if (List.of(
                            "Entidade Executora:", "Local de Realização:", "Horário de Início:",
                            "Horário de Término:", "Carga horária:", "Data:",
                            "Nome completo do(s)", "Instrutor(es):", "Conteúdo abordado:"
                        ).stream().anyMatch(original::contains)) {
                            String rotulo = List.of(
                                "Entidade Executora:", "Local de Realização:", "Horário de Início:",
                                "Horário de Término:", "Carga horária:", "Data:",
                                "Nome completo do(s)", "Instrutor(es):", "Conteúdo abordado:"
                            ).stream().filter(original::contains).findFirst().orElse("");
                            substituirTexto(celula, rotulo);
                        }
                    }
                }
            }

            XWPFTable tabelaParticipantes = null;
            int indiceCabecalho = -1;
            for (XWPFTable tabela : documento.getTables()) {
                for (int i = 0; i < tabela.getRows().size(); i++) {
                    String texto = tabela.getRow(i).getTableCells().stream()
                        .map(XWPFTableCell::getText).reduce("", (a, b) -> a + " " + b)
                        .toLowerCase(java.util.Locale.ROOT);
                    if (texto.contains("participante") && texto.contains("assinatura")) {
                        tabelaParticipantes = tabela;
                        indiceCabecalho = i;
                        break;
                    }
                }
                if (tabelaParticipantes != null) break;
            }
            if (tabelaParticipantes == null) {
                throw new IllegalStateException("Não foi possível localizar a tabela de participantes no modelo ANEXO 0185.");
            }

            // O Word armazena as colunas mescladas como células físicas.
            // No modelo 0185, cada linha de participantes tem 6 células físicas
            // que ocupam 10 colunas lógicas (gridSpan): 1, 3, 2, 1, 2 e 1.
            List<XWPFTableRow> linhas = new ArrayList<>();
            for (int i = indiceCabecalho + 1; i < tabelaParticipantes.getRows().size(); i++) {
                XWPFTableRow linha = tabelaParticipantes.getRow(i);
                if (linha.getTableCells().size() == 6 && contarColunasLogicas(linha) == 10) {
                    linhas.add(linha);
                }
            }
            if (linhas.isEmpty()) {
                throw new IllegalStateException(
                    "O modelo ANEXO 0185 não possui linhas de participantes com a estrutura esperada (6 células físicas e 10 colunas lógicas)."
                );
            }

            // Clona uma linha de participante, não o cabeçalho, preservando
            // mesclagens, larguras, bordas e demais propriedades do modelo.
            XWPFTableRow base = linhas.get(linhas.size() - 1);
            while (linhas.size() < participantes.size()) {
                CTRow copia = (CTRow) base.getCtRow().copy();
                tabelaParticipantes.addRow(new XWPFTableRow(copia, tabelaParticipantes));
                linhas.add(tabelaParticipantes.getRow(tabelaParticipantes.getRows().size() - 1));
            }

            for (int i = 0; i < linhas.size(); i++) {
                XWPFTableRow linha = linhas.get(i);
                List<XWPFTableCell> celulas = linha.getTableCells();
                for (XWPFTableCell celula : celulas) substituirTexto(celula, "");
                if (i >= participantes.size()) continue;

                Participante p = participantes.get(i);
                // Índices físicos: número, participante, cargo, setor,
                // vínculo e assinatura. A assinatura permanece em branco.
                substituirTexto(celulas.get(0), String.valueOf(i + 1));
                substituirTexto(celulas.get(1), p.nome());
                substituirTexto(celulas.get(2), p.cargo());
                substituirTexto(celulas.get(3), p.instituicao());
                substituirTexto(celulas.get(4), p.vinculo());
            }

            documento.write(saida);
            return saida.toByteArray();
        } catch (java.io.IOException e) {
            throw new IllegalStateException("Não foi possível gerar o documento ANEXO 0185.", e);
        }
    }


    private static int contarColunasLogicas(XWPFTableRow linha) {
        int total = 0;
        for (XWPFTableCell celula : linha.getTableCells()) {
            var propriedades = celula.getCTTc().getTcPr();
            var mesclagem = propriedades == null ? null : propriedades.getGridSpan();
            total += mesclagem == null ? 1 : mesclagem.getVal().intValue();
        }
        return total;
    }

    private static void substituirTexto(XWPFTableCell celula, String texto) {
        XWPFParagraph paragrafo;
        if (celula.getParagraphs().isEmpty()) paragrafo = celula.addParagraph();
        else paragrafo = celula.getParagraphs().get(0);
        for (int i = paragrafo.getRuns().size() - 1; i >= 0; i--) {
            paragrafo.removeRun(i);
        }
        XWPFRun run = paragrafo.createRun();
        run.setText(texto == null ? "" : texto);
    }
}
