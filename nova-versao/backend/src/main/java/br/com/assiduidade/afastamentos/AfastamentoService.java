package br.com.assiduidade.afastamentos;

import static br.com.assiduidade.afastamentos.AfastamentoDtos.*;

import java.sql.Date;
import java.time.LocalDate;
import java.util.List;
import java.util.Locale;
import java.util.NoSuchElementException;
import java.util.regex.Pattern;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AfastamentoService {
    private static final Pattern RJU = Pattern.compile("\\bRJU\\b", Pattern.CASE_INSENSITIVE);

    private static final List<Motivo> MOTIVOS_RJU = List.of(
        new Motivo("SAUDE_PROPRIA", "Licença para tratamento da própria saúde (Lei 8.112/1990, arts. 202 a 206)"),
        new Motivo("DOENCA_FAMILIA", "Licença por doença em pessoa da família (arts. 83 e 203)"),
        new Motivo("GESTANTE_ADOTANTE", "Licença à gestante, adotante e licença-paternidade (arts. 207 a 210)"),
        new Motivo("ACIDENTE_SERVICO", "Licença por acidente em serviço (arts. 211 a 214)"),
        new Motivo("AFASTAMENTO_CONJUGE", "Afastamento para acompanhar cônjuge ou companheiro (art. 84)"),
        new Motivo("SERVICO_MILITAR", "Licença para serviço militar (art. 85)"),
        new Motivo("ATIVIDADE_POLITICA", "Licença para atividade política (art. 86)"),
        new Motivo("CAPACITACAO", "Licença para capacitação (art. 87)"),
        new Motivo("INTERESSES_PARTICULARES", "Licença para tratar de interesses particulares (art. 91)"),
        new Motivo("MANDATO_CLASSISTA", "Licença para desempenho de mandato classista (art. 92)"),
        new Motivo("MANDATO_ELETIVO", "Afastamento para exercício de mandato eletivo (art. 94)"),
        new Motivo("ESTUDO_EXTERIOR", "Afastamento para estudo ou missão no exterior (art. 95)"),
        new Motivo("POS_GRADUACAO", "Afastamento para participação em programa de pós-graduação stricto sensu (art. 96-A)"),
        new Motivo("DOACAO_SANGUE", "Ausência para doação de sangue (art. 97)"),
        new Motivo("CASAMENTO_LUTO", "Ausência por casamento ou falecimento de familiar (art. 97)"),
        new Motivo("JURI_SERVICO_ELEITORAL", "Convocação para júri ou serviço eleitoral (art. 102)"),
        new Motivo("FERIAS", "Férias"),
        new Motivo("OUTROS", "Outro afastamento autorizado — informar descrição")
    );

    private static final List<Motivo> MOTIVOS_EBSERH = List.of(
        new Motivo("SAUDE_PROPRIA", "Afastamento por motivo de saúde do empregado (atestado médico/odontológico)"),
        new Motivo("ACOMPANHAMENTO_FAMILIAR", "Acompanhamento de familiar/dependente em consulta, exame ou tratamento"),
        new Motivo("MATERNIDADE_ADOCAO", "Licença-maternidade ou licença por adoção"),
        new Motivo("PATERNIDADE", "Licença-paternidade"),
        new Motivo("ACIDENTE_TRABALHO", "Afastamento por acidente de trabalho ou doença ocupacional"),
        new Motivo("FERIAS", "Férias"),
        new Motivo("CASAMENTO", "Licença por casamento (gala)"),
        new Motivo("FALECIMENTO_FAMILIAR", "Licença por falecimento de familiar (nojo)"),
        new Motivo("DOACAO_SANGUE", "Ausência para doação de sangue"),
        new Motivo("SERVICO_ELEITORAL", "Convocação/serviço eleitoral"),
        new Motivo("SERVICO_MILITAR", "Serviço militar obrigatório"),
        new Motivo("CAPACITACAO", "Capacitação, treinamento ou atividade institucional autorizada"),
        new Motivo("MANDATO_SINDICAL", "Afastamento para mandato ou representação sindical, conforme norma aplicável"),
        new Motivo("ATIVIDADE_POLITICA", "Afastamento/licença para atividade política, conforme legislação"),
        new Motivo("LICENCA_SEM_REMUNERACAO", "Licença sem remuneração para interesse particular, quando autorizada"),
        new Motivo("OUTROS", "Outro afastamento autorizado — informar descrição")
    );

    private final JdbcTemplate jdbc;

    private static final RowMapper<AfastamentoResponse> MAPPER = (rs, row) -> {
        String cargo = rs.getString("cargo");
        String regime = ehRju(cargo) ? "RJU" : "EBSERH";
        Date inicio = rs.getDate("data_inicio");
        Date fim = rs.getDate("data_fim");
        Date encerramento = rs.getDate("data_encerramento");
        LocalDate hoje = LocalDate.now();
        boolean ativo = rs.getInt("ativo") == 1;
        boolean vigente = ativo
            && (inicio == null || !inicio.toLocalDate().isAfter(hoje))
            && (fim == null || !fim.toLocalDate().isBefore(hoje))
            && (encerramento == null || !encerramento.toLocalDate().isBefore(hoje));
        return new AfastamentoResponse(rs.getLong("id"), rs.getLong("colaborador_id"),
            rs.getString("colaborador_nome"), cargo, regime, descricaoMotivo(cargo, rs.getString("tipo")),
            inicio == null ? null : inicio.toLocalDate(), fim == null ? null : fim.toLocalDate(),
            encerramento == null ? null : encerramento.toLocalDate(),
            rs.getString("observacoes"), ativo, vigente);
    };

    public AfastamentoService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    private static boolean ehRju(String cargo) {
        return cargo != null && RJU.matcher(cargo.trim()).find();
    }
private static String descricaoMotivo(String cargo, String codigo) {
    List<Motivo> motivos = ehRju(cargo) ? MOTIVOS_RJU : MOTIVOS_EBSERH;

    return motivos.stream()
        .filter(m -> m.codigo().equals(codigo))
        .map(Motivo::descricao)
        .findFirst()
        .orElse(codigo);
}
    public List<Motivo> listarMotivos(Long colaboradorId) {
        String cargo = jdbc.query("SELECT cargo FROM colaboradores WHERE id=?",
            rs -> rs.next() ? rs.getString(1) : null, colaboradorId);
        if (cargo == null) throw new NoSuchElementException("Colaborador não encontrado.");
        return ehRju(cargo) ? MOTIVOS_RJU : MOTIVOS_EBSERH;
    }

    public List<ColaboradorOpcao> listarColaboradores() {
        return jdbc.query("""
            SELECT c.id,c.nome,c.cargo FROM colaboradores c
            WHERE c.ativo=1 AND NOT EXISTS (
              SELECT 1 FROM afastamentos a WHERE a.colaborador_id=c.id AND a.ativo=1
                AND a.data_inicio <= CURRENT_DATE
                AND (a.data_fim IS NULL OR a.data_fim >= CURRENT_DATE)
                AND (a.data_encerramento IS NULL OR a.data_encerramento >= CURRENT_DATE)
            ) ORDER BY c.nome
            """,
            (rs, row) -> {
                String cargo = rs.getString("cargo");
                return new ColaboradorOpcao(rs.getLong("id"), rs.getString("nome"), cargo,
                    ehRju(cargo) ? "RJU" : "EBSERH");
            });
    }

    public List<AfastamentoResponse> listar(boolean historico) {
        String sql = """
            SELECT a.id,a.colaborador_id,c.nome AS colaborador_nome,c.cargo,a.tipo,
                   a.data_inicio,a.data_fim,a.data_encerramento,a.observacoes,a.ativo
            FROM afastamentos a
            JOIN colaboradores c ON c.id=a.colaborador_id
            """ + (historico
                ? " WHERE a.ativo=0 OR (a.data_fim IS NOT NULL AND a.data_fim < CURRENT_DATE) OR (a.data_encerramento IS NOT NULL AND a.data_encerramento < CURRENT_DATE) OR a.data_inicio > CURRENT_DATE "
                : " WHERE a.ativo=1 AND a.data_inicio <= CURRENT_DATE AND (a.data_fim IS NULL OR a.data_fim >= CURRENT_DATE) AND (a.data_encerramento IS NULL OR a.data_encerramento >= CURRENT_DATE) ")
                + " ORDER BY a.data_inicio DESC,a.id DESC";
        return jdbc.query(sql, MAPPER);
    }

    @Transactional
    public AfastamentoResponse criar(AfastamentoRequest req) {
        validar(req);
        String cargo = jdbc.query("SELECT cargo FROM colaboradores WHERE id=? AND ativo=1",
            rs -> rs.next() ? rs.getString(1) : null, req.colaboradorId());
        if (cargo == null) throw new NoSuchElementException("Colaborador ativo não encontrado.");
        boolean motivoValido = (ehRju(cargo) ? MOTIVOS_RJU : MOTIVOS_EBSERH)
            .stream().anyMatch(m -> m.codigo().equals(req.tipo()));
        if (!motivoValido) throw new IllegalArgumentException("O motivo selecionado não corresponde ao regime do colaborador.");
        Long id = jdbc.queryForObject("""
            INSERT INTO afastamentos(colaborador_id,tipo,data_inicio,data_fim,observacoes,ativo)
            VALUES (?,?,?,?,?,1) RETURNING id
            """, Long.class, req.colaboradorId(), req.tipo(), req.dataInicio(),
            req.dataFim(), req.observacoes() == null ? "" : req.observacoes().trim());
        return buscar(id);
    }

    @Transactional
    public void encerrar(Long id) {
        buscar(id);
        jdbc.update("UPDATE afastamentos SET ativo=0,data_encerramento=CURRENT_DATE WHERE id=? AND ativo=1", id);
    }

    public AfastamentoResponse buscar(Long id) {
        return jdbc.query("""
            SELECT a.id,a.colaborador_id,c.nome AS colaborador_nome,c.cargo,a.tipo,
                   a.data_inicio,a.data_fim,a.data_encerramento,a.observacoes,a.ativo
            FROM afastamentos a JOIN colaboradores c ON c.id=a.colaborador_id
            WHERE a.id=?
            """, MAPPER, id).stream().findFirst()
            .orElseThrow(() -> new NoSuchElementException("Afastamento não encontrado."));
    }

    private void validar(AfastamentoRequest req) {
        if (req == null || req.colaboradorId() == null || req.tipo() == null || req.tipo().isBlank()
            || req.dataInicio() == null) throw new IllegalArgumentException("Informe colaborador, motivo e data de início.");
        if (req.dataFim() != null && req.dataFim().isBefore(req.dataInicio()))
            throw new IllegalArgumentException("A data final não pode ser anterior à data de início.");
        if (req.tipo().equals("OUTROS") && (req.observacoes() == null || req.observacoes().isBlank()))
            throw new IllegalArgumentException("Descreva o motivo do afastamento.");
    }
}
