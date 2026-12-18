package br.com.assiduidade.treinamentos;

import static br.com.assiduidade.treinamentos.TreinamentoDtos.*;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Set;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class TreinamentoService {
    private static final Set<String> SITUACOES =
        Set.of("Agendado", "Realizado", "Cancelado", "Remarcado");
    private static final String PUBLICO_TODOS = "Todos os colaboradores ativos";
    private static final String PUBLICO_SELECAO = "Selecionar por cargo e/ou colaborador";

    private final JdbcTemplate jdbc;

    public TreinamentoService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private final RowMapper<TreinamentoResponse> mapper = (rs, row) -> mapear(rs);

    private TreinamentoResponse mapear(ResultSet rs) throws SQLException {
        Long id = rs.getLong("id");
        List<Long> ids = jdbc.query(
            "SELECT colaborador_id FROM elegibilidade WHERE treinamento_id=? ORDER BY colaborador_id",
            (r, n) -> r.getLong(1), id);
        String dataDia2 = rs.getString("data_dia2");
        return new TreinamentoResponse(
            id,
            rs.getString("titulo"),
            LocalDate.parse(rs.getString("data").substring(0, 10)),
            dataDia2 == null || dataDia2.isBlank() ? null : LocalDate.parse(dataDia2.substring(0, 10)),
            java.time.LocalTime.parse(rs.getString("hora_inicio").substring(0, 5)),
            java.time.LocalTime.parse(rs.getString("hora_fim").substring(0, 5)),
            rs.getDouble("carga_horaria"),
            rs.getString("publico"),
            rs.getString("situacao"),
            rs.getString("observacoes"),
            rs.getInt("total_elegiveis"),
            ids
        );
    }

    public List<TreinamentoResponse> listar() {
        return jdbc.query("""
            SELECT t.*, (SELECT COUNT(*) FROM elegibilidade e
                         WHERE e.treinamento_id=t.id) AS total_elegiveis
            FROM treinamentos t
            ORDER BY t.data DESC, t.hora_inicio DESC, t.id DESC
            """, mapper);
    }

    public TreinamentoResponse buscar(Long id) {
        return jdbc.query("""
            SELECT t.*, (SELECT COUNT(*) FROM elegibilidade e
                         WHERE e.treinamento_id=t.id) AS total_elegiveis
            FROM treinamentos t WHERE t.id=?
            """, mapper, id).stream().findFirst()
            .orElseThrow(() -> new NoSuchElementException("Treinamento não encontrado."));
    }

    @Transactional
    public TreinamentoResponse criar(TreinamentoRequest req) {
        validar(req);
        List<Long> ids = validarElegibilidade(req);
        Long id = jdbc.queryForObject("""
            INSERT INTO treinamentos
                (titulo,data,data_dia2,hora_inicio,hora_fim,carga_horaria,
                 publico,situacao,observacoes)
            VALUES (?,?,?,?,?,?,?,?,?)
            RETURNING id
            """, Long.class,
            req.titulo().trim(), req.data().toString(),
            req.dataDia2() == null ? null : req.dataDia2().toString(),
            req.horaInicio().toString(), req.horaFim().toString(),
            req.cargaHoraria(), req.publico(), req.situacao(),
            req.observacoes() == null ? "" : req.observacoes().trim());
        salvarElegibilidade(id, ids);
        return buscar(id);
    }

    @Transactional
    public TreinamentoResponse atualizar(Long id, TreinamentoRequest req) {
        buscar(id);
        validar(req);
        List<Long> ids = validarElegibilidade(req);
        jdbc.update("""
            UPDATE treinamentos SET titulo=?,data=?,data_dia2=?,hora_inicio=?,
                hora_fim=?,carga_horaria=?,publico=?,situacao=?,observacoes=?
            WHERE id=?
            """,
            req.titulo().trim(), req.data().toString(),
            req.dataDia2() == null ? null : req.dataDia2().toString(),
            req.horaInicio().toString(), req.horaFim().toString(),
            req.cargaHoraria(), req.publico(), req.situacao(),
            req.observacoes() == null ? "" : req.observacoes().trim(), id);
        salvarElegibilidade(id, ids);
        return buscar(id);
    }

    @Transactional
    public void excluir(Long id) {
        buscar(id);
        jdbc.update("DELETE FROM treinamentos WHERE id=?", id);
    }

    @Transactional
    public TreinamentoResponse alterarSituacao(Long id, SituacaoRequest req) {
        buscar(id);
        if (req == null || !SITUACOES.contains(req.situacao()))
            throw new IllegalArgumentException("Situação inválida.");
        jdbc.update("UPDATE treinamentos SET situacao=? WHERE id=?", req.situacao(), id);
        return buscar(id);
    }

    private void validar(TreinamentoRequest req) {
        if (req == null || req.titulo() == null || req.titulo().isBlank()
            || req.data() == null || req.horaInicio() == null || req.horaFim() == null
            || req.cargaHoraria() == null || req.cargaHoraria() < 0.25
            || req.publico() == null || req.situacao() == null)
            throw new IllegalArgumentException("Preencha os campos obrigatórios do treinamento.");
        if (!req.horaFim().isAfter(req.horaInicio()))
            throw new IllegalArgumentException("O horário de término deve ser posterior ao início.");
        if (req.dataDia2() != null && !req.dataDia2().isAfter(req.data()))
            throw new IllegalArgumentException("A data do segundo dia deve ser posterior à data do primeiro dia.");
        if (!SITUACOES.contains(req.situacao()))
            throw new IllegalArgumentException("Situação inválida.");
        if (!PUBLICO_TODOS.equals(req.publico()) && !PUBLICO_SELECAO.equals(req.publico()))
            throw new IllegalArgumentException("Critério de elegibilidade inválido.");
    }

    private List<Long> validarElegibilidade(TreinamentoRequest req) {
        Set<Long> ids = new LinkedHashSet<>();

        if (PUBLICO_TODOS.equals(req.publico())) {
            List<Long> ativos = jdbc.query(
                "SELECT id FROM colaboradores WHERE ativo=1 ORDER BY id",
                (rs, row) -> rs.getLong(1)
            );

            for (Long id : ativos) {
                boolean afastadoDia1 = estaAfastadoNaData(id, req.data());
                boolean afastadoDia2 = req.dataDia2() != null
                    && estaAfastadoNaData(id, req.dataDia2());

                // Exclui apenas quem está afastado em todos os dias do treinamento.
                if (!afastadoDia1 || (req.dataDia2() != null && !afastadoDia2)) {
                    ids.add(id);
                }
            }
        } else if (req.colaboradorIds() != null) {
            ids.addAll(req.colaboradorIds());
        }

        if (ids.isEmpty()) {
            throw new IllegalArgumentException(
                "Não há colaboradores disponíveis para este treinamento."
            );
        }

        for (Long id : ids) {
            if (id == null || jdbc.queryForObject(
                "SELECT COUNT(*) FROM colaboradores WHERE id=? AND ativo=1",
                Integer.class, id) == 0) {
                throw new IllegalArgumentException(
                    "A seleção contém colaborador inexistente ou inativo."
                );
            }

            boolean afastadoDia1 = estaAfastadoNaData(id, req.data());
            boolean afastadoDia2 = req.dataDia2() != null
                && estaAfastadoNaData(id, req.dataDia2());

            if (afastadoDia1 && (req.dataDia2() == null || afastadoDia2)) {
                throw new IllegalArgumentException(
                    "O colaborador de ID " + id
                    + " está afastado durante todo o período do treinamento."
                );
            }
        }

        return new ArrayList<>(ids);
    }

    private boolean estaAfastadoNaData(Long colaboradorId, LocalDate data) {
        Integer quantidade = jdbc.queryForObject("""
            SELECT COUNT(*)
            FROM afastamentos a
            WHERE a.colaborador_id = ?
              AND a.ativo = 1
              AND a.data_inicio <= CAST(? AS DATE)
              AND (a.data_fim IS NULL OR a.data_fim >= CAST(? AS DATE))
              AND (a.data_encerramento IS NULL
                   OR a.data_encerramento >= CAST(? AS DATE))
            """,
            Integer.class,
            colaboradorId, data, data, data
        );

        return quantidade != null && quantidade > 0;
    }

    private void salvarElegibilidade(Long treinamentoId, List<Long> ids) {
        jdbc.update("DELETE FROM elegibilidade WHERE treinamento_id=?", treinamentoId);
        for (Long colaboradorId : ids) {
            jdbc.update("""
                INSERT INTO elegibilidade(treinamento_id,colaborador_id)
                VALUES (?,?) ON CONFLICT (treinamento_id,colaborador_id) DO NOTHING
                """, treinamentoId, colaboradorId);
        }
    }
}
