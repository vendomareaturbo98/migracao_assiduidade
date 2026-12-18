import { useEffect, useMemo, useState } from "react";
import { CheckCircle2, Clock3, RefreshCw, Search, Users, UserPlus, UserMinus } from "lucide-react";
import "./PresencesPage.css";
import { apiFetch } from "./lib/api.js";
import { usePagination, Pagination } from "./Pagination.jsx";

const API = import.meta.env.VITE_API_URL || "";

async function api(path, options = {}) {
  const response = await apiFetch(`${API}/api${path}`, options);
  const data = await response.json().catch(() => ({}));
  if (!response.ok) {
    throw new Error(data?.erro || data?.message || "Não foi possível carregar os dados.");
  }
  return data;
}

function dataPt(value) {
  return value ? new Date(`${value}T12:00:00`).toLocaleDateString("pt-BR") : "—";
}

export default function PresencesPage() {
  const [treinamentos, setTreinamentos] = useState([]);
  const [treinamentoId, setTreinamentoId] = useState("");
  const [lista, setLista] = useState(null);
  const [busca, setBusca] = useState("");
  const [carregando, setCarregando] = useState(true);
  const [alterando, setAlterando] = useState("");
  const [erro, setErro] = useState("");
  const [sucesso, setSucesso] = useState("");
  const [aba, setAba] = useState("lista");
  const [colaboradores, setColaboradores] = useState([]);
  const [buscaNaoElegivel, setBuscaNaoElegivel] = useState("");
  const [selecionadoNaoElegivel, setSelecionadoNaoElegivel] = useState(null);
  const [motivoNaoElegivel, setMotivoNaoElegivel] = useState("");
  const [buscandoColaboradores, setBuscandoColaboradores] = useState(false);
  const [salvandoNaoElegivel, setSalvandoNaoElegivel] = useState(false);

  async function carregarTreinamentos() {
    setCarregando(true);
    setErro("");
    try {
      const dados = await api("/treinamentos");
      setTreinamentos(dados);
      if (treinamentoId && dados.some(t => String(t.id) === String(treinamentoId))) {
        await carregarParticipantes(treinamentoId);
      } else if (dados.length) {
        setTreinamentoId(String(dados[0].id));
        await carregarParticipantes(dados[0].id);
      } else {
        setLista(null);
        setTreinamentoId("");
      }
    } catch (e) {
      setErro(e.message);
    } finally {
      setCarregando(false);
    }
  }

  async function carregarParticipantes(id) {
    if (!id) {
      setLista(null);
      return;
    }
    setErro("");
    try {
      const dados = await api(`/presencas/treinamentos/${id}`);
      setLista(dados);
    } catch (e) {
      setErro(e.message);
      setLista(null);
    }
  }

  useEffect(() => { carregarTreinamentos(); }, []);

  useEffect(() => {
    if (!treinamentoId) return;
    setBuscandoColaboradores(true);
    api("/colaboradores?ativos=false")
      .then(dados => setColaboradores((dados || []).filter(c => c.ativo)))
      .catch(e => setErro(e.message))
      .finally(() => setBuscandoColaboradores(false));
  }, [treinamentoId]);

  function selecionarTreinamento(id) {
    setTreinamentoId(id);
    carregarParticipantes(id);
  }

  async function alterarPresenca(p, presente) {
    const tipo = p.tipoParticipante;
    const participanteId = tipo === "EXTERNO" ? p.membroExternoId : p.colaboradorId;
    const acao = presente ? "adicionar" : "retirar";
    const motivo = window.prompt(
      `Informe o motivo para ${acao} a presença de ${p.nome} (matrícula ${p.matricula || "sem matrícula"}):`
    );
    if (motivo === null) return;
    if (!motivo.trim()) {
      setErro("O motivo é obrigatório para registrar a alteração.");
      return;
    }

    const chave = `${tipo}-${participanteId}`;
    setAlterando(chave);
    setErro("");
    setSucesso("");
    try {
      await api(`/presencas/treinamentos/${treinamentoId}/presencas`, {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ tipoParticipante: tipo, participanteId, presente, motivo: motivo.trim() }),
      });
      await carregarParticipantes(treinamentoId);
      setSucesso(presente ? "Presença adicionada com sucesso." : "Presença retirada. A alteração foi mantida no histórico.");
    } catch (e) {
      setErro(e.message);
    } finally {
      setAlterando("");
    }
  }

  const participantes = useMemo(() => {
    const termo = busca.trim().toLocaleLowerCase("pt-BR");
    return (lista?.participantes || []).filter(p =>
      !termo || [p.nome, p.matricula, p.cargo, p.vinculo]
        .some(v => String(v || "").toLocaleLowerCase("pt-BR").includes(termo))
    );
  }, [lista, busca]);

  const pendentes = (lista?.totalElegiveis || 0) - (lista?.totalPresentes || 0);
  const idsJaListados = new Set((lista?.participantes || []).map(p => String(p.colaboradorId || "")));
  const candidatosNaoElegiveis = colaboradores.filter(c => {
    const termo = buscaNaoElegivel.trim().toLocaleLowerCase("pt-BR");
    return !idsJaListados.has(String(c.id)) &&
      (!termo || [c.nome, c.matricula, c.cargo].some(v => String(v || "").toLocaleLowerCase("pt-BR").includes(termo)));
  });

  const paginaParticipantes = usePagination(participantes, `${treinamentoId}-${busca}`);
  const paginaCandidatos = usePagination(candidatosNaoElegiveis, buscaNaoElegivel);

  async function adicionarNaoElegivel() {
    if (!selecionadoNaoElegivel) {
      setErro("Selecione um colaborador para continuar.");
      return;
    }
    if (!motivoNaoElegivel.trim()) {
      setErro("O motivo da inclusão é obrigatório.");
      return;
    }
    setSalvandoNaoElegivel(true);
    setErro("");
    setSucesso("");
    try {
      await api(`/presencas/treinamentos/${treinamentoId}/nao-elegiveis`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ colaboradorId: selecionadoNaoElegivel.id, motivo: motivoNaoElegivel.trim() }),
      });
      await carregarParticipantes(treinamentoId);
      setSucesso(`${selecionadoNaoElegivel.nome} foi incluído(a) neste treinamento. A elegibilidade original foi mantida.`);
      setSelecionadoNaoElegivel(null);
      setMotivoNaoElegivel("");
      setBuscaNaoElegivel("");
      setAba("lista");
    } catch (e) {
      setErro(e.message);
    } finally {
      setSalvandoNaoElegivel(false);
    }
  }

  return (
    <section className="presence-page">
      <div className="presence-heading">
        <div>
          <h2>Controle de presenças</h2>
          <p>Consulte, adicione ou retire confirmações de participantes dos treinamentos.</p>
        </div>
        <button className="presence-button" onClick={carregarTreinamentos} disabled={carregando || !!alterando}>
          <RefreshCw size={15}/> Atualizar
        </button>
      </div>

      {erro && <div className="presence-alert">{erro}</div>}
      {sucesso && <div className="presence-success">{sucesso}</div>}

      <section className="presence-panel">
        <label className="presence-field">
          Selecionar treinamento
          <select value={treinamentoId} onChange={e => selecionarTreinamento(e.target.value)}>
            {!treinamentos.length && <option value="">Nenhum treinamento cadastrado</option>}
            {treinamentos.map(t => (
              <option key={t.id} value={t.id}>
                {t.titulo} — {dataPt(t.data)}{t.dataDia2 ? ` e ${dataPt(t.dataDia2)}` : ""}
              </option>
            ))}
          </select>
        </label>
      </section>

      {lista && (
        <div className="presence-tabs">
          <button className={aba === "lista" ? "active" : ""} onClick={() => setAba("lista")}>Lista de presenças</button>
          <button className={aba === "nao-elegivel" ? "active" : ""} onClick={() => setAba("nao-elegivel")}>Adicionar não elegível</button>
        </div>
      )}

      {carregando ? (
        <div className="presence-empty">Carregando treinamentos...</div>
      ) : lista && aba === "nao-elegivel" ? (
        <section className="presence-panel">
          <div>
            <h3>Adicionar colaborador não elegível</h3>
            <p className="presence-footnote">A inclusão vale somente para este treinamento e não altera a elegibilidade original.</p>
          </div>
          <label className="presence-field">
            Buscar colaborador por nome, matrícula ou cargo
            <input className="presence-input" value={buscaNaoElegivel} onChange={e => { setBuscaNaoElegivel(e.target.value); setSelecionadoNaoElegivel(null); }} placeholder="Digite o nome ou a matrícula"/>
          </label>
          {buscandoColaboradores ? <div className="presence-empty">Carregando colaboradores...</div> : (
            <>
            <div className="presence-candidate-list">
              {paginaCandidatos.items.map(c => (
                <button key={c.id} className={selecionadoNaoElegivel?.id === c.id ? "selected" : ""} onClick={() => setSelecionadoNaoElegivel(c)}>
                  <strong>{c.nome}</strong><span>Matrícula: {c.matricula || "—"} · {c.cargo}</span>
                </button>
              ))}
              {!candidatosNaoElegiveis.length && <p className="presence-empty">Nenhum colaborador disponível encontrado.</p>}
            </div>
            <Pagination page={paginaCandidatos.page} total={candidatosNaoElegiveis.length} pageCount={paginaCandidatos.pageCount} onPageChange={paginaCandidatos.setPage}/>
            </>
          )}
          {selecionadoNaoElegivel && (
            <>
              <div className="presence-selected"><strong>Selecionado:</strong> {selecionadoNaoElegivel.nome} — matrícula {selecionadoNaoElegivel.matricula || "—"}</div>
              <label className="presence-field">
                Motivo da inclusão (obrigatório)
                <textarea className="presence-input" rows="3" value={motivoNaoElegivel} onChange={e => setMotivoNaoElegivel(e.target.value)} placeholder="Descreva a justificativa administrativa"/>
              </label>
              <button className="presence-button presence-submit" onClick={adicionarNaoElegivel} disabled={salvandoNaoElegivel}>
                {salvandoNaoElegivel ? "Salvando..." : "Adicionar presença neste treinamento"}
              </button>
            </>
          )}
        </section>
      ) : lista ? (
        <>
          <div className="presence-summary">
            <article><Users size={19}/><span>Participantes listados</span><strong>{lista.totalElegiveis}</strong></article>
            <article><CheckCircle2 size={19}/><span>Presenças confirmadas</span><strong>{lista.totalPresentes}</strong></article>
            <article><Clock3 size={19}/><span>Pendentes</span><strong>{pendentes}</strong></article>
          </div>

          <section className="presence-panel">
            <div className="presence-list-heading">
              <div>
                <h3>{lista.treinamento}</h3>
                <p>Colaboradores elegíveis e membros externos já cadastrados no sistema</p>
              </div>
              <label className="presence-search">
                <Search size={15}/>
                <input value={busca} onChange={e => setBusca(e.target.value)} placeholder="Buscar nome, matrícula, cargo ou vínculo"/>
              </label>
            </div>

            <div className="presence-table-wrap">
              <table className="presence-table">
                <thead><tr><th>Participante</th><th>Matrícula</th><th>Cargo / Vínculo</th><th>Confirmação</th><th>Data do registro</th><th>Ação</th></tr></thead>
                <tbody>
                  {paginaParticipantes.items.map(p => {
                    const participanteId = p.tipoParticipante === "EXTERNO" ? p.membroExternoId : p.colaboradorId;
                    const chave = `${p.tipoParticipante}-${participanteId}`;
                    return (
                      <tr key={chave}>
                        <td>
                          <strong>{p.nome || "—"}</strong>
                          <small className="presence-type">{p.tipoParticipante === "EXTERNO" ? "Membro externo" : "Colaborador"}</small>
                        </td>
                        <td>{p.matricula || "—"}</td>
                        <td>{p.cargo || "—"}{p.vinculo ? <small className="presence-type">{p.vinculo}</small> : null}</td>
                        <td>
                          <span className={`presence-status ${p.presente ? "confirmed" : "pending"}`}>
                            {p.presente ? <><CheckCircle2 size={13}/> Confirmada</> : <><Clock3 size={13}/> Pendente</>}
                          </span>
                        </td>
                        <td>{p.atualizadoEm ? new Date(p.atualizadoEm).toLocaleString("pt-BR") : "—"}</td>
                        <td>
                          <button
                            className={`presence-action ${p.presente ? "remove" : "add"}`}
                            disabled={!!alterando}
                            onClick={() => alterarPresenca(p, !p.presente)}
                          >
                            {alterando === chave ? "Salvando..." : p.presente
                              ? <><UserMinus size={13}/> Retirar</>
                              : <><UserPlus size={13}/> Registrar</>}
                          </button>
                        </td>
                      </tr>
                    );
                  })}
                  {!participantes.length && <tr><td colSpan="6" className="presence-empty">Nenhum participante encontrado.</td></tr>}
                </tbody>
              </table>
            </div>
            <Pagination page={paginaParticipantes.page} total={participantes.length} pageCount={paginaParticipantes.pageCount} onPageChange={paginaParticipantes.setPage}/>
            <p className="presence-footnote">Toda inclusão ou retirada exige justificativa e fica registrada na auditoria. A retirada não apaga fisicamente o registro de presença.</p>
          </section>
        </>
      ) : (
        <div className="presence-empty">Selecione um treinamento para consultar as presenças.</div>
      )}
    </section>
  );
}
