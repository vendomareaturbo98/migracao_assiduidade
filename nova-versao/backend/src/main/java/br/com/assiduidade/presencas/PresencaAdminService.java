package br.com.assiduidade.presencas;

import static br.com.assiduidade.presencas.PresencaAdminDtos.*;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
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
            ORDER BY c.nome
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
            treinamentoId
        ));

        participantes.addAll(jdbc.query(
            """
            SELECT m.id AS membro_externo_id, m.matricula, m.cargo, m.vinculo,
                   COALESCE(p.presente, 0) = 1 AS presente,
                   p.atualizado_em, COALESCE(p.observacao, '') AS observacao
            FROM membros_externos m
            LEFT JOIN presencas_externos p
                ON p.membro_externo_id = m.id AND p.treinamento_id = ?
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

        String tipo = request.tipoParticipante();
        String matricula;
        Integer atual;
        String acao = request.presente() ? "ADICIONOU" : "REMOVEU";

        if ("COLABORADOR".equals(tipo)) {
            Integer elegivel = jdbc.queryForObject(
                "SELECT COUNT(*) FROM elegibilidade WHERE treinamento_id=? AND colaborador_id=?",
                Integer.class, treinamentoId, request.participanteId()
            );
            if (elegivel == null || elegivel == 0) {
                throw new IllegalArgumentException("Colaborador não é elegível para este treinamento.");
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
}
