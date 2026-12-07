package br.com.assiduidade.presencas;

import static br.com.assiduidade.presencas.PresencaAdminDtos.*;

import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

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

        List<ParticipanteResponse> participantes = jdbc.query(
            """
            SELECT
                c.id AS colaborador_id,
                c.nome,
                c.matricula,
                c.cargo,
                COALESCE(p.presente, 0) = 1 AS presente,
                p.atualizado_em,
                COALESCE(p.observacao, '') AS observacao
            FROM elegibilidade e
            INNER JOIN colaboradores c ON c.id = e.colaborador_id
            LEFT JOIN presencas p
                ON p.treinamento_id = e.treinamento_id
               AND p.colaborador_id = e.colaborador_id
            WHERE e.treinamento_id = ?
            ORDER BY c.nome
            """,
            (rs, row) -> new ParticipanteResponse(
                rs.getLong("colaborador_id"),
                rs.getString("nome"),
                rs.getString("matricula"),
                rs.getString("cargo"),
                rs.getBoolean("presente"),
                rs.getString("atualizado_em"),
                rs.getString("observacao")
            ),
            treinamentoId
        );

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
}
