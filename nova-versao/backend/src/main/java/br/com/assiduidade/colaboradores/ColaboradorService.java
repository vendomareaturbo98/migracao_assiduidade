package br.com.assiduidade.colaboradores;

import static br.com.assiduidade.colaboradores.ColaboradorDtos.*;
import java.io.InputStream;
import java.text.Normalizer;
import java.util.*;
import java.util.regex.Pattern;
import org.apache.poi.ss.usermodel.*;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

@Service
public class ColaboradorService {
    private final JdbcTemplate jdbc;
    private static final RowMapper<ColaboradorResponse> MAPPER = (rs, n) ->
        new ColaboradorResponse(rs.getLong("id"), rs.getString("nome"), rs.getString("matricula"),
            rs.getString("cargo"), rs.getInt("ativo") == 1);
    public ColaboradorService(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    public static String normalizar(String valor) {
        if (valor == null) return "";
        String s = Normalizer.normalize(valor.trim().toLowerCase(Locale.ROOT), Normalizer.Form.NFKD)
            .replaceAll("\\p{M}+", "");
        return s.replaceAll("\\s+", " ").trim();
    }
    public List<ColaboradorResponse> listar(boolean ativos) {
        return jdbc.query("SELECT id,nome,matricula,cargo,ativo FROM colaboradores " +
            (ativos ? "WHERE ativo=1 " : "") + "ORDER BY nome", MAPPER);
    }
    public ColaboradorResponse buscar(Long id) {
        return jdbc.query("SELECT id,nome,matricula,cargo,ativo FROM colaboradores WHERE id=?", MAPPER, id)
            .stream().findFirst().orElseThrow(() -> new NoSuchElementException("Colaborador não encontrado."));
    }
    @Transactional
    public ColaboradorResponse criar(ColaboradorRequest req) {
        String nome=req.nome().trim(), cargo=req.cargo().trim(), chave=normalizar(nome);
        if (nome.isBlank() || cargo.isBlank()) throw new IllegalArgumentException("Nome e cargo são obrigatórios.");
        if (existe(chave, null)) throw new IllegalArgumentException("Já existe colaborador com esse nome normalizado.");
        jdbc.update("INSERT INTO colaboradores(nome,nome_chave,matricula,cargo,ativo) VALUES (?,?,?,?,1)",
            nome,chave,vazio(req.matricula()),cargo);
        return porChave(chave);
    }
    @Transactional
    public ColaboradorResponse atualizar(Long id, ColaboradorRequest req) {
        buscar(id);
        String nome=req.nome().trim(), cargo=req.cargo().trim(), chave=normalizar(nome);
        if (nome.isBlank() || cargo.isBlank()) throw new IllegalArgumentException("Nome e cargo são obrigatórios.");
        if (existe(chave,id)) throw new IllegalArgumentException("Já existe outro colaborador com esse nome.");
        jdbc.update("UPDATE colaboradores SET nome=?,nome_chave=?,matricula=?,cargo=? WHERE id=?",
            nome,chave,vazio(req.matricula()),cargo,id);
        return buscar(id);
    }
    @Transactional
    public void alterarStatus(Long id, boolean ativo) {
        buscar(id); jdbc.update("UPDATE colaboradores SET ativo=? WHERE id=?",ativo?1:0,id);
    }
    public ResultadoImportacao analisar(MultipartFile arquivo) {
        List<LinhaImportacao> linhas=ler(arquivo);
        Map<String,List<LinhaImportacao>> grupos=new LinkedHashMap<>();
        linhas.forEach(l -> grupos.computeIfAbsent(l.chave(),k->new ArrayList<>()).add(l));
        List<LinhaImportacao> excluidos=new ArrayList<>(), ambiguos=new ArrayList<>(), candidatas=new ArrayList<>();
        for (List<LinhaImportacao> grupo:grupos.values()) {
            if (grupo.size()==1) { candidatas.addAll(grupo); continue; }
            List<LinhaImportacao> rju=grupo.stream().filter(this::ehRju).toList();
            List<LinhaImportacao> nao=grupo.stream().filter(l->!ehRju(l)).toList();
            if (!rju.isEmpty() && !nao.isEmpty()) { excluidos.addAll(rju); candidatas.addAll(nao); }
            else ambiguos.addAll(grupo);
        }
        Map<String,Long> qtd=new HashMap<>();
        candidatas.forEach(l->qtd.merge(l.chave(),1L,Long::sum));
        List<LinhaImportacao> importaveis=new ArrayList<>();
        for (LinhaImportacao l:candidatas) if(qtd.get(l.chave())>1) ambiguos.add(l); else importaveis.add(l);
        return new ResultadoImportacao(importaveis,excluidos,ambiguos);
    }
    @Transactional
    public ResumoImportacao importar(List<LinhaImportacao> registros) {
        if(registros==null || registros.isEmpty()) throw new IllegalArgumentException("Nenhum registro importável.");
        int novos=0, atualizados=0; Set<String> chaves=new HashSet<>();
        for(LinhaImportacao l:registros) {
            String nome=Objects.toString(l.nome(),"").trim(), cargo=Objects.toString(l.cargo(),"").trim(), chave=normalizar(nome);
            if(nome.isBlank() || cargo.isBlank() || !chave.equals(l.chave()) || !chaves.add(chave))
                throw new IllegalArgumentException("Registro inválido ou duplicado na confirmação.");
            if(existe(chave,null)) {
                jdbc.update("UPDATE colaboradores SET nome=?,matricula=?,cargo=?,ativo=1 WHERE nome_chave=?",
                    nome,vazio(l.matricula()),cargo,chave); atualizados++;
            } else {
                jdbc.update("INSERT INTO colaboradores(nome,nome_chave,matricula,cargo,ativo) VALUES (?,?,?,?,1)",
                    nome,chave,vazio(l.matricula()),cargo); novos++;
            }
        }
        return new ResumoImportacao(novos,atualizados);
    }
    private List<LinhaImportacao> ler(MultipartFile arquivo) {
        if(arquivo==null || arquivo.isEmpty()) throw new IllegalArgumentException("Selecione uma planilha.");
        String nome=Objects.toString(arquivo.getOriginalFilename(),"").toLowerCase(Locale.ROOT);
        if(!nome.endsWith(".xlsx") && !nome.endsWith(".xls")) throw new IllegalArgumentException("Envie arquivo Excel (.xlsx ou .xls).");
        try(InputStream in=arquivo.getInputStream(); Workbook wb=WorkbookFactory.create(in)) {
            Sheet sh=wb.getSheetAt(0); DataFormatter fmt=new DataFormatter(Locale.forLanguageTag("pt-BR"));
            Row h=sh.getRow(sh.getFirstRowNum()); int cn=coluna(h,fmt,"nome","nome completo");
            int cm=coluna(h,fmt,"matricula"), cc=coluna(h,fmt,"cargo efetivo","cargo");
            if(cn<0||cm<0||cc<0) throw new IllegalArgumentException("A planilha precisa conter Nome, Matrícula e Cargo Efetivo.");
            List<LinhaImportacao> out=new ArrayList<>();
            for(int i=h.getRowNum()+1;i<=sh.getLastRowNum();i++) {
                Row r=sh.getRow(i); if(r==null) continue;
                String n=fmt.formatCellValue(r.getCell(cn)).trim();
                String m=fmt.formatCellValue(r.getCell(cm)).trim();
                String c=fmt.formatCellValue(r.getCell(cc)).trim();
                if(!n.isBlank()) out.add(new LinhaImportacao(n,m,c,normalizar(n)));
            }
            return out;
        } catch(IllegalArgumentException e) { throw e; }
        catch(Exception e) { throw new IllegalArgumentException("Não foi possível ler a planilha Excel."); }
    }
    private int coluna(Row h,DataFormatter f,String... nomes) {
        Map<String,Integer> m=new HashMap<>();
        for(Cell c:h) m.put(cabecalho(f.formatCellValue(c)),c.getColumnIndex());
        for(String n:nomes) if(m.containsKey(cabecalho(n))) return m.get(cabecalho(n));
        return -1;
    }
    private String cabecalho(String s) { return normalizar(s).replaceAll("[^a-z0-9]",""); }
    private boolean ehRju(LinhaImportacao l) { return Pattern.compile("RJU\\s*$",Pattern.CASE_INSENSITIVE).matcher(l.cargo()).find(); }
    private boolean existe(String chave,Long id) {
        Integer n=id==null?jdbc.queryForObject("SELECT COUNT(*) FROM colaboradores WHERE nome_chave=?",Integer.class,chave):
            jdbc.queryForObject("SELECT COUNT(*) FROM colaboradores WHERE nome_chave=? AND id<>?",Integer.class,chave,id);
        return n!=null && n>0;
    }
    private ColaboradorResponse porChave(String chave) {
        return jdbc.query("SELECT id,nome,matricula,cargo,ativo FROM colaboradores WHERE nome_chave=?",MAPPER,chave).get(0);
    }
    private String vazio(String s) { return s==null?"":s.trim(); }
}