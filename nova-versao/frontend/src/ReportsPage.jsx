import { useCallback, useEffect, useMemo, useState } from "react";
import {
  AlertCircle, CalendarDays, Download, FileSpreadsheet, RefreshCw,
  Search, TrendingUp, Users, UserCheck, UserX, X, ChevronRight
} from "lucide-react";
import { apiFetch } from "./lib/api.js";
import { usePagination, Pagination } from "./Pagination.jsx";
import "./ReportsPage.css";

const API = import.meta.env.VITE_API_URL || "";

async function lerResposta(response) {
  const texto = await response.text();
  let data = {};
  if (texto) {
    try {
      data = JSON.parse(texto);
    } catch {
      data = { message: texto.slice(0, 300) };
    }
  }
  if (!response.ok) {
    const mensagem = data?.erro || data?.message || data?.error
      || `O servidor respondeu com HTTP ${response.status}.`;
    throw new Error(mensagem);
  }
  return data;
}

async function requisicao(path) {
  const response = await apiFetch(`${API}/api/relatorios${path}`);
  return lerResposta(response);
}

function percentual(valor) {
  return `${Number(valor || 0).toLocaleString("pt-BR", {
    minimumFractionDigits: 1, maximumFractionDigits: 1
  })}%`;
}

function dataPt(valor) {
  return valor ? new Date(`${valor}T12:00:00`).toLocaleDateString("pt-BR") : "—";
}

export default function ReportsPage() {
  const [inicio, setInicio] = useState("");
  const [fim, setFim] = useState("");
  const [tipoFiltro, setTipoFiltro] = useState("periodo");
  const [treinamentoId, setTreinamentoId] = useState("");
  const [treinamentos, setTreinamentos] = useState([]);
  const [resumo, setResumo] = useState(null);
  const [detalhe, setDetalhe] = useState(null);
  const [busca, setBusca] = useState("");
  const [carregando, setCarregando] = useState(true);
  const [erro, setErro] = useState("");
  const [exportando, setExportando] = useState("");

  const query = useMemo(() => {
    const params = new URLSearchParams();
    if (tipoFiltro === "treinamento" && treinamentoId) {
      params.set("treinamentoId", treinamentoId);
    } else {
      if (inicio) params.set("dataInicio", inicio);
      if (fim) params.set("dataFim", fim);
    }
    const value = params.toString();
    return value ? `?${value}` : "";
  }, [inicio, fim, tipoFiltro, treinamentoId]);

  const carregar = useCallback(async () => {
    if (tipoFiltro === "treinamento" && !treinamentoId) {
      setErro("Selecione um treinamento para gerar o relatório.");
      return;
    }
    if (tipoFiltro === "periodo" && inicio && fim && fim < inicio) {
      setErro("A data final não pode ser anterior à data inicial.");
      return;
    }
    setCarregando(true);
    setErro("");
    try {
      setResumo(await requisicao(`/resumo${query}`));
    } catch (e) {
      setErro(e.message);
      setResumo(null);
    } finally {
      setCarregando(false);
    }
  }, [inicio, fim, query, tipoFiltro, treinamentoId]);

  useEffect(() => { carregar(); }, [carregar]);

  useEffect(() => {
    requisicao("/treinamentos").then(setTreinamentos).catch(e => setErro(e.message));
  }, []);

  async function abrirDetalhe(colaborador) {
    setErro("");
    try {
      setDetalhe(await requisicao(`/colaboradores/${colaborador.colaboradorId}${query}`));
    } catch (e) {
      setErro(e.message);
    }
  }

  async function exportar(formato) {
    setExportando(formato);
    setErro("");
    try {
      const response = await apiFetch(`${API}/api/relatorios/exportar?formato=${formato}${query ? `&${query.slice(1)}` : ""}`);
      if (!response.ok) {
        await lerResposta(response);
      }
      const blob = await response.blob();
      const url = URL.createObjectURL(blob);
      const link = document.createElement("a");
      link.href = url;
      link.download = `relatorio-assiduidade.${formato}`;
      document.body.appendChild(link);
      link.click();
      link.remove();
      URL.revokeObjectURL(url);
    } catch (e) {
      setErro(e.message);
    } finally {
      setExportando("");
    }
  }

  const colaboradores = useMemo(() => {
    const termo = busca.trim().toLocaleLowerCase("pt-BR");
    return (resumo?.colaboradores || []).filter(c =>
      !termo || [c.nome, c.matricula, c.cargo].some(v =>
        String(v || "").toLocaleLowerCase("pt-BR").includes(termo)
      )
    );
  }, [resumo, busca]);
  const paginaColaboradores = usePagination(colaboradores, busca);

  return (
    <section className="reports-page">
      <div className="reports-heading">
        <div>
          <h2>Relatório de assiduidade</h2>
          <p>{tipoFiltro === "treinamento" ? "Assiduidade dos participantes de um treinamento específico." : "Consolidação das participações em treinamentos realizados."}</p>
        </div>
        <button className="reports-button secondary" onClick={carregar} disabled={carregando}>
          <RefreshCw size={16}/> Atualizar
        </button>
      </div>

      {erro && <div className="reports-alert"><AlertCircle size={17}/><span>{erro}</span><button onClick={() => setErro("")} aria-label="Fechar"><X size={15}/></button></div>}

      <div className="reports-filters">
        <label><span>Tipo de relatório</span><select value={tipoFiltro} onChange={e => {setTipoFiltro(e.target.value); setInicio(""); setFim(""); setTreinamentoId("");}}><option value="periodo">Por período</option><option value="treinamento">Por treinamento</option></select></label>
        {tipoFiltro === "periodo" ? <>
          <label><span><CalendarDays size={15}/> Data inicial</span><input type="date" value={inicio} max={fim || undefined} onChange={e => setInicio(e.target.value)}/></label>
          <label><span><CalendarDays size={15}/> Data final</span><input type="date" value={fim} min={inicio || undefined} onChange={e => setFim(e.target.value)}/></label>
        </> : <label className="reports-training-filter"><span>Treinamento realizado</span><select value={treinamentoId} onChange={e => setTreinamentoId(e.target.value)}><option value="">Selecione um treinamento</option>{treinamentos.map(t => <option key={t.id} value={t.id}>{t.titulo} — {dataPt(t.data)}</option>)}</select></label>}
        <button className="reports-button primary" onClick={carregar} disabled={carregando || (tipoFiltro === "treinamento" && !treinamentoId)}>{tipoFiltro === "periodo" ? "Aplicar período" : "Aplicar treinamento"}</button>
        <button className="reports-button secondary" onClick={() => {setInicio(""); setFim(""); setTreinamentoId("");}} disabled={!inicio && !fim && !treinamentoId}>Limpar</button>
        <div className="reports-export">
          <button className="reports-button secondary" onClick={() => exportar("csv")} disabled={!!exportando || carregando}><Download size={15}/>{exportando === "csv" ? "Gerando..." : "CSV"}</button>
          <button className="reports-button secondary" onClick={() => exportar("xlsx")} disabled={!!exportando || carregando}><FileSpreadsheet size={15}/>{exportando === "xlsx" ? "Gerando..." : "Excel"}</button>
        </div>
      </div>

      {carregando ? <div className="reports-empty">Carregando indicadores...</div> : resumo && <>
        <div className="reports-metrics">
          <article><span className="reports-metric-icon blue"><CalendarDays size={19}/></span><div><small>Treinamentos realizados</small><strong>{resumo.totalTreinamentos}</strong></div></article>
          <article><span className="reports-metric-icon purple"><Users size={19}/></span><div><small>Participações</small><strong>{resumo.totalParticipacoes}</strong></div></article>
          <article><span className="reports-metric-icon green"><UserCheck size={19}/></span><div><small>Presenças</small><strong>{resumo.totalPresencas}</strong></div></article>
          <article><span className="reports-metric-icon orange"><UserX size={19}/></span><div><small>Faltas</small><strong>{resumo.totalFaltas}</strong></div></article>
          <article><span className="reports-metric-icon teal"><TrendingUp size={19}/></span><div><small>Taxa de assiduidade</small><strong>{percentual(resumo.taxaAssiduidade)}</strong></div></article>
        </div>

        <div className="reports-content-grid">
          <article className="reports-panel reports-evolution">
            <div className="reports-panel-heading"><div><h3>Evolução mensal</h3><p>Participações por mês de realização</p></div></div>
            {resumo.evolucao?.length ? <div className="reports-month-list">
              {resumo.evolucao.map(m => {
                const total = Number(m.presencas || 0) + Number(m.faltas || 0);
                const largura = total ? (m.presencas / total) * 100 : 0;
                return <div className="reports-month" key={m.mes}>
                  <div className="reports-month-top"><strong>{m.mes}</strong><span>{percentual(m.taxaAssiduidade)} · {total} participações</span></div>
                  <div className="reports-bar"><span style={{width: `${largura}%`}}/></div>
                  <small>{m.presencas} presenças · {m.faltas} faltas</small>
                </div>;
              })}
            </div> : <div className="reports-empty compact">Sem participações no período selecionado.</div>}
          </article>

          <article className="reports-panel reports-attention">
            <div className="reports-panel-heading"><div><h3>Acompanhamento</h3><p>Colaboradores com assiduidade até 30%</p></div></div>
            <strong className="reports-attention-number">{resumo.colaboradoresAbaixo30 || 0}</strong>
            <span className="reports-attention-caption">colaboradores nessa faixa</span>
            <p>O indicador considera apenas colaboradores com participações computadas no período.</p>
          </article>
        </div>

        <article className="reports-panel reports-table-panel">
          <div className="reports-panel-heading reports-table-heading">
            <div><h3>Assiduidade por colaborador</h3><p>{colaboradores.length} registros encontrados</p></div>
            <div className="reports-search"><Search size={16}/><input value={busca} onChange={e => setBusca(e.target.value)} placeholder="Buscar nome, matrícula ou cargo"/></div>
          </div>
          <div className="reports-table-wrap"><table className="reports-table">
            <thead><tr><th>Colaborador</th><th>Matrícula</th><th>Cargo</th><th>Presenças</th><th>Faltas</th><th>Participações</th><th>Assiduidade</th><th></th></tr></thead>
            <tbody>
              {colaboradores.length ? paginaColaboradores.items.map(c => <tr key={c.colaboradorId}>
                <td><strong>{c.nome}</strong></td><td>{c.matricula || "—"}</td><td>{c.cargo || "—"}</td>
                <td className="reports-positive">{c.presencas}</td><td className="reports-negative">{c.faltas}</td><td>{c.participacoes}</td>
                <td><span className={`reports-rate ${c.taxaAssiduidade <= 30 ? "low" : "normal"}`}>{percentual(c.taxaAssiduidade)}</span></td>
                <td><button className="reports-detail-button" onClick={() => abrirDetalhe(c)} title="Ver histórico"><ChevronRight size={17}/></button></td>
              </tr>) : <tr><td colSpan="8" className="reports-empty">Nenhum colaborador encontrado.</td></tr>}
            </tbody>
          </table></div>
          <Pagination page={paginaColaboradores.page} total={colaboradores.length} pageCount={paginaColaboradores.pageCount} onPageChange={paginaColaboradores.setPage}/>
          <div className="reports-table-footer">Uma participação por colaborador em cada treinamento, independentemente de o treinamento ocorrer em um ou dois dias.</div>
        </article>
      </>}

      {detalhe && <div className="reports-modal-backdrop" role="presentation" onMouseDown={e => {if(e.target === e.currentTarget) setDetalhe(null);}}>
        <section className="reports-modal" role="dialog" aria-modal="true" aria-labelledby="reports-detail-title">
          <div className="reports-modal-heading"><div><h3 id="reports-detail-title">Histórico de assiduidade</h3><p>{detalhe.nome} · Matrícula {detalhe.matricula || "não informada"}</p></div><button onClick={() => setDetalhe(null)} aria-label="Fechar"><X size={18}/></button></div>
          <div className="reports-detail-summary"><div><small>Participações</small><strong>{detalhe.totalParticipacoes}</strong></div><div><small>Presenças</small><strong>{detalhe.totalPresencas}</strong></div><div><small>Faltas</small><strong>{detalhe.totalFaltas}</strong></div><div><small>Assiduidade</small><strong>{percentual(detalhe.taxaAssiduidade)}</strong></div></div>
          <div className="reports-history">
            {detalhe.historico?.length ? detalhe.historico.map((item, i) => <div className="reports-history-row" key={`${item.treinamentoId}-${i}`}><div><strong>{item.treinamento}</strong><small>{dataPt(item.data)}{item.dataFim && item.dataFim !== item.data ? ` a ${dataPt(item.dataFim)}` : ""}</small></div><span className={item.presente ? "present" : "absent"}>{item.resultado}</span></div>) : <div className="reports-empty">Nenhuma participação no período selecionado.</div>}
          </div>
        </section>
      </div>}
    </section>
  );
}
