import { useEffect, useMemo, useState } from "react";
import { CheckCircle2, Clock3, RefreshCw, Search, Users } from "lucide-react";
import "./PresencesPage.css";

const API = import.meta.env.VITE_API_URL || "";

async function api(path) {
  const response = await fetch(`${API}/api${path}`);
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
  const [erro, setErro] = useState("");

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

  function selecionarTreinamento(id) {
    setTreinamentoId(id);
    carregarParticipantes(id);
  }

  const participantes = useMemo(() => {
    const termo = busca.trim().toLocaleLowerCase("pt-BR");
    return (lista?.participantes || []).filter(p =>
      !termo || [p.nome, p.matricula, p.cargo]
        .some(v => String(v || "").toLocaleLowerCase("pt-BR").includes(termo))
    );
  }, [lista, busca]);

  const pendentes = (lista?.totalElegiveis || 0) - (lista?.totalPresentes || 0);

  return (
    <section className="presence-page">
      <div className="presence-heading">
        <div>
          <h2>Controle de presenças</h2>
          <p>Consulte os participantes elegíveis e acompanhe as confirmações de cada treinamento.</p>
        </div>
        <button className="presence-button" onClick={carregarTreinamentos} disabled={carregando}>
          <RefreshCw size={15}/> Atualizar
        </button>
      </div>

      {erro && <div className="presence-alert">{erro}</div>}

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

      {carregando ? (
        <div className="presence-empty">Carregando treinamentos...</div>
      ) : lista ? (
        <>
          <div className="presence-summary">
            <article><Users size={19}/><span>Elegíveis</span><strong>{lista.totalElegiveis}</strong></article>
            <article><CheckCircle2 size={19}/><span>Presenças confirmadas</span><strong>{lista.totalPresentes}</strong></article>
            <article><Clock3 size={19}/><span>Pendentes</span><strong>{pendentes}</strong></article>
          </div>

          <section className="presence-panel">
            <div className="presence-list-heading">
              <div>
                <h3>{lista.treinamento}</h3>
                <p>Participantes vinculados ao treinamento selecionado</p>
              </div>
              <label className="presence-search">
                <Search size={15}/>
                <input value={busca} onChange={e => setBusca(e.target.value)} placeholder="Buscar nome, matrícula ou cargo"/>
              </label>
            </div>

            <div className="presence-table-wrap">
              <table className="presence-table">
                <thead><tr><th>Participante</th><th>Matrícula</th><th>Cargo</th><th>Confirmação</th><th>Data do registro</th></tr></thead>
                <tbody>
                  {participantes.map(p => (
                    <tr key={p.colaboradorId}>
                      <td><strong>{p.nome}</strong></td>
                      <td>{p.matricula || "—"}</td>
                      <td>{p.cargo || "—"}</td>
                      <td>
                        <span className={`presence-status ${p.presente ? "confirmed" : "pending"}`}>
                          {p.presente ? <><CheckCircle2 size={13}/> Confirmada</> : <><Clock3 size={13}/> Pendente</>}
                        </span>
                      </td>
                      <td>{p.atualizadoEm ? new Date(p.atualizadoEm).toLocaleString("pt-BR") : "—"}</td>
                    </tr>
                  ))}
                  {!participantes.length && <tr><td colSpan="5" className="presence-empty">Nenhum participante encontrado.</td></tr>}
                </tbody>
              </table>
            </div>
            <p className="presence-footnote">Esta etapa é somente de consulta. O lançamento manual e as correções serão adicionados em seguida, com registro de auditoria.</p>
          </section>
        </>
      ) : (
        <div className="presence-empty">Selecione um treinamento para consultar as presenças.</div>
      )}
    </section>
  );
}
