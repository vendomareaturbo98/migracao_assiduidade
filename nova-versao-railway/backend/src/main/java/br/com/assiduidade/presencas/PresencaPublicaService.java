package br.com.assiduidade.presencas;

import static br.com.assiduidade.presencas.PresencaPublicaDtos.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PresencaPublicaService {
    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private final JdbcTemplate jdbc;

    public PresencaPublicaService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private Long localizarColaborador(String matricula) {
        String valor = matricula == null ? "" : matricula.trim();
        if (valor.isBlank()) {
            throw new IllegalArgumentException("Informe sua matrícula.");
        }

        List<Long> ids = jdbc.query(
            """
            SELECT id
            FROM colaboradores
            WHERE ativo = 1 AND TRIM(matricula) = ?
            ORDER BY id
            """,
            (rs, row) -> rs.getLong("id"),
            valor
        );

        if (ids.isEmpty()) {
            throw new NoSuchElementException("Matrícula não encontrada ou colaborador inativo.");
        }
        if (ids.size() > 1) {
            throw new IllegalStateException(
                "Esta matrícula está vinculada a mais de um colaborador. Procure a administração."
            );
        }
        return ids.get(0);
    }

    public ConsultaResponse consultar(String matricula) {
        Long colaboradorId = localizarColaborador(matricula);
        LocalDate hoje = LocalDate.now(FUSO_BRASIL);

        List<TreinamentoDisponivel> treinamentos = jdbc.query(
            """
            SELECT
                t.id,
                t.titulo,
                t.data,
                t.data_dia2,
                t.hora_inicio,
                t.hora_fim,
                t.carga_horaria,
                COALESCE(p.presente, 0) = 1 AS confirmada
            FROM treinamentos t
            INNER JOIN elegibilidade e
                ON e.treinamento_id = t.id
            LEFT JOIN presencas p
                ON p.treinamento_id = t.id
               AND p.colaborador_id = e.colaborador_id
            WHERE e.colaborador_id = ?
              AND t.situacao NOT IN ('Cancelado', 'Remarcado')
              AND (
                    LEFT(t.data, 10) = ?
                    OR LEFT(COALESCE(t.data_dia2, ''), 10) = ?
              )
            ORDER BY t.hora_inicio, t.id
            """,
            (rs, row) -> {
                String data = rs.getString("data");
                String dataDia2 = rs.getString("data_dia2");
                return new TreinamentoDisponivel(
                    rs.getLong("id"),
                    rs.getString("titulo"),
                    LocalDate.parse(data.substring(0, 10)),
                    dataDia2 == null || dataDia2.isBlank()
                        ? null : LocalDate.parse(dataDia2.substring(0, 10)),
                    LocalTime.parse(rs.getString("hora_inicio").substring(0, 5)),
                    LocalTime.parse(rs.getString("hora_fim").substring(0, 5)),
                    rs.getDouble("carga_horaria"),
                    rs.getBoolean("confirmada")
                );
            },
            colaboradorId,
            hoje.toString(),
            hoje.toString()
        );

        return new ConsultaResponse(treinamentos);
    }

    @Transactional
    public ConfirmacaoResponse confirmar(ConfirmacaoRequest request) {
        if (request == null || request.treinamentoId() == null) {
            throw new IllegalArgumentException("Treinamento inválido.");
        }

        Long colaboradorId = localizarColaborador(request.matricula());
        LocalDate hoje = LocalDate.now(FUSO_BRASIL);

        List<String> titulos = jdbc.query(
            """
            SELECT titulo
            FROM treinamentos
            WHERE id = ?
              AND situacao NOT IN ('Cancelado', 'Remarcado')
              AND (
                    LEFT(data, 10) = ?
                    OR LEFT(COALESCE(data_dia2, ''), 10) = ?
              )
            """,
            (rs, row) -> rs.getString("titulo"),
            request.treinamentoId(),
            hoje.toString(),
            hoje.toString()
        );

        if (titulos.isEmpty()) {
            throw new IllegalArgumentException(
                "Este treinamento não está disponível para confirmação hoje."
            );
        }

        Integer elegivel = jdbc.queryForObject(
            """
            SELECT COUNT(*)
            FROM elegibilidade
            WHERE treinamento_id = ? AND colaborador_id = ?
            """,
            Integer.class,
            request.treinamentoId(),
            colaboradorId
        );

        if (elegivel == null || elegivel == 0) {
            throw new IllegalArgumentException(
                "Você não está na lista de participantes deste treinamento."
            );
        }

        int alteradas = jdbc.update(
            """
            INSERT INTO presencas
                (treinamento_id, colaborador_id, presente, observacao, atualizado_em)
            VALUES (?, ?, 1, '', CURRENT_TIMESTAMP::text)
            ON CONFLICT (treinamento_id, colaborador_id)
            DO UPDATE SET
                presente = 1,
                atualizado_em = CURRENT_TIMESTAMP::text
            WHERE presencas.presente = 0
            """,
            request.treinamentoId(),
            colaboradorId
        );

        if (alteradas == 0) {
            throw new IllegalStateException(
                "Sua presença neste treinamento já foi confirmada anteriormente."
            );
        }

        return new ConfirmacaoResponse(
            "Presença confirmada com sucesso.",
            titulos.get(0)
        );
    }
}