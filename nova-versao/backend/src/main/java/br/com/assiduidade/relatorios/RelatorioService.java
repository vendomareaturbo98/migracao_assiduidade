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
import java.util.Objects;
import java.util.Locale;
import java.util.NoSuchElementException;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.*;
import org.apache.poi.ss.util.CellRangeAddress;
import org.apache.poi.xssf.usermodel.XSSFDrawing;
import org.apache.poi.xssf.usermodel.XSSFClientAnchor;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFChart;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xddf.usermodel.*;
import org.apache.poi.xddf.usermodel.chart.*;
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
              AND (CAST(? AS BIGINT) IS NULL OR t.id = CAST(? AS BIGINT))
              AND NOT (
                  EXISTS (
                      SELECT 1 FROM afastamentos a
                      WHERE a.colaborador_id = c.id
                        AND a.ativo = 1
                        AND a.data_inicio <= CAST(t.data AS DATE)
                        AND (a.data_fim IS NULL OR a.data_fim >= CAST(t.data AS DATE))
                        AND (a.data_encerramento IS NULL
                             OR a.data_encerramento >= CAST(t.data AS DATE))
                  )
                  AND (
                      NULLIF(t.data_dia2, '') IS NULL
                      OR EXISTS (
                          SELECT 1 FROM afastamentos a
                          WHERE a.colaborador_id = c.id
                            AND a.ativo = 1
                            AND a.data_inicio <= CAST(t.data_dia2 AS DATE)
                            AND (a.data_fim IS NULL OR a.data_fim >= CAST(t.data_dia2 AS DATE))
                            AND (a.data_encerramento IS NULL
                                 OR a.data_encerramento >= CAST(t.data_dia2 AS DATE))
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
              AND (CAST(? AS BIGINT) IS NULL OR t.id = CAST(? AS BIGINT))
              AND NOT EXISTS (
                  SELECT 1 FROM elegibilidade e
                  WHERE e.treinamento_id = t.id AND e.colaborador_id = c.id
              )
              AND NOT (
                  EXISTS (
                      SELECT 1 FROM afastamentos a
                      WHERE a.colaborador_id = c.id
                        AND a.ativo = 1
                        AND a.data_inicio <= CAST(t.data AS DATE)
                        AND (a.data_fim IS NULL OR a.data_fim >= CAST(t.data AS DATE))
                        AND (a.data_encerramento IS NULL
                             OR a.data_encerramento >= CAST(t.data AS DATE))
                  )
                  AND (
                      NULLIF(t.data_dia2, '') IS NULL
                      OR EXISTS (
                          SELECT 1 FROM afastamentos a
                          WHERE a.colaborador_id = c.id
                            AND a.ativo = 1
                            AND a.data_inicio <= CAST(t.data_dia2 AS DATE)
                            AND (a.data_fim IS NULL OR a.data_fim >= CAST(t.data_dia2 AS DATE))
                            AND (a.data_encerramento IS NULL
                                 OR a.data_encerramento >= CAST(t.data_dia2 AS DATE))
                      )
                  )
              )
        )
        SELECT * FROM participacoes
        ORDER BY nome, data DESC, treinamento
        """;

    public List<TreinamentoOpcao> listarTreinamentos() {
        return jdbc.query("""
            SELECT id, titulo, CAST(data AS DATE) AS data
            FROM treinamentos
            WHERE situacao = 'Realizado'
              AND CAST(COALESCE(NULLIF(data_dia2, ''), data) AS DATE) <= CURRENT_DATE
            ORDER BY CAST(data AS DATE) DESC, titulo
            """, (rs, row) -> new TreinamentoOpcao(
                rs.getLong("id"), rs.getString("titulo"), rs.getDate("data").toLocalDate()
            ));
    }

    private List<Participacao> consultarParticipacoes(LocalDate inicio, LocalDate fim) {
        return consultarParticipacoes(inicio, fim, false, null);
    }

    private List<Participacao> consultarParticipacoes(LocalDate inicio, LocalDate fim, boolean apenasAtivos) {
        return consultarParticipacoes(inicio, fim, apenasAtivos, null);
    }

    private List<Participacao> consultarParticipacoes(
        LocalDate inicio, LocalDate fim, boolean apenasAtivos, Long treinamentoId
    ) {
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
        ), inicio, inicio, fim, fim, treinamentoId, treinamentoId,
           inicio, inicio, fim, fim, treinamentoId, treinamentoId);
    }

    public ResumoResponse resumo(LocalDate inicio, LocalDate fim) {
        return resumo(inicio, fim, false, null);
    }

    public ResumoResponse resumo(LocalDate inicio, LocalDate fim, boolean apenasAtivos) {
        return resumo(inicio, fim, apenasAtivos, null);
    }

    public ResumoResponse resumo(LocalDate inicio, LocalDate fim, boolean apenasAtivos, Long treinamentoId) {
        List<Participacao> participacoes = consultarParticipacoes(inicio, fim, apenasAtivos, treinamentoId);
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
        return detalhe(colaboradorId, inicio, fim, null);
    }

    public DetalheResponse detalhe(Long colaboradorId, LocalDate inicio, LocalDate fim, Long treinamentoId) {
        List<Participacao> todas = consultarParticipacoes(inicio, fim, false, treinamentoId);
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
        return exportarCsv(inicio, fim, null);
    }

    public byte[] exportarCsv(LocalDate inicio, LocalDate fim, Long treinamentoId) {
        List<Participacao> itens = consultarParticipacoes(inicio, fim, false, treinamentoId);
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
        return exportarExcel(inicio, fim, null);
    }

    public byte[] exportarExcel(LocalDate inicio, LocalDate fim, Long treinamentoId) {
        validarPeriodo(inicio, fim);
        LocalDate hoje = LocalDate.now();
        LocalDate inicioVisao = hoje.withDayOfMonth(1).minusMonths(5);
        ResumoResponse relatorio = resumo(inicio, fim, false, treinamentoId);
        ResumoResponse visao = resumo(inicioVisao, hoje, true);
        List<Participacao> participacoes = consultarParticipacoes(inicio, fim, false, treinamentoId);
        List<Map<String, Object>> treinamentosProximos = jdbc.queryForList("""
            SELECT titulo, CAST(data AS DATE) AS data,
                   CAST(COALESCE(NULLIF(data_dia2, ''), data) AS DATE) AS data_fim,
                   hora_inicio, publico
            FROM treinamentos
            WHERE situacao IN ('Agendado', 'Remarcado')
              AND CAST(COALESCE(NULLIF(data_dia2, ''), data) AS DATE) >= CURRENT_DATE
            ORDER BY CAST(data AS DATE), hora_inicio
            LIMIT 3
            """);
        Long totalAtivos = jdbc.queryForObject(
            "SELECT COUNT(*) FROM colaboradores WHERE ativo=1", Long.class);
        Long totalAfastados = jdbc.queryForObject("""
            SELECT COUNT(DISTINCT c.id)
            FROM colaboradores c
            JOIN afastamentos a ON a.colaborador_id=c.id
            WHERE c.ativo=1 AND a.ativo=1
              AND a.data_inicio <= CURRENT_DATE
              AND (a.data_fim IS NULL OR a.data_fim >= CURRENT_DATE)
              AND (a.data_encerramento IS NULL OR a.data_encerramento >= CURRENT_DATE)
            """, Long.class);
        Long realizadosVisao = jdbc.queryForObject("""
            SELECT COUNT(*) FROM treinamentos
            WHERE situacao='Realizado'
              AND CAST(data AS DATE) >= CAST(? AS DATE)
              AND CAST(data AS DATE) <= CAST(? AS DATE)
              AND CAST(COALESCE(NULLIF(data_dia2, ''), data) AS DATE) <= CAST(? AS DATE)
            """, Long.class, inicioVisao, hoje, hoje);

        try (Workbook workbook = new XSSFWorkbook();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            CellStyle titulo = estilo(workbook, IndexedColors.DARK_BLUE, IndexedColors.WHITE,
                true, 18, HorizontalAlignment.LEFT);
            CellStyle subtitulo = estilo(workbook, IndexedColors.GREY_25_PERCENT, IndexedColors.DARK_BLUE,
                false, 10, HorizontalAlignment.LEFT);
            CellStyle secao = estilo(workbook, IndexedColors.DARK_TEAL, IndexedColors.WHITE,
                true, 11, HorizontalAlignment.LEFT);
            CellStyle cabecalho = estilo(workbook, IndexedColors.PALE_BLUE, IndexedColors.DARK_BLUE,
                true, 10, HorizontalAlignment.CENTER);
            CellStyle normal = estilo(workbook, IndexedColors.WHITE, IndexedColors.BLACK,
                false, 10, HorizontalAlignment.LEFT);
            CellStyle numero = estilo(workbook, IndexedColors.WHITE, IndexedColors.BLACK,
                false, 10, HorizontalAlignment.CENTER);
            CellStyle indicador = estilo(workbook, IndexedColors.LIGHT_CORNFLOWER_BLUE,
                IndexedColors.DARK_BLUE, true, 17, HorizontalAlignment.CENTER);
            CellStyle indicadorVerde = estilo(workbook, IndexedColors.LIGHT_GREEN,
                IndexedColors.DARK_GREEN, true, 17, HorizontalAlignment.CENTER);
            CellStyle indicadorLaranja = estilo(workbook, IndexedColors.LIGHT_YELLOW,
                IndexedColors.DARK_BLUE, true, 17, HorizontalAlignment.CENTER);
            CellStyle percentual = workbook.createCellStyle();
            percentual.cloneStyleFrom(numero);
            percentual.setDataFormat(workbook.createDataFormat().getFormat("0.0%"));
            DataFormat formatos = workbook.createDataFormat();
            CellStyle dataStyle = workbook.createCellStyle();
            dataStyle.cloneStyleFrom(numero);
            dataStyle.setDataFormat(formatos.getFormat("dd/mm/yyyy"));

            XSSFSheet dashboard = (XSSFSheet) workbook.createSheet("Dashboard");
            dashboard.setDisplayGridlines(false);
            dashboard.setDefaultColumnWidth(13);
            for (int col = 0; col < 12; col++) dashboard.setColumnWidth(col, 15 * 256);
            dashboard.setColumnWidth(0, 19 * 256);
            dashboard.setColumnWidth(7, 19 * 256);
            dashboard.createRow(0).setHeightInPoints(30);
            dashboard.addMergedRegion(new CellRangeAddress(0, 0, 0, 11));
            set(dashboard, 0, 0, "SISTEMA DE ASSIDUIDADE | PAINEL EXECUTIVO", titulo);
            dashboard.addMergedRegion(new CellRangeAddress(1, 1, 0, 11));
            String periodo = "Relatórios: " + formatarPeriodo(inicio, fim)
                + "  |  Visão geral: últimos 6 meses até " + hoje.format(DateTimeFormatter.ofPattern("dd/MM/yyyy"));
            set(dashboard, 1, 0, periodo, subtitulo);

            dashboard.addMergedRegion(new CellRangeAddress(3, 3, 0, 11));
            set(dashboard, 3, 0, "VISÃO GERAL — INDICADORES ATUAIS", secao);
            long ativos = Math.max(0L, (totalAtivos == null ? 0 : totalAtivos)
                - (totalAfastados == null ? 0 : totalAfastados));
            long afastados = totalAfastados == null ? 0 : totalAfastados;
            criarIndicador(dashboard, 4, 0, 2, "COLABORADORES ATIVOS",
                String.valueOf(ativos), indicador);
            criarIndicador(dashboard, 4, 3, 5, "COLABORADORES AFASTADOS",
                String.valueOf(afastados), indicadorLaranja);
            criarIndicador(dashboard, 4, 6, 8, "TREINAMENTOS REALIZADOS",
                String.valueOf(realizadosVisao == null ? 0 : realizadosVisao), indicador);
            criarIndicador(dashboard, 4, 9, 11, "PRESENÇAS REGISTRADAS",
                String.valueOf(visao.totalPresencas()), indicadorVerde);
            criarIndicador(dashboard, 7, 0, 5, "TAXA DE ASSIDUIDADE — ATIVOS",
                percentualTexto(visao.taxaAssiduidade()), indicadorVerde);
            criarIndicador(dashboard, 7, 6, 11, "PARTICIPAÇÕES CONCLUÍDAS — ATIVOS",
                String.valueOf(visao.totalParticipacoes()), indicador);

            // Dados auxiliares dos gráficos da Visão Geral.
            int linhaAux = 0;
            set(dashboard, linhaAux, 13, "Mês", cabecalho);
            set(dashboard, linhaAux, 14, "Assiduidade", cabecalho);
            Map<String, Double> taxasVisao = new LinkedHashMap<>();
            for (EvolucaoMensal e : visao.evolucao()) taxasVisao.put(e.mes(), e.taxaAssiduidade());
            for (int i = 5; i >= 0; i--) {
                YearMonth mes = YearMonth.from(hoje).minusMonths(i);
                String chave = mes.format(DateTimeFormatter.ofPattern("MM/yyyy"));
                int r = 6 - i;
                set(dashboard, r, 13, mes.format(DateTimeFormatter.ofPattern("MMM/yy")), normal);
                setNumeric(dashboard, r, 14, taxasVisao.getOrDefault(chave, 0.0) / 100.0, percentual);
            }

            dashboard.addMergedRegion(new CellRangeAddress(9, 9, 0, 11));
            set(dashboard, 9, 0, "EVOLUÇÃO DA ASSIDUIDADE — ÚLTIMOS 6 MESES", secao);
            criarGraficoLinha(dashboard, 10, 0, 10, 6, 0, 6, 13, 14,
                "Taxa de assiduidade", "Mês", "Assiduidade");

            dashboard.addMergedRegion(new CellRangeAddress(25, 25, 0, 5));
            set(dashboard, 25, 0, "PRÓXIMOS TREINAMENTOS", secao);
            String[] titulosTreinamento = {"Treinamento", "Data", "Data final", "Horário", "Público", ""};
            for (int i = 0; i < titulosTreinamento.length; i++) set(dashboard, 26, i, titulosTreinamento[i], cabecalho);
            int linhaTreino = 27;
            if (treinamentosProximos.isEmpty()) {
                dashboard.addMergedRegion(new CellRangeAddress(linhaTreino, linhaTreino, 0, 4));
                set(dashboard, linhaTreino, 0, "Não há treinamentos futuros agendados.", normal);
            } else {
                for (Map<String, Object> t : treinamentosProximos) {
                    set(dashboard, linhaTreino, 0, Objects.toString(t.get("titulo"), ""), normal);
                    setDate(dashboard, linhaTreino, 1, (java.sql.Date) t.get("data"), dataStyle);
                    setDate(dashboard, linhaTreino, 2, (java.sql.Date) t.get("data_fim"), dataStyle);
                    set(dashboard, linhaTreino, 3, Objects.toString(t.get("hora_inicio"), ""), normal);
                    set(dashboard, linhaTreino, 4, Objects.toString(t.get("publico"), ""), normal);
                    linhaTreino++;
                }
            }

            dashboard.addMergedRegion(new CellRangeAddress(25, 25, 7, 11));
            set(dashboard, 25, 7, "MONITORAMENTO — ASSIDUIDADE ATÉ 30%", secao);
            String[] titulosMonitor = {"Colaborador", "Cargo", "Presenças", "Faltas", "Taxa"};
            for (int i = 0; i < titulosMonitor.length; i++) set(dashboard, 26, 7 + i, titulosMonitor[i], cabecalho);
            List<ColaboradorResumo> monitoramento = visao.colaboradores().stream()
                .filter(x -> x.participacoes() > 0 && x.taxaAssiduidade() <= 30.0)
                .sorted(Comparator.comparingDouble(ColaboradorResumo::taxaAssiduidade))
                .toList();
            int linhaMonitor = 27;
            if (monitoramento.isEmpty()) {
                dashboard.addMergedRegion(new CellRangeAddress(linhaMonitor, linhaMonitor, 7, 11));
                set(dashboard, linhaMonitor, 7, "Nenhum colaborador ativo nessa faixa.", normal);
            } else {
                for (ColaboradorResumo x : monitoramento) {
                    set(dashboard, linhaMonitor, 7, x.nome(), normal);
                    set(dashboard, linhaMonitor, 8, x.cargo() == null ? "" : x.cargo(), normal);
                    setNumeric(dashboard, linhaMonitor, 9, x.presencas(), numero);
                    setNumeric(dashboard, linhaMonitor, 10, x.faltas(), numero);
                    set(dashboard, linhaMonitor, 11, percentualTexto(x.taxaAssiduidade()), numero);
                    linhaMonitor++;
                }
            }

            // Painel de Relatórios, obedecendo exatamente o período aplicado na tela.
            int secaoRelatorios = Math.max(42, Math.max(linhaTreino, linhaMonitor) + 3);
            dashboard.addMergedRegion(new CellRangeAddress(secaoRelatorios, secaoRelatorios, 0, 11));
            set(dashboard, secaoRelatorios, 0, "RELATÓRIOS — PERÍODO SELECIONADO", secao);
            int kpiLinha = secaoRelatorios + 1;
            criarIndicador(dashboard, kpiLinha, 0, 2, "TREINAMENTOS REALIZADOS",
                String.valueOf(relatorio.totalTreinamentos()), indicador);
            criarIndicador(dashboard, kpiLinha, 3, 5, "PARTICIPAÇÕES",
                String.valueOf(relatorio.totalParticipacoes()), indicador);
            criarIndicador(dashboard, kpiLinha, 6, 8, "PRESENÇAS",
                String.valueOf(relatorio.totalPresencas()), indicadorVerde);
            criarIndicador(dashboard, kpiLinha, 9, 11, "FALTAS",
                String.valueOf(relatorio.totalFaltas()), indicadorLaranja);
            criarIndicador(dashboard, kpiLinha + 3, 0, 5, "TAXA DE ASSIDUIDADE",
                percentualTexto(relatorio.taxaAssiduidade()), indicadorVerde);
            criarIndicador(dashboard, kpiLinha + 3, 6, 11, "COLABORADORES COM ATÉ 30%",
                String.valueOf(relatorio.colaboradoresAbaixo30()), indicadorLaranja);

            int dadosRelatorio = 0;
            set(dashboard, dadosRelatorio, 16, "Mês", cabecalho);
            set(dashboard, dadosRelatorio, 17, "Presenças", cabecalho);
            set(dashboard, dadosRelatorio, 18, "Faltas", cabecalho);
            set(dashboard, dadosRelatorio, 19, "Assiduidade", cabecalho);
            for (int i = 0; i < relatorio.evolucao().size(); i++) {
                EvolucaoMensal e = relatorio.evolucao().get(i);
                int r = i + 1;
                set(dashboard, r, 16, e.mes(), normal);
                setNumeric(dashboard, r, 17, e.presencas(), numero);
                setNumeric(dashboard, r, 18, e.faltas(), numero);
                setNumeric(dashboard, r, 19, e.taxaAssiduidade() / 100.0, percentual);
            }

            int graficoLinhaRel = kpiLinha + 6;
            dashboard.addMergedRegion(new CellRangeAddress(graficoLinhaRel, graficoLinhaRel, 0, 5));
            set(dashboard, graficoLinhaRel, 0, "EVOLUÇÃO MENSAL — PRESENÇAS E FALTAS", secao);
            if (!relatorio.evolucao().isEmpty()) {
                criarGraficoColunas(dashboard, graficoLinhaRel + 1, 0,
                    graficoLinhaRel + 15, 6, 0, relatorio.evolucao().size(),
                    16, 17, 18, "Presenças", "Faltas");
            }
            dashboard.addMergedRegion(new CellRangeAddress(graficoLinhaRel, graficoLinhaRel, 7, 11));
            set(dashboard, graficoLinhaRel, 7, "DISTRIBUIÇÃO DAS PARTICIPAÇÕES", secao);
            set(dashboard, 0, 20, "Resultado", cabecalho);
            set(dashboard, 0, 21, "Quantidade", cabecalho);
            set(dashboard, 1, 20, "Presenças", normal);
            setNumeric(dashboard, 1, 21, relatorio.totalPresencas(), numero);
            set(dashboard, 2, 20, "Faltas", normal);
            setNumeric(dashboard, 2, 21, relatorio.totalFaltas(), numero);
            if (relatorio.totalParticipacoes() > 0) {
                criarGraficoPizza(dashboard, graficoLinhaRel + 1, 7,
                    graficoLinhaRel + 15, 12, 0, 2, 20, 21);
            }

            dashboard.setColumnHidden(13, true);
            dashboard.setColumnHidden(14, true);
            dashboard.setColumnHidden(16, true);
            dashboard.setColumnHidden(17, true);
            dashboard.setColumnHidden(18, true);
            dashboard.setColumnHidden(19, true);
            dashboard.setColumnHidden(20, true);
            dashboard.setColumnHidden(21, true);
            dashboard.createFreezePane(0, 3);
            dashboard.getPrintSetup().setLandscape(true);
            dashboard.getPrintSetup().setFitWidth((short) 1);
            dashboard.setFitToPage(true);
            dashboard.setAutobreaks(true);
            dashboard.setMargin(Sheet.LeftMargin, 0.25);
            dashboard.setMargin(Sheet.RightMargin, 0.25);

            // Aba de evolução: mantém os números que alimentam os gráficos.
            Sheet evolucao = workbook.createSheet("Evolução mensal");
            String[] cabEvolucao = {"Origem", "Mês", "Presenças", "Faltas", "Participações", "Assiduidade"};
            for (int i = 0; i < cabEvolucao.length; i++) set(evolucao, 0, i, cabEvolucao[i], cabecalho);
            int le = 1;
            for (EvolucaoMensal e : visao.evolucao()) {
                set(evolucao, le, 0, "Visão geral — ativos", normal);
                set(evolucao, le, 1, e.mes(), normal);
                setNumeric(evolucao, le, 2, e.presencas(), numero);
                setNumeric(evolucao, le, 3, e.faltas(), numero);
                setNumeric(evolucao, le, 4, e.presencas() + e.faltas(), numero);
                set(evolucao, le, 5, percentualTexto(e.taxaAssiduidade()), numero);
                le++;
            }
            for (EvolucaoMensal e : relatorio.evolucao()) {
                set(evolucao, le, 0, "Relatórios — período", normal);
                set(evolucao, le, 1, e.mes(), normal);
                setNumeric(evolucao, le, 2, e.presencas(), numero);
                setNumeric(evolucao, le, 3, e.faltas(), numero);
                setNumeric(evolucao, le, 4, e.presencas() + e.faltas(), numero);
                set(evolucao, le, 5, percentualTexto(e.taxaAssiduidade()), numero);
                le++;
            }
            ajustarColunas(evolucao, cabEvolucao.length);
            evolucao.createFreezePane(0, 1);
            evolucao.setAutoFilter(new CellRangeAddress(0, Math.max(0, le - 1), 0, cabEvolucao.length - 1));

            // Aba de assiduidade individual, exatamente conforme o período filtrado.
            Sheet porColaborador = workbook.createSheet("Por colaborador");
            String[] cabColab = {"Colaborador", "Matrícula", "Cargo", "Presenças",
                "Faltas", "Participações", "Assiduidade"};
            for (int i = 0; i < cabColab.length; i++) set(porColaborador, 0, i, cabColab[i], cabecalho);
            int lc = 1;
            for (ColaboradorResumo x : relatorio.colaboradores()) {
                set(porColaborador, lc, 0, x.nome(), normal);
                set(porColaborador, lc, 1, x.matricula() == null ? "" : x.matricula(), normal);
                set(porColaborador, lc, 2, x.cargo() == null ? "" : x.cargo(), normal);
                setNumeric(porColaborador, lc, 3, x.presencas(), numero);
                setNumeric(porColaborador, lc, 4, x.faltas(), numero);
                setNumeric(porColaborador, lc, 5, x.participacoes(), numero);
                set(porColaborador, lc, 6, percentualTexto(x.taxaAssiduidade()), numero);
                lc++;
            }
            ajustarColunas(porColaborador, cabColab.length);
            porColaborador.createFreezePane(0, 1);
            porColaborador.setAutoFilter(new CellRangeAddress(0, Math.max(0, lc - 1), 0, cabColab.length - 1));

            // Aba analítica: uma linha por participação interna no período.
            Sheet detalhes = workbook.createSheet("Participações");
            String[] cabDetalhes = {"Matrícula", "Colaborador", "Cargo", "Treinamento",
                "Data inicial", "Data final", "Resultado"};
            for (int i = 0; i < cabDetalhes.length; i++) set(detalhes, 0, i, cabDetalhes[i], cabecalho);
            int ld = 1;
            for (Participacao p : participacoes) {
                set(detalhes, ld, 0, p.matricula() == null ? "" : p.matricula(), normal);
                set(detalhes, ld, 1, p.nome(), normal);
                set(detalhes, ld, 2, p.cargo() == null ? "" : p.cargo(), normal);
                set(detalhes, ld, 3, p.treinamento(), normal);
                set(detalhes, ld, 4, p.data().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), numero);
                set(detalhes, ld, 5, p.dataFim().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")), numero);
                set(detalhes, ld, 6, p.presente() ? "Presente" : "Falta", numero);
                ld++;
            }
            ajustarColunas(detalhes, cabDetalhes.length);
            detalhes.createFreezePane(0, 1);
            detalhes.setAutoFilter(new CellRangeAddress(0, Math.max(0, ld - 1), 0, cabDetalhes.length - 1));

            workbook.setSheetOrder("Dashboard", 0);
            workbook.setActiveSheet(0);
            workbook.write(out);
            return out.toByteArray();
        } catch (IOException e) {
            throw new IllegalStateException("Não foi possível gerar o Excel.", e);
        }
    }

    private static CellStyle estilo(Workbook wb, IndexedColors fundo, IndexedColors fonte,
                                    boolean negrito, int tamanho, HorizontalAlignment alinhamento) {
        CellStyle s = wb.createCellStyle();
        s.setFillForegroundColor(fundo.getIndex());
        s.setFillPattern(FillPatternType.SOLID_FOREGROUND);
        s.setAlignment(alinhamento);
        s.setVerticalAlignment(VerticalAlignment.CENTER);
        s.setWrapText(true);
        s.setBorderBottom(BorderStyle.THIN);
        s.setBorderTop(BorderStyle.THIN);
        s.setBorderLeft(BorderStyle.THIN);
        s.setBorderRight(BorderStyle.THIN);
        Font f = wb.createFont();
        f.setBold(negrito);
        f.setFontHeightInPoints((short) tamanho);
        f.setColor(fonte.getIndex());
        s.setFont(f);
        return s;
    }

    private static void set(Sheet sheet, int row, int col, String value, CellStyle style) {
        Row r = sheet.getRow(row);
        if (r == null) r = sheet.createRow(row);
        Cell c = r.getCell(col);
        if (c == null) c = r.createCell(col);
        c.setCellValue(value == null ? "" : value);
        c.setCellStyle(style);
    }

    private static void setNumeric(Sheet sheet, int row, int col, Number value, CellStyle style) {
        Row r = sheet.getRow(row);
        if (r == null) r = sheet.createRow(row);
        Cell c = r.getCell(col);
        if (c == null) c = r.createCell(col);
        c.setCellValue(value == null ? 0.0 : value.doubleValue());
        c.setCellStyle(style);
    }

    private static void setDate(Sheet sheet, int row, int col, java.sql.Date value, CellStyle style) {
        Row r = sheet.getRow(row);
        if (r == null) r = sheet.createRow(row);
        Cell c = r.getCell(col);
        if (c == null) c = r.createCell(col);
        if (value != null) c.setCellValue(value);
        c.setCellStyle(style);
    }

    private static void criarIndicador(Sheet sheet, int row, int firstCol, int lastCol,
                                       String label, String value, CellStyle style) {
        sheet.addMergedRegion(new CellRangeAddress(row, row, firstCol, lastCol));
        sheet.addMergedRegion(new CellRangeAddress(row + 1, row + 1, firstCol, lastCol));
        set(sheet, row, firstCol, label, style);
        set(sheet, row + 1, firstCol, value, style);
        sheet.getRow(row).setHeightInPoints(22);
        sheet.getRow(row + 1).setHeightInPoints(30);
    }

    private static void ajustarColunas(Sheet sheet, int quantidade) {
        for (int i = 0; i < quantidade; i++) {
            sheet.autoSizeColumn(i);
            sheet.setColumnWidth(i, Math.min(sheet.getColumnWidth(i), 45 * 256));
        }
    }

    private static String formatarPeriodo(LocalDate inicio, LocalDate fim) {
        DateTimeFormatter f = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        return (inicio == null ? "Início não definido" : inicio.format(f))
            + " a " + (fim == null ? "data atual" : fim.format(f));
    }

    private static String percentualTexto(double valor) {
        return String.format(Locale.forLanguageTag("pt-BR"), "%.1f%%", valor);
    }

    private static void criarGraficoLinha(XSSFSheet sheet, int firstRow, int firstCol,
                                          int lastRow, int lastCol, int ignored,
                                          int quantidade, int dataCol, int valueCol,
                                          String titulo, String eixoX, String eixoY) {
        if (quantidade <= 0) return;
        XSSFDrawing drawing = (XSSFDrawing) sheet.createDrawingPatriarch();
        XSSFClientAnchor anchor = drawing.createAnchor(0, 0, 0, 0,
            firstCol, firstRow, lastCol, lastRow);
        XSSFChart chart = drawing.createChart(anchor);
        chart.setTitleText(titulo);
        chart.setTitleOverlay(false);
        chart.getOrAddLegend().setPosition(LegendPosition.BOTTOM);
        XDDFCategoryAxis x = chart.createCategoryAxis(AxisPosition.BOTTOM);
        x.setTitle(eixoX);
        XDDFValueAxis y = chart.createValueAxis(AxisPosition.LEFT);
        y.setTitle(eixoY);
        y.setMinimum(0);
        y.setMaximum(1);
        y.setNumberFormat("0%");
        XDDFLineChartData data = (XDDFLineChartData) chart.createData(ChartTypes.LINE, x, y);
        XDDFCategoryDataSource categories = XDDFDataSourcesFactory.fromStringCellRange(
            sheet, new CellRangeAddress(1, quantidade, dataCol, dataCol));
        XDDFNumericalDataSource<Double> values = XDDFDataSourcesFactory.fromNumericCellRange(
            sheet, new CellRangeAddress(1, quantidade, valueCol, valueCol));
        XDDFLineChartData.Series series = (XDDFLineChartData.Series) data.addSeries(categories, values);
        series.setTitle(titulo, null);
        series.setSmooth(false);
        chart.plot(data);
    }

    private static void criarGraficoColunas(XSSFSheet sheet, int firstRow, int firstCol,
                                            int lastRow, int lastCol, int ignored,
                                            int quantidade, int categoryCol,
                                            int firstValueCol, int secondValueCol,
                                            String firstTitle, String secondTitle) {
        if (quantidade <= 0) return;
        XSSFDrawing drawing = (XSSFDrawing) sheet.createDrawingPatriarch();
        XSSFClientAnchor anchor = drawing.createAnchor(0, 0, 0, 0,
            firstCol, firstRow, lastCol, lastRow);
        XSSFChart chart = drawing.createChart(anchor);
        chart.setTitleText("Participações por mês");
        chart.setTitleOverlay(false);
        chart.getOrAddLegend().setPosition(LegendPosition.BOTTOM);
        XDDFCategoryAxis x = chart.createCategoryAxis(AxisPosition.BOTTOM);
        XDDFValueAxis y = chart.createValueAxis(AxisPosition.LEFT);
        y.setMinimum(0);
        XDDFBarChartData data = (XDDFBarChartData) chart.createData(ChartTypes.BAR, x, y);
        data.setBarDirection(BarDirection.COL);
        data.setBarGrouping(BarGrouping.STACKED);
        data.setVaryColors(false);
        XDDFCategoryDataSource categories = XDDFDataSourcesFactory.fromStringCellRange(
            sheet, new CellRangeAddress(1, quantidade, categoryCol, categoryCol));
        XDDFNumericalDataSource<Double> values1 = XDDFDataSourcesFactory.fromNumericCellRange(
            sheet, new CellRangeAddress(1, quantidade, firstValueCol, firstValueCol));
        XDDFNumericalDataSource<Double> values2 = XDDFDataSourcesFactory.fromNumericCellRange(
            sheet, new CellRangeAddress(1, quantidade, secondValueCol, secondValueCol));
        data.addSeries(categories, values1).setTitle(firstTitle, null);
        data.addSeries(categories, values2).setTitle(secondTitle, null);
        chart.plot(data);
    }

    private static void criarGraficoPizza(XSSFSheet sheet, int firstRow, int firstCol,
                                          int lastRow, int lastCol, int ignored,
                                          int quantidade, int categoryCol, int valueCol) {
        XSSFDrawing drawing = (XSSFDrawing) sheet.createDrawingPatriarch();
        XSSFClientAnchor anchor = drawing.createAnchor(0, 0, 0, 0,
            firstCol, firstRow, lastCol, lastRow);
        XSSFChart chart = drawing.createChart(anchor);
        chart.setTitleText("Presenças x faltas");
        chart.setTitleOverlay(false);
        chart.getOrAddLegend().setPosition(LegendPosition.BOTTOM);
        XDDFChartData data = chart.createData(ChartTypes.PIE, null, null);
        XDDFCategoryDataSource categories = XDDFDataSourcesFactory.fromStringCellRange(
            sheet, new CellRangeAddress(1, quantidade, categoryCol, categoryCol));
        XDDFNumericalDataSource<Double> values = XDDFDataSourcesFactory.fromNumericCellRange(
            sheet, new CellRangeAddress(1, quantidade, valueCol, valueCol));
        data.addSeries(categories, values);
        chart.plot(data);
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
