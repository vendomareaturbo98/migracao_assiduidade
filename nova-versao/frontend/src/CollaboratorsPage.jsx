import { useEffect, useMemo, useRef, useState } from "react";
import { AlertCircle, Check, ChevronDown, Edit2, FileSpreadsheet, Plus, RefreshCw, Search, ToggleLeft, ToggleRight, Trash2, Upload, UserRound, Users, X } from "lucide-react";
import "./CollaboratorsPage.css";

const API = import.meta.env.VITE_API_URL || "";
const vazio = { nome: "", matricula: "", cargo: "" };

async function requisicao(path, options = {}) {
  const response = await fetch(`${API}/api/colaboradores${path}`, options);
  if (response.status === 204) return null;
  const data = await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data.erro || data.message || "Não foi possível concluir a operação.");
  return data;
}

function baixarCsv(registros) {
  const celula = (v) => `"${String(v ?? "").replaceAll('"', '""')}"`;
  const linhas = [["Nome", "Matrícula", "Cargo", "Ativo"], ...registros.map(c => [c.nome, c.matricula, c.cargo, c.ativo ? "Sim" : "Não"])];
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
  const [confirmacaoExclusao, setConfirmacaoExclusao] = useState(null);
  const [excluindo, setExcluindo] = useState(false);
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
    if (!termo) return registros;
    return registros.filter(c => [c.nome, c.matricula, c.cargo].some(v => String(v ?? "").toLocaleLowerCase("pt-BR").includes(termo)));
  }, [registros, busca]);

  function abrirNovo() { setEditando(null); setForm(vazio); setModal(true); }
  function abrirEdicao(c) { setEditando(c); setForm({ nome: c.nome, matricula: c.matricula || "", cargo: c.cargo || "" }); setModal(true); }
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
    setArquivo(file || null); setAnalise(null); setAbas([]); setAbaSelecionada("0");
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
      setAnalise(data);
    } catch (e) { setErro(e.message); }
  }
  async function confirmarImportacao() {
    const escolhidos = Object.values(selecionadosAmbiguos).filter(Boolean);
    const registros = [...(analise?.importaveis || []), ...escolhidos];
    if (!registros.length) return;
    setImportando(true); setErro(""); setAviso("");
    try {
      const data = await requisicao("/importacao/confirmar", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ registros }),
      });
      setAviso(`Importação concluída: ${data.inseridos} inseridos e ${data.atualizados} atualizados.`);
      setAnalise(null); setSelecionadosAmbiguos({}); setArquivo(null); setAbas([]); if (fileRef.current) fileRef.current.value = "";
      await carregar();
    } catch (e) { setErro(e.message); }
    finally { setImportando(false); }
  }

  return <section className="collab-page">
    <div className="collab-heading">
      <div><h2>Cadastro de colaboradores</h2><p>Gerencie os registros e mantenha o histórico de participação.</p></div>
      <div className="collab-actions">
        <button className="collab-button secondary" onClick={() => baixarCsv(registros)} disabled={!registros.length}><FileSpreadsheet size={16}/> Exportar CSV</button>
        <button className="collab-button primary" onClick={abrirNovo}><Plus size={17}/> Novo colaborador</button>
      </div>
    </div>

    {erro && <div className="collab-alert error"><AlertCircle size={17}/><span>{erro}</span><button onClick={() => setErro("")} aria-label="Fechar"><X size={15}/></button></div>}
    {aviso && <div className="collab-alert success"><Check size={17}/><span>{aviso}</span><button onClick={() => setAviso("")} aria-label="Fechar"><X size={15}/></button></div>}

    <div className="collab-summary">
      <div className="collab-summary-icon"><Users size={20}/></div>
      <div><strong>{registros.length}</strong><span>{filtro === "ativos" ? "colaboradores ativos" : "colaboradores encontrados"}</span></div>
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
            : filtrados.map(c => <tr key={c.id}>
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
      <div className="collab-table-footer"><span>Exibindo {filtrados.length} de {registros.length} registros</span><span>Inativar preserva o histórico</span></div>
    </div>

    <div className="collab-panel import-panel">
      <div className="import-heading"><div className="import-icon"><Upload size={19}/></div><div><h3>Importar colaboradores</h3><p>Envie uma planilha para analisar os registros antes de gravar.</p></div></div>
      <div className="import-controls">
        <input ref={fileRef} type="file" accept=".csv,.xls,.xlsx" onChange={e => selecionarArquivo(e.target.files?.[0] || null)}/>
        {abas.length > 1 && <label className="import-sheet-select">Aba da planilha<select value={abaSelecionada} onChange={e => setAbaSelecionada(e.target.value)}>{abas.map((nome, i) => <option key={`${nome}-${i}`} value={i}>{nome}</option>)}</select></label>}
        <button className="collab-button secondary" onClick={analisarArquivo} disabled={!arquivo}><FileSpreadsheet size={16}/> Analisar arquivo</button>
      </div>
      <p className="import-hint">Formatos aceitos: CSV, XLS e XLSX. Cabeçalhos: Nome, Matrícula e Cargo Efetivo. A análise não altera o banco.</p>
      {analise && <div className="import-review">
        <div className="review-stats">
          <div><strong>{analise.importaveis?.length || 0}</strong><span>Importáveis</span></div>
          <div><strong>{analise.excluidosRju?.length || 0}</strong><span>Excluídos por RJU</span></div>
          <div><strong>{analise.ambiguos?.length || 0}</strong><span>Ambíguos</span></div>
        </div>
        {analise.importaveis?.length > 0 && <details className="review-details"><summary>Conferir registros que serão importados</summary><ul className="review-list">{analise.importaveis.map((l, i) => <li key={i}><strong>{l.nome}</strong><span>{l.matricula || "Sem matrícula"} · {l.cargo}</span><button type="button" className="remove-import-item" onClick={() => setAnalise(prev => ({...prev, importaveis: prev.importaveis.filter((_, index) => index !== i)}))}>Remover</button></li>)}</ul></details>}
        {analise.ambiguos?.length > 0 && <div className="review-details">
          <strong className="review-section-title">Duplicidades — escolha um registro por nome</strong>
          <p className="review-help">Selecione qual versão deverá entrar na lista de importação. Se não selecionar, nenhuma versão desse nome será importada.</p>
          {[...new Map(analise.ambiguos.map(l => [l.chave, analise.ambiguos.filter(x => x.chave === l.chave)])).values()].map((grupo, i) => <div className="duplicate-group" key={grupo[0].chave || i}>
            <strong>{grupo[0].nome}</strong>
            {grupo.map((l, j) => <label className="duplicate-option" key={j}>
              <input type="radio" name={`duplicado-${i}`} checked={selecionadosAmbiguos[grupo[0].chave]?.matricula === l.matricula && selecionadosAmbiguos[grupo[0].chave]?.cargo === l.cargo}
                onChange={() => setSelecionadosAmbiguos(prev => ({...prev, [grupo[0].chave]: l}))}/>
              <span>{l.matricula || "Sem matrícula"} · {l.cargo}</span>
            </label>)}
          </div>)}
        </div>}
        {analise.excluidosRju?.length > 0 && <details className="review-details"><summary>Ver {analise.excluidosRju.length} registros excluídos por RJU</summary><ul className="review-list">{analise.excluidosRju.map((l, i) => <li key={i}><strong>{l.nome}</strong><span>{l.matricula || "Sem matrícula"} · {l.cargo}</span></li>)}</ul></details>}
        <div className="review-actions"><button className="collab-button secondary" onClick={() => {setAnalise(null); setSelecionadosAmbiguos({});}}>Cancelar análise</button><button className="collab-button primary" onClick={confirmarImportacao} disabled={(!(analise.importaveis?.length) && !Object.values(selecionadosAmbiguos).some(Boolean)) || importando}>{importando ? "Importando..." : `Confirmar ${(analise.importaveis?.length || 0) + Object.values(selecionadosAmbiguos).filter(Boolean).length} registros`}</button></div>
      </div>}
    </div>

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
        <label>Cargo efetivo<input required value={form.cargo} onChange={e => setForm({...form,cargo:e.target.value})} maxLength="180"/></label>
        <div className="modal-actions"><button type="button" className="collab-button secondary" onClick={() => setModal(false)}>Cancelar</button><button className="collab-button primary" disabled={salvando}>{salvando ? "Salvando..." : "Salvar colaborador"}</button></div>
      </form>
    </div>}
  </section>;
}
