package br.com.assiduidade.presencas;

import static br.com.assiduidade.presencas.PresencaExternaDtos.*;

import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.NoSuchElementException;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class PresencaExternaService {
    private static final ZoneId FUSO_BRASIL = ZoneId.of("America/Sao_Paulo");
    private static final List<String> CARGOS = List.of(
        "Enfermeiro",
        "Técnico de Enfermagem",
        "Auxiliar de Enfermagem",
        "Auxiliar de Saúde",
        "Médico",
        "Acadêmico de Enfermagem",
        "Acadêmico de Técnico de Enfermagem"
    );
    private static final List<String> VINCULOS = List.of("HuBrasil", "RJU", "UFU", "ESTES");

    private final JdbcTemplate jdbc;

    public PresencaExternaService(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    private String validarIdentificacao(String nome, String matricula, String cargo, String vinculo) {
        String nomeInformado = nome == null ? "" : nome.trim();
        String valor = matricula == null ? "" : matricula.trim();
        if (nomeInformado.isBlank()) {
            throw new IllegalArgumentException("Informe seu nome completo.");
        }
        if (valor.isBlank()) {
            throw new IllegalArgumentException("Informe sua matrícula.");
        }
        if (cargo == null || !CARGOS.contains(cargo)) {
            throw new IllegalArgumentException("Selecione um cargo válido.");
        }
        if (vinculo == null || !VINCULOS.contains(vinculo)) {
            throw new IllegalArgumentException("Selecione um vínculo válido.");
        }

        Integer cadastrado = jdbc.queryForObject(
            "SELECT COUNT(*) FROM colaboradores WHERE TRIM(matricula) = ?",
            Integer.class,
            valor
        );
        if (cadastrado != null && cadastrado > 0) {
            throw new IllegalStateException(
                "Esta matrícula pertence a um colaborador cadastrado. Utilize a confirmação de colaborador."
            );
        }
        return valor;
    }

    public ConsultaResponse consultar(String nome, String matricula, String cargo, String vinculo) {
        String valor = validarIdentificacao(nome, matricula, cargo, vinculo);
        LocalDate hoje = LocalDate.now(FUSO_BRASIL);

        List<TreinamentoDisponivel> treinamentos = jdbc.query(
            """
            SELECT t.id, t.titulo, t.data, t.data_dia2, t.hora_inicio, t.hora_fim,
                   t.carga_horaria, COALESCE(p.presente, 0) = 1 AS confirmada
            FROM treinamentos t
            LEFT JOIN membros_externos m ON m.matricula = ?
            LEFT JOIN presencas_externos p
                ON p.treinamento_id = t.id AND p.membro_externo_id = m.id
            WHERE t.situacao NOT IN ('Cancelado', 'Remarcado', 'Realizado')
              AND (LEFT(t.data, 10) = ?
                   OR LEFT(COALESCE(t.data_dia2, ''), 10) = ?)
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
            valor, hoje.toString(), hoje.toString()
        );
        return new ConsultaResponse(nome, treinamentos);
    }

    @Transactional
    public ConfirmacaoResponse confirmar(ConfirmacaoRequest request) {
        if (request == null || request.treinamentoId() == null) {
            throw new IllegalArgumentException("Treinamento inválido.");
        }
        String nome = request.nome() == null ? "" : request.nome().trim();
        String matricula = validarIdentificacao(
            nome, request.matricula(), request.cargo(), request.vinculo()
        );
        LocalDate hoje = LocalDate.now(FUSO_BRASIL);

        List<String> titulos = jdbc.query(
            """
            SELECT titulo FROM treinamentos
            WHERE id = ?
              AND situacao NOT IN ('Cancelado', 'Remarcado', 'Realizado')
              AND (LEFT(data, 10) = ?
                   OR LEFT(COALESCE(data_dia2, ''), 10) = ?)
            """,
            (rs, row) -> rs.getString("titulo"),
            request.treinamentoId(), hoje.toString(), hoje.toString()
        );
        if (titulos.isEmpty()) {
            throw new IllegalArgumentException(
                "Este treinamento não está disponível para confirmação hoje."
            );
        }

        Long membroId = jdbc.queryForObject(
            """
            INSERT INTO membros_externos (matricula, nome, cargo, vinculo)
            VALUES (?, ?, ?, ?)
            ON CONFLICT (matricula) DO UPDATE
                SET nome = EXCLUDED.nome,
                    cargo = EXCLUDED.cargo,
                    vinculo = EXCLUDED.vinculo
            RETURNING id
            """,
            Long.class, matricula, nome, request.cargo(), request.vinculo()
        );

        int alteradas = jdbc.update(
            """
            INSERT INTO presencas_externos
                (treinamento_id, membro_externo_id, presente, observacao, atualizado_em)
            VALUES (?, ?, 1, '', CURRENT_TIMESTAMP::text)
            ON CONFLICT (treinamento_id, membro_externo_id)
            DO UPDATE SET presente = 1, atualizado_em = CURRENT_TIMESTAMP::text
            WHERE presencas_externos.presente = 0
            """,
            request.treinamentoId(), membroId
        );
        if (alteradas == 0) {
            throw new IllegalStateException(
                "Sua presença neste treinamento já foi confirmada anteriormente."
            );
        }
        return new ConfirmacaoResponse("Presença confirmada com sucesso.", titulos.get(0));
    }
}
