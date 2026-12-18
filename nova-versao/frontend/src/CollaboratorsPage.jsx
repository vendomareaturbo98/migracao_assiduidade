import { useEffect, useMemo, useRef, useState } from "react";
import { AlertCircle, Check, ChevronDown, Edit2, FileSpreadsheet, Plus, RefreshCw, Search, ToggleLeft, ToggleRight, Trash2, Upload, UserRound, Users, X } from "lucide-react";
import "./CollaboratorsPage.css";
import { apiFetch } from "./lib/api.js";
import { usePagination, Pagination } from "./Pagination.jsx";

const API = import.meta.env.VITE_API_URL || "";
const UNIDADES = ["UCM", "Infectologia", "CREDESH"];
const ESPECIALIDADES = ["Clínica Médica", "Infectologia", "Geriatria", "Endocrinologia", "Dermatologia", "Reumatologia", "TRR", "CREDESH"];
const ehMedico = (cargo) => String(cargo || "").normalize("NFD").replace(/[\u0300-\u036f]/g, "").toLowerCase().includes("medic");
const vazio = { nome: "", matricula: "", cargo: "", unidade: "", especialidade: "" };

async function requisicaoAfastamentos(path, options = {}) {
  const response = await apiFetch(`${API}/api/afastamentos${path}`, options);
  if (response.status === 204) return null;
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.erro || data.message || "Não foi possível concluir a operação.");
  return data;
}

function dataPt(data) {
  return data ? new Date(`${data}T12:00:00`).toLocaleDateString("pt-BR") : "Sem previsão";
}

function AfastamentosTab() {
  const [colaboradores, setColaboradores] = useState([]);
  const [motivos, setMotivos] = useState([]);
  const [afastamentos, setAfastamentos] = useState([]);
  const [historico, setHistorico] = useState(false);
  const [buscaAfastado, setBuscaAfastado] = useState("");
  const [form, setForm] = useState({ colaboradorId: "", tipo: "", dataInicio: new Date().toISOString().slice(0,10), dataFim: "", observacoes: "" });
  const [carregando, setCarregando] = useState(true);
  const [salvando, setSalvando] = useState(false);
  const [erro, setErro] = useState("");
  const [aviso, setAviso] = useState("");

  async function carregar() {
    setCarregando(true); setErro("");
    try {
      const [lista, pessoas] = await Promise.all([
        requisicaoAfastamentos(`?historico=${historico}`),
        requisicaoAfastamentos("/colaboradores")
      ]);
      setAfastamentos(lista); setColaboradores(pessoas);
    } catch (e) { setErro(e.message); }
    finally { setCarregando(false); }
  }
  useEffect(() => { carregar(); }, [historico]);

  useEffect(() => {
    if (!form.colaboradorId) { setMotivos([]); setForm(prev => ({...prev, tipo: ""})); return; }
    requisicaoAfastamentos(`/motivos?colaboradorId=${form.colaboradorId}`)
      .then(lista => { setMotivos(lista); setForm(prev => ({...prev, tipo: lista[0]?.codigo || ""})); })
      .catch(e => setErro(e.message));
  }, [form.colaboradorId]);

  async function salvar(e) {
    e.preventDefault(); setSalvando(true); setErro(""); setAviso("");
    try {
      await requisicaoAfastamentos("", { method: "POST", headers: {"Content-Type":"application/json"},
        body: JSON.stringify({...form, colaboradorId: Number(form.colaboradorId), dataFim: form.dataFim || null}) });
      setAviso("Afastamento registrado."); setForm({colaboradorId:"",tipo:"",dataInicio:new Date().toISOString().slice(0,10),dataFim:"",observacoes:""});
      await carregar();
    } catch (e) { setErro(e.message); }
    finally { setSalvando(false); }
  }

  async function encerrar(item) {
    if (!window.confirm(`Confirma o encerramento do afastamento de ${item.colaboradorNome}?`)) return;
    setErro(""); setAviso("");
    try { await requisicaoAfastamentos(`/${item.id}/encerrar`, {method:"PATCH"}); setAviso("Afastamento encerrado."); await carregar(); }
    catch (e) { setErro(e.message); }
  }

  const termoAfastado = buscaAfastado.trim().toLocaleLowerCase("pt-BR");
  const afastamentosFiltrados = afastamentos.filter(a => !termoAfastado || [a.colaboradorNome,a.cargo,a.tipo,a.regime].some(v => String(v || "").toLocaleLowerCase("pt-BR").includes(termoAfastado)));
  const paginaAfastamentos = usePagination(afastamentosFiltrados, `${historico}-${buscaAfastado}`);
  const selecionado = colaboradores.find(c => String(c.id) === String(form.colaboradorId));
  return <div className="leave-module">
    <div className="leave-heading"><div><h3>Controle de afastamentos</h3><p>Motivos conforme o regime de vínculo do colaborador.</p></div><button className="collab-button secondary" onClick={carregar}>Atualizar lista</button></div>
    {erro && <div className="collab-alert error"><AlertCircle size={16}/><span>{erro}</span><button onClick={() => setErro("")}><X size={14}/></button></div>}
    {aviso && <div className="collab-alert success"><Check size={16}/><span>{aviso}</span><button onClick={() => setAviso("")}><X size={14}/></button></div>}
    <form className="leave-form" onSubmit={salvar}>
      <div className="leave-form-title"><strong>Registrar novo afastamento</strong><span>O fim previsto é opcional. Sem data final, o registro permanece até encerramento manual.</span></div>
      <label>Colaborador<select required value={form.colaboradorId} onChange={e => setForm({...form,colaboradorId:e.target.value,tipo:""})}><option value="">Selecione...</option>{colaboradores.map(c=><option key={c.id} value={c.id}>{c.nome} — {c.cargo} ({c.regime})</option>)}</select></label>
      {selecionado && <div className="leave-regime-note">Catálogo aplicado: <strong>{selecionado.regime === "RJU" ? "Servidor estatutário federal — Lei 8.112/1990" : "Empregado público Ebserh — CLT e normas coletivas/internas"}</strong></div>}
      <label>Motivo<select required value={form.tipo} onChange={e=>setForm({...form,tipo:e.target.value})} disabled={!motivos.length}><option value="">Selecione...</option>{motivos.map(m=><option key={m.codigo} value={m.codigo}>{m.descricao}</option>)}</select></label>
      <div className="leave-dates">
        <label>Data de início<input type="date" required value={form.dataInicio} onChange={e=>setForm({...form,dataInicio:e.target.value})}/></label>
        <label>Último dia efetivo do afastamento (opcional)<input type="date" min={form.dataInicio} value={form.dataFim} onChange={e=>setForm({...form,dataFim:e.target.value})}/></label>
      </div>
      <label>Observações {form.tipo === "OUTROS" ? "(obrigatório para Outros)" : "(opcional)"}<textarea rows="2" value={form.observacoes} onChange={e=>setForm({...form,observacoes:e.target.value})} placeholder="Informações complementares ou descrição do motivo"/></label>
      <div className="leave-form-actions"><button className="collab-button primary" disabled={salvando || !form.colaboradorId}>{salvando ? "Salvando..." : "Registrar afastamento"}</button></div>
    </form>
    <div className="leave-list-panel">
      <div className="leave-list-heading"><div><strong>{historico ? "Histórico de afastamentos" : "Colaboradores atualmente afastados"}</strong><span>{historico ? "Registros encerrados, finalizados ou agendados" : "A data final é considerada o último dia efetivo; o retorno ocorre no dia seguinte."}</span></div><div className="leave-list-controls"><div className="collab-filter"><select value={historico ? "historico" : "atuais"} onChange={e=>setHistorico(e.target.value==="historico")}><option value="atuais">Afastados atualmente</option><option value="historico">Histórico</option></select><ChevronDown size={15}/></div><label className="collab-search leave-search"><Search size={15}/><input value={buscaAfastado} onChange={e=>setBuscaAfastado(e.target.value)} placeholder="Pesquisar colaborador, cargo ou motivo"/></label></div></div>
      <div className="collab-table-wrap"><table className="collab-table leave-table"><thead><tr><th>Colaborador</th><th>Regime</th><th>Motivo</th><th>Início</th><th>Último dia</th><th>Situação</th><th>Ação</th></tr></thead>
      <tbody>{carregando ? <tr><td colSpan="7" className="collab-empty">Carregando afastamentos...</td></tr> : afastamentosFiltrados.length===0 ? <tr><td colSpan="7" className="collab-empty">{historico ? "Nenhum registro no histórico." : "Nenhum colaborador afastado nesta data."}</td></tr> : paginaAfastamentos.items.map(a=><tr key={a.id}><td><strong>{a.colaboradorNome}</strong><small className="leave-cargo">{a.cargo}</small></td><td><span className="leave-regime">{a.regime}</span></td><td>{a.tipo}</td><td>{dataPt(a.dataInicio)}</td><td>{dataPt(a.dataFim)}</td><td><span className={a.ativo && a.vigente ? "collab-status inactive" : "collab-status active"}>{a.ativo && a.vigente ? "Afastado" : a.ativo && a.dataInicio > new Date().toISOString().slice(0,10) ? "Agendado" : "Encerrado"}</span></td><td>{!historico && <button className="collab-button secondary leave-end-button" onClick={()=>encerrar(a)}>Encerrar</button>}</td></tr>)}</tbody></table></div>
      <Pagination page={paginaAfastamentos.page} total={afastamentosFiltrados.length} pageCount={paginaAfastamentos.pageCount} onPageChange={paginaAfastamentos.setPage}/>
    </div>
    <p className="leave-legal-note">Os motivos são referências de classificação administrativa. A concessão, documentação, prazo e efeitos funcionais devem seguir a legislação, o ACT vigente e as normas internas aplicáveis. A lista de afastados considera o último dia informado como dia integral de afastamento.</p>
  </div>;
}

async function requisicao(path, options = {}) {
  const response = await apiFetch(`${API}/api/colaboradores${path}`, options);
  if (response.status === 204) return null;
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.erro || data.message || "Não foi possível concluir a operação.");
  return data;
}

function baixarCsv(registros) {
  const celula = (v) => `"${String(v ?? "").replaceAll('"', '""')}"`;
  const linhas = [["Nome", "Matrícula", "Cargo efetivo", "Especialização/Unidade", "Ativo"], ...registros.map(c => [c.nome, c.matricula, c.cargo, c.especialidade || c.unidade || "", c.ativo ? "Sim" : "Não"])];
  const csv = "\uFEFF" + linhas.map(l => l.map(celula).join(";")).join("\r\n");
  const url = URL.createObjectURL(new Blob([csv], { type: "text/csv;charset=utf-8" }));
  const a = document.createElement("a");
  a.href = url; a.download = "colaboradores.csv"; a.click(); URL.revokeObjectURL(url);
}

export default function CollaboratorsPage() {
  const [registros, setRegistros] = useState([]);
  const [filtro, setFiltro] = useState("ativos");
  const [busca, setBusca] = useState("");
  const [carregando, setCarregando] = useState(true);
  const [erro, setErro] = useState("");
  const [aviso, setAviso] = useState("");
  const [modal, setModal] = useState(false);
  const [editando, setEditando] = useState(null);
  const [form, setForm] = useState(vazio);
  const [salvando, setSalvando] = useState(false);
  const [arquivo, setArquivo] = useState(null);
  const [abas, setAbas] = useState([]);
  const [abaSelecionada, setAbaSelecionada] = useState("0");
  const [analise, setAnalise] = useState(null);
  const [importando, setImportando] = useState(false);
  const [selecionadosAmbiguos, setSelecionadosAmbiguos] = useState({});
  const [correcoesAmbiguos, setCorrecoesAmbiguos] = useState({});
  const [correcoesPendentes, setCorrecoesPendentes] = useState({});
  const [areaSelecionada, setAreaSelecionada] = useState("UCM");
  const [especialidadeSelecionada, setEspecialidadeSelecionada] = useState("Clínica Médica");
  const [confirmacaoExclusao, setConfirmacaoExclusao] = useState(null);
  const [excluindo, setExcluindo] = useState(false);
  const [abaInterna, setAbaInterna] = useState("colaboradores");
  const paginaColaboradores = usePagination(filtrados, `${filtro}-${busca}-${areaSelecionada}-${especialidadeSelecionada}`);
  const fileRef = useRef(null);

  async function carregar() {
    setCarregando(true); setErro("");
    try {
      const data = await requisicao(`?ativos=${filtro === "ativos"}`);
      setRegistros(data);
    } catch (e) { setErro(e.message); }
    finally { setCarregando(false); }
  }
  useEffect(() => { carregar(); }, [filtro]);

  const filtrados = useMemo(() => {
    const termo = busca.trim().toLocaleLowerCase("pt-BR");
    return registros.filter(c => {
      const correspondeBusca = !termo || [c.nome, c.matricula, c.cargo, c.unidade, c.especialidade].some(v => String(v ?? "").toLocaleLowerCase("pt-BR").includes(termo));
      const correspondeArea = areaSelecionada === "Médicos" ? Boolean(c.especialidade) && (!especialidadeSelecionada || c.especialidade === especialidadeSelecionada)
        : areaSelecionada === "Sem classificação" ? !c.unidade && !c.especialidade
        : c.unidade === areaSelecionada;
      return correspondeBusca && correspondeArea;
    });
  }, [registros, busca, areaSelecionada, especialidadeSelecionada]);

  function abrirNovo() { setEditando(null); setForm(vazio); setModal(true); }
  function abrirEdicao(c) { setEditando(c); setForm({ nome: c.nome, matricula: c.matricula || "", cargo: c.cargo || "", unidade: c.unidade || "", especialidade: c.especialidade || "" }); setModal(true); }
  async function salvar(e) {
    e.preventDefault(); setSalvando(true); setErro(""); setAviso("");
    try {
      await requisicao(editando ? `/${editando.id}` : "", {
        method: editando ? "PUT" : "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(form),
      });
      setModal(false); setAviso(editando ? "Colaborador atualizado." : "Colaborador cadastrado.");
      await carregar();
    } catch (e) { setErro(e.message); }
    finally { setSalvando(false); }
  }
  async function alterarStatus(c) {
    const ativo = !c.ativo;
    if (!window.confirm(`${ativo ? "Reativar" : "Inativar"} ${c.nome}?`)) return;
    setErro(""); setAviso("");
    try {
      await requisicao(`/${c.id}/status?ativo=${ativo}`, { method: "PATCH" });
      setAviso(ativo ? "Colaborador reativado." : "Colaborador inativado.");
      await carregar();
    } catch (e) { setErro(e.message); }
  }
  async function excluirColaborador() {
    if (!confirmacaoExclusao) return;
    setExcluindo(true); setErro(""); setAviso("");
    try {
      await requisicao(`/${confirmacaoExclusao.id}`, { method: "DELETE" });
      setAviso("Colaborador excluído definitivamente.");
      setConfirmacaoExclusao(null);
      await carregar();
    } catch (e) { setErro(e.message); }
    finally { setExcluindo(false); }
  }

  async function selecionarArquivo(file) {
    setArquivo(file || null); setAnalise(null); setSelecionadosAmbiguos({}); setCorrecoesAmbiguos({}); setCorrecoesPendentes({}); setAbas([]); setAbaSelecionada("0");
    if (!file) return;
    const nome = file.name.toLocaleLowerCase("pt-BR");
    if (nome.endsWith(".xls") || nome.endsWith(".xlsx")) {
      const body = new FormData(); body.append("arquivo", file);
      try { setAbas(await requisicao("/importacao/abas", { method: "POST", body })); }
      catch (e) { setErro(e.message); }
    }
  }
  async function analisarArquivo() {
    if (!arquivo) { setErro("Selecione um arquivo CSV, XLS ou XLSX."); return; }
    const body = new FormData(); body.append("arquivo", arquivo);
    setErro(""); setAviso(""); setAnalise(null);
    try {
      const data = await requisicao(`/importacao/analisar?aba=${abaSelecionada}`, { method: "POST", body });
      setAnalise(data); setCorrecoesAmbiguos({}); setCorrecoesPendentes({});
    } catch (e) { setErro(e.message); }
  }
  async function confirmarImportacao() {
    const escolhidos = Object.entries(selecionadosAmbiguos).flatMap(([chave,l]) => {
      if (!l) return [];
      if (!l.problema) return [l];
      const valor = correcoesAmbiguos[chave];
      if (!valor) return [];
      return [{ ...l, unidade: ehMedico(l.cargo) ? null : valor, especialidade: ehMedico(l.cargo) ? valor : null, problema: null }];
    });
    const corrigidos = (analise?.pendentes || []).flatMap((l, i) => {
      const valor = correcoesPendentes[i];
      if (!valor || valor === "DESCARTAR") return [];
      return [{ ...l, unidade: ehMedico(l.cargo) ? null : valor, especialidade: ehMedico(l.cargo) ? valor : null, problema: null }];
    });
    const registros = [...(analise?.importaveis || []), ...escolhidos, ...corrigidos];
    if (!registros.length) return;
    setImportando(true); setErro(""); setAviso("");
    try {
      const data = await requisicao("/importacao/confirmar", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ registros }),
      });
      setAviso(`Importação concluída: ${data.inseridos} inseridos e ${data.atualizados} atualizados.`);
      setAnalise(null); setSelecionadosAmbiguos({}); setCorrecoesAmbiguos({}); setCorrecoesPendentes({}); setArquivo(null); setAbas([]); if (fileRef.current) fileRef.current.value = "";
      await carregar();
    } catch (e) { setErro(e.message); }
    finally { setImportando(false); }
  }

  return <section className="collab-page">
    <div className="collab-heading">
      <div><h2>{abaInterna === "afastamentos" ? "Afastamentos dos colaboradores" : "Cadastro de colaboradores"}</h2><p>{abaInterna === "afastamentos" ? "Registre e acompanhe os períodos de afastamento." : "Gerencie os registros e mantenha o histórico de participação."}</p></div>
      {abaInterna === "colaboradores" && <div className="collab-actions">
        <button className="collab-button secondary" onClick={() => baixarCsv(registros)} disabled={!registros.length}><FileSpreadsheet size={16}/> Exportar CSV</button>
        <button className="collab-button primary" onClick={abrirNovo}><Plus size={17}/> Novo colaborador</button>
      </div>}
    </div>

    {erro && <div className="collab-alert error"><AlertCircle size={17}/><span>{erro}</span><button onClick={() => setErro("")} aria-label="Fechar"><X size={15}/></button></div>}
    {aviso && <div className="collab-alert success"><Check size={17}/><span>{aviso}</span><button onClick={() => setAviso("")} aria-label="Fechar"><X size={15}/></button></div>}

    <div className="collab-subtabs"><button className={abaInterna === "colaboradores" ? "active" : ""} onClick={() => setAbaInterna("colaboradores")}>Colaboradores</button><button className={abaInterna === "afastamentos" ? "active" : ""} onClick={() => setAbaInterna("afastamentos")}>Afastamentos</button></div>
    {abaInterna === "afastamentos" ? <AfastamentosTab /> : <>
    <div className="collab-area-tabs">
      {["UCM", "Infectologia", "CREDESH", "Médicos", "Sem classificação"].map(area => <button key={area} className={areaSelecionada === area ? "active" : ""} onClick={() => {setAreaSelecionada(area); setEspecialidadeSelecionada("Clínica Médica");}}>{area}</button>)}
    </div>
    {areaSelecionada === "Médicos" && <div className="collab-specialty-tabs">{ESPECIALIDADES.map(esp => <button key={esp} className={especialidadeSelecionada === esp ? "active" : ""} onClick={() => setEspecialidadeSelecionada(esp)}>{esp}</button>)}</div>}
    <div className="collab-summary">
      <div className="collab-summary-icon"><Users size={20}/></div>
      <div><strong>{filtrados.length}</strong><span>{areaSelecionada === "Médicos" ? `médicos · ${especialidadeSelecionada}` : areaSelecionada === "Sem classificação" ? "sem classificação" : `registros · ${areaSelecionada}`}</span></div>
      <span className="collab-summary-note">Dados carregados da API</span>
    </div>

    <div className="collab-panel">
      <div className="collab-toolbar">
        <div className="collab-search"><Search size={17}/><input value={busca} onChange={e => setBusca(e.target.value)} placeholder="Buscar por nome, matrícula ou cargo"/></div>
        <div className="collab-filter">
          <select value={filtro} onChange={e => setFiltro(e.target.value)} aria-label="Filtrar situação">
            <option value="ativos">Somente ativos</option><option value="todos">Todos os colaboradores</option>
          </select><ChevronDown size={15}/>
        </div>
        <button className="collab-icon-button" onClick={carregar} title="Atualizar lista"><RefreshCw size={16}/></button>
      </div>
      <div className="collab-table-wrap">
        <table className="collab-table">
          <thead><tr><th>Colaborador</th><th>Matrícula</th><th>Cargo efetivo</th><th>Situação</th><th className="actions-col">Ações</th></tr></thead>
          <tbody>
            {carregando ? <tr><td colSpan="5" className="collab-empty">Carregando colaboradores...</td></tr>
            : filtrados.length === 0 ? <tr><td colSpan="5" className="collab-empty">Nenhum colaborador encontrado.</td></tr>
            : paginaColaboradores.items.map(c => <tr key={c.id}>
              <td><div className="collab-person"><span className="collab-avatar"><UserRound size={16}/></span><strong>{c.nome}</strong></div></td>
              <td>{c.matricula || "—"}</td><td>{c.cargo || "—"}</td>
              <td><span className={`collab-status ${c.ativo ? "active" : "inactive"}`}>{c.ativo ? "Ativo" : "Inativo"}</span></td>
              <td><div className="collab-row-actions">
                <button className="collab-icon-button" onClick={() => abrirEdicao(c)} title="Editar"><Edit2 size={15}/></button>
                <button className="collab-icon-button" onClick={() => alterarStatus(c)} title={c.ativo ? "Inativar" : "Reativar"}>{c.ativo ? <ToggleRight size={18}/> : <ToggleLeft size={18}/>}</button>
                <button className="collab-icon-button danger" onClick={() => setConfirmacaoExclusao(c)} title="Excluir definitivamente"><Trash2 size={15}/></button>
              </div></td>
            </tr>)}
          </tbody>
        </table>
      </div>
      <div className="collab-table-footer"><span>Exibindo ${paginaColaboradores.items.length} de ${filtrados.length} registros filtrados</span><span>Inativar preserva o histórico</span></div>
      <Pagination page={paginaColaboradores.page} total={filtrados.length} pageCount={paginaColaboradores.pageCount} onPageChange={paginaColaboradores.setPage}/>
    </div>

    <div className="collab-panel import-panel">
      <div className="import-heading"><div className="import-icon"><Upload size={19}/></div><div><h3>Importar colaboradores</h3><p>Envie uma planilha para analisar os registros antes de gravar.</p></div></div>
      <div className="import-controls">
        <input ref={fileRef} type="file" accept=".csv,.xls,.xlsx" onChange={e => selecionarArquivo(e.target.files?.[0] || null)}/>
        {abas.length > 1 && <label className="import-sheet-select">Aba da planilha<select value={abaSelecionada} onChange={e => setAbaSelecionada(e.target.value)}>{abas.map((nome, i) => <option key={`${nome}-${i}`} value={i}>{nome}</option>)}</select></label>}
        <button className="collab-button secondary" onClick={analisarArquivo} disabled={!arquivo}><FileSpreadsheet size={16}/> Analisar arquivo</button>
      </div>
      <p className="import-hint">Formatos aceitos: CSV, XLS e XLSX. Cabeçalhos: Nome, Matrícula, Cargo Efetivo e Especialização/Unidade. A análise não altera o banco.</p>
      {analise && <div className="import-review">
        <div className="review-stats">
          <div><strong>{analise.importaveis?.length || 0}</strong><span>Importáveis</span></div>
          <div><strong>{analise.excluidosRju?.length || 0}</strong><span>Excluídos por RJU</span></div>
          <div><strong>{analise.ambiguos?.length || 0}</strong><span>Duplicidades</span></div>
          <div><strong>{analise.pendentes?.length || 0}</strong><span>Classificação pendente</span></div>
        </div>
        {analise.importaveis?.length > 0 && <details className="review-details"><summary>Conferir registros que serão importados</summary><ul className="review-list">{analise.importaveis.map((l, i) => <li key={i}><strong>{l.nome}</strong><span>{l.matricula || "Sem matrícula"} · {l.cargo}</span><button type="button" className="remove-import-item" onClick={() => setAnalise(prev => ({...prev, importaveis: prev.importaveis.filter((_, index) => index !== i)}))}>Remover</button></li>)}</ul></details>}
        {analise.ambiguos?.length > 0 && <div className="review-details">
          <strong className="review-section-title">Duplicidades — escolha um registro por nome</strong>
          <p className="review-help">Selecione qual versão deverá entrar na lista de importação. Se não selecionar, nenhuma versão desse nome será importada.</p>
          {[...new Map(analise.ambiguos.map(l => [l.chave, analise.ambiguos.filter(x => x.chave === l.chave)])).values()].map((grupo, i) => <div className="duplicate-group" key={grupo[0].chave || i}>
            <strong>{grupo[0].nome}</strong>
            {grupo.map((l, j) => <div className="duplicate-candidate" key={j}>
              <label className="duplicate-option">
                <input type="radio" name={`duplicado-${i}`} checked={selecionadosAmbiguos[grupo[0].chave] === l}
                  onChange={() => setSelecionadosAmbiguos(prev => ({...prev, [grupo[0].chave]: l}))}/>
                <span>{l.matricula || "Sem matrícula"} · {l.cargo}</span>
              </label>
              {l.problema && selecionadosAmbiguos[grupo[0].chave] === l && <label className="pending-classification">Classificação para este registro
                <select value={correcoesAmbiguos[grupo[0].chave] || ""} onChange={e => setCorrecoesAmbiguos(prev => ({...prev,[grupo[0].chave]:e.target.value}))}>
                  <option value="">Selecione...</option>{(ehMedico(l.cargo) ? ESPECIALIDADES : UNIDADES).map(op=><option key={op} value={op}>{op}</option>)}
                </select>
              </label>}
            </div>)}
          </div>)}
        </div>}
        {analise.pendentes?.length > 0 && <div className="review-details">
          <strong className="review-section-title">Classificação pendente — corrija ou descarte cada registro</strong>
          <p className="review-help">A categoria depende do cargo efetivo. Registros não corrigidos serão descartados; os demais poderão ser importados normalmente.</p>
          {analise.pendentes.map((l, i) => <div className="duplicate-group" key={i}>
            <strong>{l.nome}</strong><span>{l.matricula || "Sem matrícula"} · {l.cargo}</span><small>{l.problema}</small>
            <label className="pending-classification">{ehMedico(l.cargo) ? "Especialidade médica" : "Unidade"}
              <select value={correcoesPendentes[i] || ""} onChange={e => setCorrecoesPendentes(prev => ({...prev,[i]:e.target.value}))}>
                <option value="">Selecione para corrigir...</option>
                {(ehMedico(l.cargo) ? ESPECIALIDADES : UNIDADES).map(op => <option key={op} value={op}>{op}</option>)}
              </select>
            </label>
            <button type="button" className="remove-import-item" onClick={() => setCorrecoesPendentes(prev => ({...prev,[i]:prev[i] === "DESCARTAR" ? "" : "DESCARTAR"}))}>{correcoesPendentes[i] === "DESCARTAR" ? "Restaurar registro" : "Descartar registro"}</button>
          </div>)}
        </div>}
        {analise.excluidosRju?.length > 0 && <details className="review-details"><summary>Ver {analise.excluidosRju.length} registros excluídos por RJU</summary><ul className="review-list">{analise.excluidosRju.map((l, i) => <li key={i}><strong>{l.nome}</strong><span>{l.matricula || "Sem matrícula"} · {l.cargo}</span></li>)}</ul></details>}
        <div className="review-actions"><button className="collab-button secondary" onClick={() => {setAnalise(null); setSelecionadosAmbiguos({}); setCorrecoesAmbiguos({}); setCorrecoesPendentes({});}}>Cancelar análise</button><button className="collab-button primary" onClick={confirmarImportacao} disabled={(!(analise.importaveis?.length) && !Object.entries(selecionadosAmbiguos).some(([k,l]) => l && (!l.problema || correcoesAmbiguos[k])) && !Object.values(correcoesPendentes).some(v => v && v !== "DESCARTAR")) || importando}>{importando ? "Importando..." : `Confirmar ${(analise.importaveis?.length || 0) + Object.entries(selecionadosAmbiguos).filter(([k,l]) => l && (!l.problema || correcoesAmbiguos[k])).length + Object.values(correcoesPendentes).filter(v => v && v !== "DESCARTAR").length} registros`}</button></div>
      </div>}
    </div>

    </>}
    {confirmacaoExclusao && <div className="collab-modal-backdrop" role="presentation" onMouseDown={e => {if(e.target === e.currentTarget && !excluindo) setConfirmacaoExclusao(null);}}>
      <div className="collab-modal confirm-delete-modal" role="dialog" aria-modal="true" aria-labelledby="delete-title">
        <div className="modal-heading"><div><h3 id="delete-title">Confirmar exclusão definitiva</h3><p>Esta ação removerá o cadastro do banco de dados.</p></div><button type="button" className="collab-icon-button" onClick={() => setConfirmacaoExclusao(null)} disabled={excluindo} aria-label="Fechar"><X size={18}/></button></div>
        <p>Tem certeza de que deseja excluir <strong>{confirmacaoExclusao.nome}</strong> definitivamente? Essa ação não poderá ser desfeita.</p>
        <p className="delete-warning">Se houver afastamentos, treinamentos, presenças ou outros registros vinculados, o sistema bloqueará a exclusão para preservar o histórico. Nesse caso, utilize a opção de inativar.</p>
        <div className="modal-actions"><button type="button" className="collab-button secondary" onClick={() => setConfirmacaoExclusao(null)} disabled={excluindo}>Cancelar</button><button type="button" className="collab-button danger-button" onClick={excluirColaborador} disabled={excluindo}>{excluindo ? "Excluindo..." : "Confirmar exclusão"}</button></div>
      </div>
    </div>}
    {modal && <div className="collab-modal-backdrop" role="presentation" onMouseDown={e => {if(e.target === e.currentTarget) setModal(false);}}>
      <form className="collab-modal" onSubmit={salvar}>
        <div className="modal-heading"><div><h3>{editando ? "Editar colaborador" : "Novo colaborador"}</h3><p>Preencha os dados cadastrais.</p></div><button type="button" className="collab-icon-button" onClick={() => setModal(false)} aria-label="Fechar"><X size={18}/></button></div>
        <label>Nome completo<input required autoFocus value={form.nome} onChange={e => setForm({...form,nome:e.target.value})} maxLength="250"/></label>
        <label>Matrícula<input value={form.matricula} onChange={e => setForm({...form,matricula:e.target.value})} maxLength="80"/></label>
        <label>Cargo efetivo<input required value={form.cargo} onChange={e => setForm({...form,cargo:e.target.value,unidade:"",especialidade:""})} maxLength="180"/></label>
        <label>{ehMedico(form.cargo) ? "Especialidade médica" : "Unidade"}<select required value={ehMedico(form.cargo) ? form.especialidade : form.unidade} onChange={e => setForm({...form,unidade:ehMedico(form.cargo) ? "" : e.target.value,especialidade:ehMedico(form.cargo) ? e.target.value : ""})}><option value="">Selecione...</option>{(ehMedico(form.cargo) ? ESPECIALIDADES : UNIDADES).map(op=><option key={op} value={op}>{op}</option>)}</select></label>
        <div className="modal-actions"><button type="button" className="collab-button secondary" onClick={() => setModal(false)}>Cancelar</button><button className="collab-button primary" disabled={salvando}>{salvando ? "Salvando..." : "Salvar colaborador"}</button></div>
      </form>
    </div>}
  </section>;
}
