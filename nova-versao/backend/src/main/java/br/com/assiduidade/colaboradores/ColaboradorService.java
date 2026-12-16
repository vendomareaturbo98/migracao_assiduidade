package br.com.assiduidade.colaboradores;

import static br.com.assiduidade.colaboradores.ColaboradorDtos.*;

import java.io.*;
import java.nio.ByteBuffer;
import java.nio.charset.*;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;

import org.apache.commons.csv.*;
import org.apache.poi.ss.usermodel.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ColaboradorService {
    private final JdbcTemplate jdbc;
    private static final Pattern RJU = Pattern.compile("RJU\\s*$", Pattern.CASE_INSENSITIVE);
    private static final RowMapper<ColaboradorResponse> MAPPER = (rs, n) ->
        new ColaboradorResponse(rs.getLong("id"), rs.getString("nome"), rs.getString("matricula"),
            rs.getString("cargo"), rs.getInt("ativo") == 1, rs.getString("unidade"), rs.getString("especialidade"));

    public ColaboradorService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public static String normalizar(String valor) {
        if (valor == null) return "";
        String s = Normalizer.normalize(valor.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFKD)
            .replaceAll("\\p{M}+", "");
        return s.replaceAll("\\s+", " ").trim();
    }

    public List<ColaboradorResponse> listar(boolean ativos) {
        return jdbc.query("SELECT id,nome,matricula,cargo,unidade,especialidade,ativo FROM colaboradores " +
            (ativos ? "WHERE ativo=1 " : "") + "ORDER BY nome", MAPPER);
    }

    public ColaboradorResponse buscar(Long id) {
        return jdbc.query("SELECT id,nome,matricula,cargo,unidade,especialidade,ativo FROM colaboradores WHERE id=?", MAPPER, id)
            .stream().findFirst().orElseThrow(() -> new NoSuchElementException("Colaborador não encontrado."));
    }

    @Transactional
    public ColaboradorResponse criar(ColaboradorRequest req) {
        String nome=req.nome().trim(), cargo=req.cargo().trim(), chave=normalizar(nome);
        Classificacao cls=validarClassificacao(cargo,req.unidade(),req.especialidade());
        validarNomeCargo(nome,cargo);
        if (existe(chave, null)) throw new IllegalArgumentException("Já existe colaborador com esse nome normalizado.");
        jdbc.update("INSERT INTO colaboradores(nome,nome_chave,matricula,cargo,unidade,especialidade,ativo) VALUES (?,?,?,?,?,?,1)",
            nome,chave,vazio(req.matricula()),cargo,cls.unidade(),cls.especialidade());
        return porChave(chave);
    }

    @Transactional
    public ColaboradorResponse atualizar(Long id, ColaboradorRequest req) {
        buscar(id);
        String nome=req.nome().trim(), cargo=req.cargo().trim(), chave=normalizar(nome);
        Classificacao cls=validarClassificacao(cargo,req.unidade(),req.especialidade());
        validarNomeCargo(nome,cargo);
        if (existe(chave,id)) throw new IllegalArgumentException("Já existe outro colaborador com esse nome.");
        jdbc.update("UPDATE colaboradores SET nome=?,nome_chave=?,matricula=?,cargo=?,unidade=?,especialidade=? WHERE id=?",
            nome,chave,vazio(req.matricula()),cargo,cls.unidade(),cls.especialidade(),id);
        return buscar(id);
    }

    @Transactional
    public void alterarStatus(Long id, boolean ativo) {
        buscar(id);
        jdbc.update("UPDATE colaboradores SET ativo=? WHERE id=?",ativo?1:0,id);
    }

    @Transactional
    public void excluir(Long id) {
        buscar(id);
        List<Map<String, Object>> referencias = jdbc.queryForList("""
            SELECT tc.table_schema, tc.table_name, kcu.column_name
            FROM information_schema.table_constraints tc
            JOIN information_schema.key_column_usage kcu
              ON tc.constraint_catalog = kcu.constraint_catalog
             AND tc.constraint_schema = kcu.constraint_schema
             AND tc.constraint_name = kcu.constraint_name
             AND tc.table_schema = kcu.table_schema
             AND tc.table_name = kcu.table_name
            JOIN information_schema.constraint_column_usage ccu
              ON tc.constraint_catalog = ccu.constraint_catalog
             AND tc.constraint_schema = ccu.constraint_schema
             AND tc.constraint_name = ccu.constraint_name
            WHERE tc.constraint_type = 'FOREIGN KEY'
              AND ccu.table_schema = 'public'
              AND ccu.table_name = 'colaboradores'
              AND ccu.column_name = 'id'
            """);
        for (Map<String, Object> ref : referencias) {
            String schema = Objects.toString(ref.get("table_schema"));
            String tabela = Objects.toString(ref.get("table_name"));
            String coluna = Objects.toString(ref.get("column_name"));
            String sql = "SELECT EXISTS (SELECT 1 FROM \"" + schema.replace("\"", "\"\"")
                + "\".\"" + tabela.replace("\"", "\"\"") + "\" WHERE \""
                + coluna.replace("\"", "\"\"") + "\" = ?)";
            Boolean possuiVinculo = jdbc.queryForObject(sql, Boolean.class, id);
            if (Boolean.TRUE.equals(possuiVinculo)) {
                throw new IllegalArgumentException(
                    "Não é possível excluir este colaborador porque existem registros vinculados ao seu histórico. Inative o cadastro para preservá-los.");
            }
        }
        jdbc.update("DELETE FROM colaboradores WHERE id=?", id);
    }

    public List<String> listarAbas(MultipartFile arquivo) {
        if(arquivo==null || arquivo.isEmpty()) throw new IllegalArgumentException("Selecione um arquivo.");
        String nome=Objects.toString(arquivo.getOriginalFilename(),"").toLowerCase(Locale.ROOT);
        if(nome.endsWith(".csv")) return List.of("CSV");
        if(!nome.endsWith(".xlsx") && !nome.endsWith(".xls"))
            throw new IllegalArgumentException("Envie arquivo Excel (.xlsx, .xls) ou CSV.");
        try(InputStream in=arquivo.getInputStream(); Workbook wb=WorkbookFactory.create(in)) {
            List<String> abas=new ArrayList<>();
            for(int i=0;i<wb.getNumberOfSheets();i++) abas.add(wb.getSheetName(i));
            return abas;
        } catch(Exception e) {
            throw new IllegalArgumentException("Não foi possível identificar as abas da planilha.");
        }
    }

    public ResultadoImportacao analisar(MultipartFile arquivo, int aba) {
        List<LinhaImportacao> linhas = ler(arquivo, aba);
        Map<String,List<LinhaImportacao>> grupos=new LinkedHashMap<>();
        linhas.forEach(l -> grupos.computeIfAbsent(l.chave(),k->new ArrayList<>()).add(l));
        List<LinhaImportacao> excluidos=new ArrayList<>(), ambiguos=new ArrayList<>(), candidatas=new ArrayList<>(), pendentes=new ArrayList<>();
        for (List<LinhaImportacao> grupo:grupos.values()) {
            if (grupo.size()==1) {
                LinhaImportacao unica=grupo.get(0);
                if(unica.problema()!=null && !unica.problema().isBlank()) pendentes.add(unica);
                else candidatas.add(unica);
                continue;
            }
            List<LinhaImportacao> rju=grupo.stream().filter(this::ehRju).toList();
            List<LinhaImportacao> nao=grupo.stream().filter(l->!ehRju(l)).toList();
            if (!rju.isEmpty() && !nao.isEmpty()) {
                excluidos.addAll(rju);
                for(LinhaImportacao l:nao) {
                    if(l.problema()!=null && !l.problema().isBlank()) pendentes.add(l);
                    else candidatas.add(l);
                }
            } else ambiguos.addAll(grupo);
        }
        Map<String,Long> qtd=new HashMap<>();
        candidatas.forEach(l->qtd.merge(l.chave(),1L,Long::sum));
        List<LinhaImportacao> importaveis=new ArrayList<>();
        for (LinhaImportacao l:candidatas) if(qtd.get(l.chave())>1) ambiguos.add(l); else importaveis.add(l);
        return new ResultadoImportacao(importaveis,excluidos,ambiguos,pendentes);
    }

    @Transactional
    public ResumoImportacao importar(List<LinhaImportacao> registros) {
        if(registros==null || registros.isEmpty()) throw new IllegalArgumentException("Nenhum registro importável.");
        int novos=0, atualizados=0; Set<String> chaves=new HashSet<>();
        for(LinhaImportacao l:registros) {
            if (l == null) throw new IllegalArgumentException("Registro de importação inválido.");
            String nome=Objects.toString(l.nome(), "").trim(), cargo=Objects.toString(l.cargo(), "").trim();
            Classificacao cls=validarClassificacao(cargo,l.unidade(),l.especialidade());
            String chave=normalizar(nome);
            validarNomeCargo(nome,cargo);
            if(!chave.equals(l.chave()) || !chaves.add(chave))
                throw new IllegalArgumentException("Registro inválido ou duplicado na confirmação.");
            if(existe(chave,null)) {
                jdbc.update("UPDATE colaboradores SET nome=?,matricula=?,cargo=?,unidade=?,especialidade=?,ativo=1 WHERE nome_chave=?",
                    nome,vazio(l.matricula()),cargo,cls.unidade(),cls.especialidade(),chave); atualizados++;
            } else {
                jdbc.update("INSERT INTO colaboradores(nome,nome_chave,matricula,cargo,unidade,especialidade,ativo) VALUES (?,?,?,?,?,?,1)",
                    nome,chave,vazio(l.matricula()),cargo,cls.unidade(),cls.especialidade()); novos++;
            }
        }
        return new ResumoImportacao(novos,atualizados);
    }

    private List<LinhaImportacao> ler(MultipartFile arquivo, int aba) {
        if(arquivo==null || arquivo.isEmpty()) throw new IllegalArgumentException("Selecione um arquivo.");
        String nome=Objects.toString(arquivo.getOriginalFilename(),"").toLowerCase(Locale.ROOT);
        try {
            if(nome.endsWith(".xlsx") || nome.endsWith(".xls")) return lerExcel(arquivo,aba);
            if(nome.endsWith(".csv")) return lerCsv(arquivo);
            throw new IllegalArgumentException("Envie arquivo Excel (.xlsx, .xls) ou CSV.");
        } catch(IllegalArgumentException e) { throw e; }
        catch(Exception e) { throw new IllegalArgumentException("Não foi possível ler o arquivo. Confira o formato e os cabeçalhos."); }
    }

    private List<LinhaImportacao> lerExcel(MultipartFile arquivo, int aba) throws IOException {
        try(InputStream in=arquivo.getInputStream(); Workbook wb=WorkbookFactory.create(in)) {
            if(aba<0 || aba>=wb.getNumberOfSheets()) throw new IllegalArgumentException("A aba selecionada não existe.");
            Sheet sh=wb.getSheetAt(aba);
            if(sh.getPhysicalNumberOfRows()==0) throw new IllegalArgumentException("A planilha está vazia.");
            DataFormatter fmt=new DataFormatter(Locale.forLanguageTag("pt-BR"));
            Row h=sh.getRow(sh.getFirstRowNum());
            int cn=coluna(h,fmt,"nome","nome completo"), cm=coluna(h,fmt,"matricula"), cc=coluna(h,fmt,"cargo efetivo","cargo"), cu=coluna(h,fmt,"especializacao/unidade","especializacao unidade","especialidade/unidade","especialidade");
            validarCabecalhos(cn,cm,cc,cu);
            List<LinhaImportacao> out=new ArrayList<>();
            for(int i=h.getRowNum()+1;i<=sh.getLastRowNum();i++) {
                Row r=sh.getRow(i); if(r==null) continue;
                adicionarSeValida(out,fmt.formatCellValue(r.getCell(cn)),fmt.formatCellValue(r.getCell(cm)),fmt.formatCellValue(r.getCell(cc)),fmt.formatCellValue(r.getCell(cu)));
            }
            return out;
        }
    }

    private List<LinhaImportacao> lerCsv(MultipartFile arquivo) throws IOException {
        byte[] bytes=arquivo.getBytes();
        String conteudo;
        try {
            CharsetDecoder decoder=StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT).onUnmappableCharacter(CodingErrorAction.REPORT);
            conteudo=decoder.decode(ByteBuffer.wrap(bytes)).toString();
        } catch(CharacterCodingException e) { conteudo=new String(bytes, StandardCharsets.ISO_8859_1); }
        if(!conteudo.isEmpty() && conteudo.charAt(0)=='\uFEFF') conteudo=conteudo.substring(1);
        String primeira=conteudo.lines().findFirst().orElse("");
        char delimitador=detectarDelimitador(primeira);
        CSVFormat formato=CSVFormat.DEFAULT.builder().setDelimiter(delimitador).setHeader().setSkipHeaderRecord(true).setIgnoreEmptyLines(true).get();
        try(CSVParser parser=CSVParser.parse(conteudo,formato)) {
            Map<String,String> headers=new HashMap<>();
            for(String h:parser.getHeaderNames()) headers.put(cabecalho(h),h);
            String nome=resolver(headers,"nome","nomecompleto"), matricula=resolver(headers,"matricula"), cargo=resolver(headers,"cargoefetivo","cargo"), classificacao=resolver(headers,"especializacao/unidade","especializacao unidade","especialidade/unidade","especialidade");
            if(nome==null || matricula==null || cargo==null || classificacao==null) throw new IllegalArgumentException("O CSV precisa conter Nome, Matrícula, Cargo Efetivo e Especialização/Unidade.");
            List<LinhaImportacao> out=new ArrayList<>();
            for(CSVRecord r:parser) adicionarSeValida(out,r.get(nome),r.get(matricula),r.get(cargo),r.get(classificacao));
            return out;
        }
    }

    private char detectarDelimitador(String linha) {
        char[] candidatos={';',',','\t'};
        char melhor=';'; int maior=-1;
        for(char c:candidatos){int qtd=0;for(int i=0;i<linha.length();i++)if(linha.charAt(i)==c)qtd++;if(qtd>maior){maior=qtd;melhor=c;}}
        return melhor;
    }
    private void adicionarSeValida(List<LinhaImportacao> out,String n,String m,String c,String classificacao) {
        String nome=Objects.toString(n,"").trim(), cargo=Objects.toString(c,"").trim();
        if(!nome.isBlank()) { Classificacao cls=classificar(cargo,classificacao);
            out.add(new LinhaImportacao(nome,Objects.toString(m,"").trim(),cargo,normalizar(nome),cls.unidade(),cls.especialidade(),cls.problema())); }
    }
    private void validarCabecalhos(int n,int m,int c,int u) {
        if(n<0 || m<0 || c<0 || u<0) throw new IllegalArgumentException("O arquivo precisa conter Nome, Matrícula, Cargo Efetivo e Especialização/Unidade.");
    }
    private int coluna(Row h,DataFormatter f,String... nomes) {
        if(h==null) return -1;
        Map<String,Integer> m=new HashMap<>();
        for(Cell c:h) m.put(cabecalho(f.formatCellValue(c)),c.getColumnIndex());
        for(String n:nomes) if(m.containsKey(cabecalho(n))) return m.get(cabecalho(n));
        return -1;
    }
    private String resolver(Map<String,String> headers,String... nomes) {
        for(String n:nomes){String v=headers.get(cabecalho(n));if(v!=null)return v;} return null;
    }
    private String cabecalho(String s) { return normalizar(s).replaceAll("[^a-z0-9]",""); }
    private boolean ehRju(LinhaImportacao l) { return l.cargo()!=null && RJU.matcher(l.cargo()).find(); }
    private boolean existe(String chave,Long id) {
        Integer n=id==null?jdbc.queryForObject("SELECT COUNT(*) FROM colaboradores WHERE nome_chave=?",Integer.class,chave):
            jdbc.queryForObject("SELECT COUNT(*) FROM colaboradores WHERE nome_chave=? AND id<>?",Integer.class,chave,id);
        return n!=null && n>0;
    }
    private ColaboradorResponse porChave(String chave) {
        return jdbc.query("SELECT id,nome,matricula,cargo,unidade,especialidade,ativo FROM colaboradores WHERE nome_chave=?",MAPPER,chave).get(0);
    }
    private record Classificacao(String unidade,String especialidade,String problema) {}
    private Classificacao classificar(String cargo,String valor) {
        String v=normalizar(valor).toUpperCase(Locale.ROOT);
        boolean medico=normalizar(cargo).contains("medic");
        if(medico) {
            String esp=switch(v) {
                case "CLINICA MEDICA" -> "Clínica Médica";
                case "INFECTOLOGIA","INFECTO" -> "Infectologia";
                case "GERIATRIA","GERI" -> "Geriatria";
                case "ENDOCRINOLOGIA","ENDOCRINO" -> "Endocrinologia";
                case "DERMATOLOGIA","DERMATO" -> "Dermatologia";
                case "REUMATOLOGIA","REUMATO" -> "Reumatologia";
                case "TRR" -> "TRR";
                case "CREDESH" -> "CREDESH";
                default -> null;
            };
            return esp==null ? new Classificacao(null,null,"Especialidade médica ausente ou não reconhecida.") : new Classificacao(null,esp,null);
        }
        String un=switch(v) {
            case "UCM" -> "UCM";
            case "INFECTOLOGIA","INFECTO" -> "Infectologia";
            case "CREDESH" -> "CREDESH";
            default -> null;
        };
        return un==null ? new Classificacao(null,null,"Unidade ausente ou não reconhecida.") : new Classificacao(un,null,null);
    }
    private Classificacao validarClassificacao(String cargo,String unidade,String especialidade) {
        Classificacao cls=classificar(cargo,normalizar(cargo).contains("medic")?especialidade:unidade);
        if(cls.problema()!=null) throw new IllegalArgumentException(cls.problema()+" Corrija a classificação antes de salvar.");
        return cls;
    }
    private String vazio(String s) { return s==null?"":s.trim(); }
    private void validarNomeCargo(String nome,String cargo) {
        if(nome.isBlank() || cargo.isBlank()) throw new IllegalArgumentException("Nome e cargo são obrigatórios.");
    }
}
