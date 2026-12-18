package br.com.assiduidade.presencas;

import static br.com.assiduidade.presencas.PresencaAdminDtos.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.time.LocalDate;
import java.util.NoSuchElementException;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PresencaAdminService {
    private final JdbcTemplate jdbc;

    public PresencaAdminService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public ListaParticipantesResponse listarParticipantes(Long treinamentoId) {
        List<String> titulos = jdbc.query(
            "SELECT titulo FROM treinamentos WHERE id = ?",
            (rs, row) -> rs.getString("titulo"),
            treinamentoId
        );
        if (titulos.isEmpty()) {
            throw new NoSuchElementException("Treinamento não encontrado.");
        }

        List<ParticipanteResponse> participantes = new ArrayList<>(jdbc.query(
            """
            SELECT c.id AS colaborador_id, c.nome, c.matricula, c.cargo,
                   COALESCE(p.presente, 0) = 1 AS presente,
                   p.atualizado_em, COALESCE(p.observacao, '') AS observacao
            FROM elegibilidade e
            INNER JOIN colaboradores c ON c.id = e.colaborador_id
            LEFT JOIN presencas p
                ON p.treinamento_id = e.treinamento_id
               AND p.colaborador_id = e.colaborador_id
            WHERE e.treinamento_id = ?
            UNION
            SELECT c.id AS colaborador_id, c.nome, c.matricula, c.cargo,
                   COALESCE(p.presente, 0) = 1 AS presente,
                   p.atualizado_em, COALESCE(p.observacao, '') AS observacao
            FROM presencas p
            INNER JOIN colaboradores c ON c.id = p.colaborador_id
            WHERE p.treinamento_id = ?
              AND p.presente = 1
              AND NOT EXISTS (
                  SELECT 1 FROM elegibilidade e
                  WHERE e.treinamento_id = p.treinamento_id
                    AND e.colaborador_id = p.colaborador_id
              )
            ORDER BY nome
            """,
            (rs, row) -> new ParticipanteResponse(
                "COLABORADOR",
                rs.getLong("colaborador_id"),
                null,
                rs.getString("nome"),
                rs.getString("matricula"),
                rs.getString("cargo"),
                null,
                rs.getBoolean("presente"),
                rs.getString("atualizado_em"),
                rs.getString("observacao")
            ),
            treinamentoId, treinamentoId
        ));

        participantes.addAll(jdbc.query(
            """
            SELECT m.id AS membro_externo_id, m.matricula, m.cargo, m.vinculo,
                   COALESCE(p.presente, 0) = 1 AS presente,
                   p.atualizado_em, COALESCE(p.observacao, '') AS observacao
            FROM presencas_externos p
            INNER JOIN membros_externos m ON m.id = p.membro_externo_id
            WHERE p.treinamento_id = ?
            ORDER BY m.matricula
            """,
            (rs, row) -> new ParticipanteResponse(
                "EXTERNO",
                null,
                rs.getLong("membro_externo_id"),
                "Membro externo",
                rs.getString("matricula"),
                rs.getString("cargo"),
                rs.getString("vinculo"),
                rs.getBoolean("presente"),
                rs.getString("atualizado_em"),
                rs.getString("observacao")
            ),
            treinamentoId
        ));

        participantes.sort(Comparator.comparing(
            p -> p.nome() == null ? "" : p.nome(),
            String.CASE_INSENSITIVE_ORDER
        ));
        int presentes = (int) participantes.stream()
            .filter(ParticipanteResponse::presente)
            .count();

        return new ListaParticipantesResponse(
            treinamentoId,
            titulos.get(0),
            participantes.size(),
            presentes,
            participantes
        );
    }

    @Transactional
    public void alterarPresenca(Long treinamentoId, AlterarPresencaRequest request) {
        if (request == null || request.participanteId() == null
            || request.presente() == null
            || request.motivo() == null || request.motivo().isBlank()) {
            throw new IllegalArgumentException(
                "Informe o participante, a ação e o motivo da alteração."
            );
        }
        if (jdbc.queryForObject(
            "SELECT COUNT(*) FROM treinamentos WHERE id = ?",
            Integer.class, treinamentoId) == 0) {
            throw new NoSuchElementException("Treinamento não encontrado.");
        }

        validarTreinamentoNaoRealizado(treinamentoId);
        String tipo = request.tipoParticipante();
        if ("COLABORADOR".equals(tipo) && Boolean.TRUE.equals(request.presente())) {
            List<List<LocalDate>> datas = jdbc.query("""
                SELECT CAST(data AS DATE) AS dia1, CAST(NULLIF(data_dia2, '') AS DATE) AS dia2
                FROM treinamentos WHERE id=?
                """, (rs,row) -> {
                    List<LocalDate> dias = new ArrayList<>();
                    dias.add(rs.getDate("dia1").toLocalDate());
                    java.sql.Date dia2 = rs.getDate("dia2");
                    if (dia2 != null) dias.add(dia2.toLocalDate());
                    return dias;
                }, treinamentoId);
            List<LocalDate> diasTreinamento = datas.stream().flatMap(List::stream).toList();
            if (!diasTreinamento.isEmpty() && diasTreinamento.stream().allMatch(d -> estaAfastadoNaData(request.participanteId(), d))) {
                throw new IllegalArgumentException("Este colaborador está afastado durante todo o período do treinamento.");
            }
        }
        String matricula;
        Integer atual;
        String acao = request.presente() ? "ADICIONOU" : "REMOVEU";

        if ("COLABORADOR".equals(tipo)) {
            Integer elegivel = jdbc.queryForObject(
                "SELECT COUNT(*) FROM elegibilidade WHERE treinamento_id=? AND colaborador_id=?",
                Integer.class, treinamentoId, request.participanteId()
            );
            if ((elegivel == null || elegivel == 0) && Boolean.TRUE.equals(request.presente())) {
                throw new IllegalArgumentException("Para incluir um colaborador não elegível, utilize a aba específica.");
            }
            matricula = jdbc.query(
                "SELECT COALESCE(matricula, '') FROM colaboradores WHERE id=?",
                (rs, row) -> rs.getString(1),
                request.participanteId()
            ).stream().findFirst().orElseThrow(
                () -> new NoSuchElementException("Colaborador não encontrado.")
            );
            atual = jdbc.query(
                "SELECT presente FROM presencas WHERE treinamento_id=? AND colaborador_id=?",
                (rs, row) -> rs.getInt(1),
                treinamentoId, request.participanteId()
            ).stream().findFirst().orElse(0);
            if (atual == (request.presente() ? 1 : 0)) {
                throw new IllegalStateException(
                    request.presente() ? "Esta presença já está confirmada." : "Esta presença não está confirmada."
                );
            }
            jdbc.update(
                """
                INSERT INTO presencas
                    (treinamento_id, colaborador_id, presente, observacao, atualizado_em)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP::text)
                ON CONFLICT (treinamento_id, colaborador_id)
                DO UPDATE SET presente=EXCLUDED.presente,
                              observacao=EXCLUDED.observacao,
                              atualizado_em=CURRENT_TIMESTAMP::text
                """,
                treinamentoId, request.participanteId(),
                request.presente() ? 1 : 0, request.motivo().trim()
            );
        } else if ("EXTERNO".equals(tipo)) {
            matricula = jdbc.query(
                "SELECT matricula FROM membros_externos WHERE id=?",
                (rs, row) -> rs.getString(1),
                request.participanteId()
            ).stream().findFirst().orElseThrow(
                () -> new NoSuchElementException("Membro externo não encontrado.")
            );
            atual = jdbc.query(
                "SELECT presente FROM presencas_externos WHERE treinamento_id=? AND membro_externo_id=?",
                (rs, row) -> rs.getInt(1),
                treinamentoId, request.participanteId()
            ).stream().findFirst().orElse(0);
            if (atual == (request.presente() ? 1 : 0)) {
                throw new IllegalStateException(
                    request.presente() ? "Esta presença já está confirmada." : "Esta presença não está confirmada."
                );
            }
            jdbc.update(
                """
                INSERT INTO presencas_externos
                    (treinamento_id, membro_externo_id, presente, observacao, atualizado_em)
                VALUES (?, ?, ?, ?, CURRENT_TIMESTAMP::text)
                ON CONFLICT (treinamento_id, membro_externo_id)
                DO UPDATE SET presente=EXCLUDED.presente,
                              observacao=EXCLUDED.observacao,
                              atualizado_em=CURRENT_TIMESTAMP::text
                """,
                treinamentoId, request.participanteId(),
                request.presente() ? 1 : 0, request.motivo().trim()
            );
        } else {
            throw new IllegalArgumentException("Tipo de participante inválido.");
        }

        jdbc.update(
            """
            INSERT INTO presencas_admin_auditoria
                (treinamento_id, tipo_participante, participante_id, matricula, acao, motivo)
            VALUES (?, ?, ?, ?, ?, ?)
            """,
            treinamentoId, tipo, request.participanteId(), matricula,
            acao, request.motivo().trim()
        );
    }
    private void validarTreinamentoNaoRealizado(Long treinamentoId) {
        List<String> situacoes = jdbc.query("SELECT situacao FROM treinamentos WHERE id=?", (rs,row) -> rs.getString(1), treinamentoId);
        if (situacoes.isEmpty()) throw new NoSuchElementException("Treinamento não encontrado.");
        if ("Realizado".equals(situacoes.get(0))) throw new IllegalStateException("O treinamento já foi marcado como realizado. Não é possível alterar presenças.");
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

    @Transactional
    public void adicionarColaboradorNaoElegivel(Long treinamentoId, Long colaboradorId, String motivo) {
        if (colaboradorId == null || motivo == null || motivo.isBlank()) {
            throw new IllegalArgumentException("Informe o colaborador e o motivo da inclusão.");
        }
        validarTreinamentoNaoRealizado(treinamentoId);

        List<List<LocalDate>> datasEncontradas = jdbc.query("""
            SELECT CAST(data AS DATE) AS data_dia1,
                   CAST(NULLIF(data_dia2, '') AS DATE) AS data_dia2
            FROM treinamentos
            WHERE id = ?
            """,
            (rs, row) -> {
                List<LocalDate> datas = new ArrayList<>();
                datas.add(rs.getDate("data_dia1").toLocalDate());
                java.sql.Date segundoDia = rs.getDate("data_dia2");
                if (segundoDia != null) {
                    datas.add(segundoDia.toLocalDate());
                }
                return datas;
            },
            treinamentoId
        );

        List<LocalDate> datasTreinamento = datasEncontradas.stream()
            .findFirst()
            .orElseThrow(() -> new NoSuchElementException("Treinamento não encontrado."));

        boolean afastadoTodosOsDias = datasTreinamento.stream()
            .allMatch(data -> estaAfastadoNaData(colaboradorId, data));

        if (afastadoTodosOsDias) {
            throw new IllegalArgumentException(
                "Este colaborador está afastado durante todo o período do treinamento."
            );
        }
        String matricula = jdbc.query(
            "SELECT matricula FROM colaboradores WHERE id = ? AND ativo = 1",
            (rs, row) -> rs.getString("matricula"), colaboradorId
        ).stream().findFirst().orElseThrow(() -> new NoSuchElementException("Colaborador ativo não encontrado."));
        Integer elegivel = jdbc.queryForObject(
            "SELECT COUNT(*) FROM elegibilidade WHERE treinamento_id=? AND colaborador_id=?",
            Integer.class, treinamentoId, colaboradorId
        );
        if (elegivel != null && elegivel > 0) {
            throw new IllegalArgumentException("Este colaborador já é elegível para o treinamento. Utilize a lista principal.");
        }
        Integer presente = jdbc.query(
            "SELECT presente FROM presencas WHERE treinamento_id=? AND colaborador_id=?",
            (rs, row) -> rs.getInt(1), treinamentoId, colaboradorId
        ).stream().findFirst().orElse(0);
        if (presente == 1) throw new IllegalStateException("A presença deste colaborador já foi confirmada.");
        jdbc.update("""
            INSERT INTO presencas (treinamento_id, colaborador_id, presente, observacao, atualizado_em)
            VALUES (?, ?, 1, ?, CURRENT_TIMESTAMP::text)
            ON CONFLICT (treinamento_id, colaborador_id)
            DO UPDATE SET presente=1, observacao=EXCLUDED.observacao, atualizado_em=CURRENT_TIMESTAMP::text
            """, treinamentoId, colaboradorId, motivo.trim());
        jdbc.update("""
            INSERT INTO presencas_admin_auditoria
                (treinamento_id, tipo_participante, participante_id, matricula, acao, motivo)
            VALUES (?, 'COLABORADOR', ?, ?, 'ADICIONOU', ?)
            """, treinamentoId, colaboradorId, matricula, "[NÃO ELEGÍVEL] " + motivo.trim());
    }

}
