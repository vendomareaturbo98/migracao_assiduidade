package br.com.assiduidade.relatorios;

import static br.com.assiduidade.relatorios.RelatorioDtos.*;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.usermodel.Workbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class RelatorioService {
    private final JdbcTemplate jdbc;

    public RelatorioService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private record Participacao(
        Long colaboradorId, String nome, String matricula, String cargo,
        Long treinamentoId, String treinamento, LocalDate data, LocalDate dataFim,
        boolean presente
    ) {}

    private static final String SQL_PARTICIPACOES = """
        WITH participacoes AS (
            SELECT c.id AS colaborador_id, c.nome, c.matricula, c.cargo,
                   t.id AS treinamento_id, t.titulo AS treinamento,
                   CAST(t.data AS DATE) AS data,
                   CAST(COALESCE(NULLIF(t.data_dia2, ''), t.data) AS DATE) AS data_fim,
                   COALESCE(p.presente, 0) = 1 AS presente
            FROM treinamentos t
            INNER JOIN elegibilidade e ON e.treinamento_id = t.id
            INNER JOIN colaboradores c ON c.id = e.colaborador_id
            LEFT JOIN presencas p
                ON p.treinamento_id = t.id AND p.colaborador_id = c.id
            WHERE t.situacao = 'Realizado'
              AND CAST(COALESCE(NULLIF(t.data_dia2, ''), t.data) AS DATE) <= CURRENT_DATE
              AND (CAST(? AS DATE) IS NULL OR CAST(t.data AS DATE) >= CAST(? AS DATE))
              AND (CAST(? AS DATE) IS NULL OR CAST(t.data AS DATE) <= CAST(? AS DATE))
              AND NOT (
                  EXISTS (
                      SELECT 1 FROM afastamentos a
                      WHERE a.colaborador_id = c.id
                        AND a.data_inicio <= CAST(t.data AS DATE)
                        AND a.data_fim >= CAST(t.data AS DATE)
                  )
                  AND (
                      NULLIF(t.data_dia2, '') IS NULL
                      OR EXISTS (
                          SELECT 1 FROM afastamentos a
                          WHERE a.colaborador_id = c.id
                            AND a.data_inicio <= CAST(t.data_dia2 AS DATE)
                            AND a.data_fim >= CAST(t.data_dia2 AS DATE)
                      )
                  )
              )
            UNION ALL
            SELECT c.id AS colaborador_id, c.nome, c.matricula, c.cargo,
                   t.id AS treinamento_id, t.titulo AS treinamento,
                   CAST(t.data AS DATE) AS data,
                   CAST(COALESCE(NULLIF(t.data_dia2, ''), t.data) AS DATE) AS data_fim,
                   TRUE AS presente
            FROM presencas p
            INNER JOIN treinamentos t ON t.id = p.treinamento_id
            INNER JOIN colaboradores c ON c.id = p.colaborador_id
            WHERE p.presente = 1
              AND t.situacao = 'Realizado'
              AND CAST(COALESCE(NULLIF(t.data_dia2, ''), t.data) AS DATE) <= CURRENT_DATE
              AND (CAST(? AS DATE) IS NULL OR CAST(t.data AS DATE) >= CAST(? AS DATE))
              AND (CAST(? AS DATE) IS NULL OR CAST(t.data AS DATE) <= CAST(? AS DATE))
              AND NOT EXISTS (
                  SELECT 1 FROM elegibilidade e
                  WHERE e.treinamento_id = t.id AND e.colaborador_id = c.id
              )
              AND NOT (
                  EXISTS (
                      SELECT 1 FROM afastamentos a
                      WHERE a.colaborador_id = c.id
                        AND a.data_inicio <= CAST(t.data AS DATE)
                        AND a.data_fim >= CAST(t.data AS DATE)
                  )
                  AND (
                      NULLIF(t.data_dia2, '') IS NULL
                      OR EXISTS (
                          SELECT 1 FROM afastamentos a
                          WHERE a.colaborador_id = c.id
                            AND a.data_inicio <= CAST(t.data_dia2 AS DATE)
                            AND a.data_fim >= CAST(t.data_dia2 AS DATE)
                      )
                  )
              )
        )
        SELECT * FROM participacoes
        ORDER BY nome, data DESC, treinamento
        """;

    private List<Participacao> consultarParticipacoes(LocalDate inicio, LocalDate fim) {
        return consultarParticipacoes(inicio, fim, false);
    }

    private List<Participacao> consultarParticipacoes(LocalDate inicio, LocalDate fim, boolean apenasAtivos) {
        validarPeriodo(inicio, fim);
        String sql = apenasAtivos
            ? SQL_PARTICIPACOES
                .replace("WHERE t.situacao = 'Realizado'", "WHERE c.ativo = 1 AND t.situacao = 'Realizado'")
                .replace("WHERE p.presente = 1", "WHERE p.presente = 1 AND c.ativo = 1")
            : SQL_PARTICIPACOES;
        return jdbc.query(sql, (rs, row) -> new Participacao(
            rs.getLong("colaborador_id"),
            rs.getString("nome"),
            rs.getString("matricula"),
            rs.getString("cargo"),
            rs.getLong("treinamento_id"),
            rs.getString("treinamento"),
            rs.getDate("data").toLocalDate(),
            rs.getDate("data_fim").toLocalDate(),
            rs.getBoolean("presente")
        ), inicio, inicio, fim, fim, inicio, inicio, fim, fim);
    }

    public ResumoResponse resumo(LocalDate inicio, LocalDate fim) {
        return resumo(inicio, fim, false);
    }

    public ResumoResponse resumo(LocalDate inicio, LocalDate fim, boolean apenasAtivos) {
        List<Participacao> participacoes = consultarParticipacoes(inicio, fim, apenasAtivos);
        long presencas = participacoes.stream().filter(Participacao::presente).count();
        long faltas = participacoes.size() - presencas;
        double taxa = calcularTaxa(presencas, participacoes.size());

        Map<Long, List<Participacao>> porColaborador = new LinkedHashMap<>();
        participacoes.stream()
            .sorted(Comparator.comparing(Participacao::nome, String.CASE_INSENSITIVE_ORDER))
            .forEach(p -> porColaborador.computeIfAbsent(p.colaboradorId(), k -> new ArrayList<>()).add(p));

        List<ColaboradorResumo> colaboradores = new ArrayList<>();
        long abaixo30 = 0;
        for (List<Participacao> itens : porColaborador.values()) {
            Participacao primeiro = itens.get(0);
            long presentes = itens.stream().filter(Participacao::presente).count();
            long ausencias = itens.size() - presentes;
            double percentual = calcularTaxa(presentes, itens.size());
            if (percentual <= 30.0) abaixo30++;
            colaboradores.add(new ColaboradorResumo(
                primeiro.colaboradorId(), primeiro.nome(), primeiro.matricula(), primeiro.cargo(),
                presentes, ausencias, itens.size(), percentual
            ));
        }

        Map<YearMonth, long[]> mensal = new LinkedHashMap<>();
        participacoes.stream().sorted(Comparator.comparing(Participacao::data)).forEach(p -> {
            long[] valores = mensal.computeIfAbsent(YearMonth.from(p.data()), k -> new long[2]);
            valores[p.presente() ? 0 : 1]++;
        });
        List<EvolucaoMensal> evolucao = mensal.entrySet().stream().map(e ->
            new EvolucaoMensal(
                e.getKey().format(DateTimeFormatter.ofPattern("MM/yyyy")),
                e.getValue()[0], e.getValue()[1],
                calcularTaxa(e.getValue()[0], e.getValue()[0] + e.getValue()[1])
            )
        ).toList();

        long totalTreinamentos = participacoes.stream()
            .map(Participacao::treinamentoId).distinct().count();

        return new ResumoResponse(
            totalTreinamentos, participacoes.size(), presencas, faltas, taxa,
            abaixo30, colaboradores, evolucao
        );
    }

    public DetalheResponse detalhe(Long colaboradorId, LocalDate inicio, LocalDate fim) {
        List<Participacao> todas = consultarParticipacoes(inicio, fim);
        List<Participacao> itens = todas.stream()
            .filter(p -> p.colaboradorId().equals(colaboradorId))
            .sorted(Comparator.comparing(Participacao::data).reversed())
            .toList();
        if (itens.isEmpty()) {
            Integer existe = jdbc.queryForObject(
                "SELECT COUNT(*) FROM colaboradores WHERE id = ?", Integer.class, colaboradorId
            );
            if (existe == null || existe == 0) {
                throw new NoSuchElementException("Colaborador não encontrado.");
            }
            return new DetalheResponse(colaboradorId, buscarNome(colaboradorId),
                buscarMatricula(colaboradorId), buscarCargo(colaboradorId),
                0, 0, 0, 0.0, List.of());
        }
        Participacao primeiro = itens.get(0);
        long presencas = itens.stream().filter(Participacao::presente).count();
        long faltas = itens.size() - presencas;
        List<ParticipacaoResponse> historico = itens.stream().map(p ->
            new ParticipacaoResponse(p.treinamentoId(), p.treinamento(), p.data(), p.dataFim(),
                p.presente(), p.presente() ? "Presente" : "Falta")
        ).toList();
        return new DetalheResponse(
            colaboradorId, primeiro.nome(), primeiro.matricula(), primeiro.cargo(),
            itens.size(), presencas, faltas, calcularTaxa(presencas, itens.size()), historico
        );
    }

    private String buscarNome(Long id) {
        return jdbc.queryForObject("SELECT nome FROM colaboradores WHERE id=?", String.class, id);
    }
    private String buscarMatricula(Long id) {
        return jdbc.queryForObject("SELECT matricula FROM colaboradores WHERE id=?", String.class, id);
    }
    private String buscarCargo(Long id) {
        return jdbc.queryForObject("SELECT cargo FROM colaboradores WHERE id=?", String.class, id);
    }

    public byte[] exportarCsv(LocalDate inicio, LocalDate fim) {
        List<Participacao> itens = consultarParticipacoes(inicio, fim);
        try (ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            out.write(new byte[] {(byte) 0xEF, (byte) 0xBB, (byte) 0xBF});
            try (CSVPrinter csv = new CSVPrinter(
                new java.io.OutputStreamWriter(out, StandardCharsets.UTF_8),
                CSVFormat.DEFAULT.builder().setHeader(
                    "Matrícula", "Colaborador", "Cargo", "Treinamento",
                    "Data inicial", "Data final", "Resultado"
                ).get()
            )) {
                for (Participacao p : itens) {
                    csv.printRecord(p.matricula(), p.nome(), p.cargo(), p.treinamento(),
                        p.data(), p.dataFim(), p.presente() ? "Presente" : "Falta");
                }
            }
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível gerar o CSV.", e);
        }
    }

    public byte[] exportarExcel(LocalDate inicio, LocalDate fim) {
        List<Participacao> itens = consultarParticipacoes(inicio, fim);
        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            Sheet sheet = workbook.createSheet("Assiduidade");
            Row header = sheet.createRow(0);
            String[] titulos = {"Matrícula", "Colaborador", "Cargo", "Treinamento",
                "Data inicial", "Data final", "Resultado"};
            for (int i = 0; i < titulos.length; i++) header.createCell(i).setCellValue(titulos[i]);
            int linha = 1;
            for (Participacao p : itens) {
                Row row = sheet.createRow(linha++);
                row.createCell(0).setCellValue(p.matricula() == null ? "" : p.matricula());
                row.createCell(1).setCellValue(p.nome());
                row.createCell(2).setCellValue(p.cargo() == null ? "" : p.cargo());
                row.createCell(3).setCellValue(p.treinamento());
                row.createCell(4).setCellValue(p.data().toString());
                row.createCell(5).setCellValue(p.dataFim().toString());
                row.createCell(6).setCellValue(p.presente() ? "Presente" : "Falta");
            }
            for (int i = 0; i < titulos.length; i++) sheet.autoSizeColumn(i);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível gerar o Excel.", e);
        }
    }

    private static double calcularTaxa(long presencas, long total) {
        if (total == 0) return 0.0;
        return Math.round((presencas * 1000.0) / total) / 10.0;
    }

    private static void validarPeriodo(LocalDate inicio, LocalDate fim) {
        if (inicio != null && fim != null && fim.isBefore(inicio)) {
            throw new IllegalArgumentException("A data final não pode ser anterior à data inicial.");
        }
    }
}
