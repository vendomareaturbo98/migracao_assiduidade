import { useEffect, useMemo, useState } from "react";
import { AlertCircle, CalendarDays, Check, Clock3, Edit2, Plus, RefreshCw, Save, X } from "lucide-react";
import "./TrainingPage.css";
import { apiFetch } from "./lib/api.js";
import { usePagination, Pagination } from "./Pagination.jsx";

const API = import.meta.env.VITE_API_URL || "";
const TODOS = "Todos os colaboradores ativos";
const SELECAO = "Selecionar por cargo e/ou colaborador";
const SITUACOES = ["Agendado", "Realizado", "Cancelado", "Remarcado"];
const hoje = () => new Date().toLocaleDateString("en-CA");

const vazio = () => ({
  titulo: "",
  data: hoje(),
  dataDia2: "",
  horaInicio: "08:00",
  horaFim: "09:00",
  cargaHoraria: "1",
  publico: TODOS,
  situacao: "Agendado",
  observacoes: "",
  colaboradorIds: [],
});

async function api(path, options = {}) {
  const response = await apiFetch(`${API}/api${path}`, options);
  const data = response.status === 204 ? null : await response.json().catch(() => ({}));
  if (!response.ok) throw new Error(data?.erro || data?.message || "Não foi possível concluir a operação.");
  return data;
}

function dataPt(value) {
  return value ? new Date(`${value}T12:00:00`).toLocaleDateString("pt-BR") : "—";
}

export default function TrainingPage() {
  const [treinamentos, setTreinamentos] = useState([]);
  const [colaboradores, setColaboradores] = useState([]);
  const [form, setForm] = useState(vazio);
  const [editando, setEditando] = useState(null);
  const [filtroCargo, setFiltroCargo] = useState("");
  const [busca, setBusca] = useState("");
  const [carregando, setCarregando] = useState(true);
  const [salvando, setSalvando] = useState(false);
  const [erro, setErro] = useState("");
  const [aviso, setAviso] = useState("");
  const [gerandoAnexo, setGerandoAnexo] = useState(null);

  async function carregar() {
    setCarregando(true);
    setErro("");
    try {
      const [lista, pessoasElegiveis] = await Promise.all([
        api("/treinamentos"),
        api("/afastamentos/colaboradores"),
      ]);
      setTreinamentos(lista);
      // O endpoint considera somente afastamentos vigentes. Registros no histórico
      // não impedem o colaborador de participar de novos treinamentos.
      setColaboradores(pessoasElegiveis);
    } catch (e) {
      setErro(e.message);
    } finally {
      setCarregando(false);
    }
  }

  useEffect(() => { carregar(); }, []);

  const cargos = useMemo(
    () => [...new Set(colaboradores.map(c => c.cargo?.trim()).filter(Boolean))].sort((a,b) => a.localeCompare(b, "pt-BR")),
    [colaboradores],
  );

  const filtrados = useMemo(() => {
    const termo = busca.trim().toLocaleLowerCase("pt-BR");
    return colaboradores.filter(c =>
      (!filtroCargo || c.cargo === filtroCargo) &&
      (!termo || [c.nome, c.matricula, c.cargo].some(v => String(v || "").toLocaleLowerCase("pt-BR").includes(termo)))
    );
  }, [colaboradores, filtroCargo, busca]);

  const paginaTreinamentos = usePagination(treinamentos, "treinamentos");
  const paginaElegiveis = usePagination(filtrados, `${busca}-${filtroCargo}`);

  function atualizar(campo, valor) {
    setForm(prev => ({ ...prev, [campo]: valor }));
  }

  function iniciarEdicao(item) {
    setEditando(item.id);
    setForm({
      titulo: item.titulo,
      data: item.data,
      dataDia2: item.dataDia2 || "",
      horaInicio: item.horaInicio,
      horaFim: item.horaFim,
      cargaHoraria: String(item.cargaHoraria),
      publico: item.publico,
      situacao: item.situacao,
      observacoes: item.observacoes || "",
      colaboradorIds: item.colaboradorIds || [],
    });
    setFiltroCargo("");
    setBusca("");
    window.scrollTo({ top: 0, behavior: "smooth" });
  }

  function cancelarEdicao() {
    setEditando(null);
    setForm(vazio());
    setFiltroCargo("");
    setBusca("");
  }

  function alternarColaborador(id) {
    setForm(prev => ({
      ...prev,
      colaboradorIds: prev.colaboradorIds.includes(id)
        ? prev.colaboradorIds.filter(x => x !== id)
        : [...prev.colaboradorIds, id],
    }));
  }

  function selecionarVisiveis(marcado) {
    const idsVisiveis = filtrados.map(c => c.id);
    setForm(prev => ({
      ...prev,
      colaboradorIds: marcado
        ? [...new Set([...prev.colaboradorIds, ...idsVisiveis])]
        : prev.colaboradorIds.filter(id => !idsVisiveis.includes(id)),
    }));
  }

  async function salvar(e) {
    e.preventDefault();
    setErro("");
    setAviso("");
    if (form.publico === SELECAO && form.colaboradorIds.length === 0) {
      setErro("Selecione pelo menos um colaborador elegível.");
      return;
    }
    setSalvando(true);
    try {
      const payload = {
        ...form,
        dataDia2: form.dataDia2 || null,
        cargaHoraria: Number(form.cargaHoraria),
        colaboradorIds: form.publico === TODOS ? [] : form.colaboradorIds,
      };
      await api(editando ? `/treinamentos/${editando}` : "/treinamentos", {
        method: editando ? "PUT" : "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      setAviso(editando ? "Treinamento atualizado com sucesso." : "Treinamento cadastrado com sucesso.");
      cancelarEdicao();
      await carregar();
    } catch (e) {
      setErro(e.message);
    } finally {
      setSalvando(false);
    }
  }

  async function alterarSituacao(item, situacao) {
    if (situacao === item.situacao) return;
    setErro("");
    setAviso("");
    try {
      await api(`/treinamentos/${item.id}/situacao`, {
        method: "PATCH",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ situacao }),
      });
      setAviso(`Situação do treinamento alterada para "${situacao}".`);
      await carregar();
    } catch (e) {
      setErro(e.message);
    }
  }

  async function excluirTreinamento(item) {
    const confirma = window.confirm("Confirma excluir o treinamento \"" + item.titulo + "\"? As presenças, elegibilidade e auditorias vinculadas também serão excluídas.");
    if (!confirma) return;
    setErro(""); setAviso("");
    try {
      await api("/treinamentos/" + item.id, { method: "DELETE" });
      setAviso("Treinamento excluído com sucesso.");
      if (editando === item.id) cancelarEdicao();
      await carregar();
    } catch (e) { setErro(e.message); }
  }

  async function gerarAnexo(item) {
    setErro("");
    setAviso("");
    setGerandoAnexo(item.id);
    try {
      const response = await apiFetch(`${API}/api/treinamentos/${item.id}/anexo-0185`);
      if (!response.ok) {
        const texto = await response.text();
        let mensagem = texto;
        try { const dados = JSON.parse(texto); mensagem = dados.message || dados.erro || dados.error || texto; } catch {}
        throw new Error(mensagem || "Não foi possível gerar o ANEXO 0185.");
      }
      const blob = await response.blob();
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `anexo-0185-treinamento-${item.id}.docx`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
      setAviso("ANEXO 0185 gerado e baixado com sucesso.");
    } catch (e) {
      setErro(e.message || "Não foi possível gerar o ANEXO 0185.");
    } finally {
      setGerandoAnexo(null);
    }
  }

  const selecionadosVisiveis = filtrados.length > 0 && filtrados.every(c => form.colaboradorIds.includes(c.id));

  return (
    <section className="training-page">
      <div className="training-heading">
        <div>
          <h2>Gerenciamento de treinamentos</h2>
          <p>Cadastre a programação e defina os colaboradores elegíveis.</p>
        </div>
        <button className="training-button secondary" onClick={carregar} disabled={carregando}>
          <RefreshCw size={15}/> Atualizar
        </button>
      </div>

      {erro && <div className="training-alert error"><AlertCircle size={16}/><span>{erro}</span><button onClick={() => setErro("")}><X size={14}/></button></div>}
      {aviso && <div className="training-alert success"><Check size={16}/><span>{aviso}</span><button onClick={() => setAviso("")}><X size={14}/></button></div>}

      <form className="training-form" onSubmit={salvar}>
        <div className="training-form-heading">
          <div>
            <h3>{editando ? "Editar treinamento" : "Cadastrar novo treinamento"}</h3>
            <p>Os campos com * são obrigatórios.</p>
          </div>
          {editando && <span className="training-edit-tag">Edição do registro #{editando}</span>}
        </div>

        <label className="training-field full">Nome do treinamento *
          <input required maxLength="250" value={form.titulo} onChange={e => atualizar("titulo", e.target.value)} placeholder="Ex.: Segurança do paciente"/>
        </label>

        <div className="training-fields-grid">
          <label className="training-field">Data do 1º dia *
            <input type="date" required value={form.data} onChange={e => atualizar("data", e.target.value)}/>
          </label>
          <label className="training-field">Data do 2º dia (opcional)
            <input type="date" min={form.data} value={form.dataDia2} onChange={e => atualizar("dataDia2", e.target.value)}/>
          </label>
          <label className="training-field">Horário de início *
            <input type="time" required value={form.horaInicio} onChange={e => atualizar("horaInicio", e.target.value)}/>
          </label>
          <label className="training-field">Horário de término *
            <input type="time" required value={form.horaFim} onChange={e => atualizar("horaFim", e.target.value)}/>
          </label>
          <label className="training-field">Carga horária (horas) *
            <input type="number" required min="0.25" step="0.25" value={form.cargaHoraria} onChange={e => atualizar("cargaHoraria", e.target.value)}/>
          </label>
          <label className="training-field">Situação *
            <select value={form.situacao} onChange={e => atualizar("situacao", e.target.value)}>
              {SITUACOES.map(s => <option key={s}>{s}</option>)}
            </select>
          </label>
        </div>

        {form.dataDia2 && <p className="training-hint"><CalendarDays size={14}/> Treinamento em dois dias: a participação será contabilizada uma única vez por colaborador.</p>}

        <div className="training-eligibility">
          <div className="training-field full">
            <label htmlFor="training-public">Critério de elegibilidade *</label>
            <select id="training-public" value={form.publico} onChange={e => atualizar("publico", e.target.value)}>
              <option>{TODOS}</option>
              <option>{SELECAO}</option>
            </select>
          </div>

          {form.publico === TODOS ? (
            <p className="training-hint">Todos os {colaboradores.length} colaboradores ativos serão incluídos automaticamente.</p>
          ) : (
            <>
              <div className="training-selection-toolbar">
                <input value={busca} onChange={e => setBusca(e.target.value)} placeholder="Buscar nome, matrícula ou cargo"/>
                <select value={filtroCargo} onChange={e => setFiltroCargo(e.target.value)}>
                  <option value="">Todos os cargos</option>
                  {cargos.map(c => <option key={c} value={c}>{c}</option>)}
                </select>
              </div>
              <div className="training-selection-summary">
                <span>{form.colaboradorIds.length} selecionado(s)</span>
                <label><input type="checkbox" checked={selecionadosVisiveis} onChange={e => selecionarVisiveis(e.target.checked)}/> Selecionar/remover todos os exibidos</label>
              </div>
              <div className="training-people-list">
                {paginaElegiveis.items.map(c => (
                  <label key={c.id} className="training-person">
                    <input type="checkbox" checked={form.colaboradorIds.includes(c.id)} onChange={() => alternarColaborador(c.id)}/>
                    <span><strong>{c.nome}</strong><small>{c.cargo || "Cargo não informado"} · Matrícula: {c.matricula || "não informada"}</small></span>
                  </label>
                ))}
                {!filtrados.length && <p className="training-empty">Nenhum colaborador encontrado.</p>}
              </div>
              <Pagination page={paginaElegiveis.page} total={filtrados.length} pageCount={paginaElegiveis.pageCount} onPageChange={paginaElegiveis.setPage}/>
            </>
          )}
        </div>

        <label className="training-field full">Observações
          <textarea rows="3" value={form.observacoes} onChange={e => atualizar("observacoes", e.target.value)} placeholder="Informações complementares (opcional)"/>
        </label>

        <div className="training-form-actions">
          {editando && <button type="button" className="training-button secondary" onClick={cancelarEdicao}>Cancelar edição</button>}
          <button className="training-button primary" disabled={salvando}>
            {editando ? <Save size={16}/> : <Plus size={16}/>}
            {salvando ? "Salvando..." : editando ? "Salvar alterações" : "Cadastrar treinamento"}
          </button>
        </div>
      </form>

      <section className="training-list-panel">
        <div className="training-list-heading">
          <div><h3>Treinamentos cadastrados</h3><p>{treinamentos.length} registro(s)</p></div>
        </div>
        <div className="training-table-wrap">
          <table className="training-table">
            <thead><tr><th>Treinamento</th><th>Datas</th><th>Horário</th><th>Elegíveis</th><th>Situação</th><th>Ações</th></tr></thead>
            <tbody>
              {carregando ? <tr><td colSpan="6" className="training-empty">Carregando...</td></tr> :
               treinamentos.length === 0 ? <tr><td colSpan="6" className="training-empty">Nenhum treinamento cadastrado.</td></tr> :
               paginaTreinamentos.items.map(t => (
                <tr key={t.id}>
                  <td><strong>{t.titulo}</strong><small>{t.publico}</small></td>
                  <td>{dataPt(t.data)}{t.dataDia2 && <small>2º dia: {dataPt(t.dataDia2)}</small>}</td>
                  <td><span className="training-time"><Clock3 size={13}/>{t.horaInicio}–{t.horaFim}</span><small>{t.cargaHoraria} h</small></td>
                  <td>{t.totalElegiveis}</td>
                  <td><select className={`training-status status-${t.situacao.toLowerCase()}`} value={t.situacao} onChange={e => alterarSituacao(t, e.target.value)}>{SITUACOES.map(s => <option key={s}>{s}</option>)}</select></td>
                  <td><div className="training-row-actions"><button className="training-button secondary" onClick={() => gerarAnexo(t)} disabled={gerandoAnexo === t.id}>{gerandoAnexo === t.id ? "Gerando..." : "ANEXO 0185"}</button><button className="training-icon-button" title="Editar treinamento" onClick={() => iniciarEdicao(t)}><Edit2 size={15}/></button><button className="training-icon-button danger" title="Excluir treinamento" onClick={() => excluirTreinamento(t)}><X size={15}/></button></div></td>
                </tr>
               ))}
            </tbody>
          </table>
        </div>
        <Pagination page={paginaTreinamentos.page} total={treinamentos.length} pageCount={paginaTreinamentos.pageCount} onPageChange={paginaTreinamentos.setPage}/>
      </section>
    </section>
  );
}
