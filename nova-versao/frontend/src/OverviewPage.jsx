import { useEffect, useMemo, useState } from "react";
import { apiFetch } from "./lib/api.js";
import {
  AlertTriangle,
  CalendarDays,
  CheckCircle2,
  ClipboardCheck,
  Clock3,
  GraduationCap,
  TrendingUp,
  Users,
  UserRound,
} from "lucide-react";

const API_URL = import.meta.env.VITE_API_URL || "";
const numero = new Intl.NumberFormat("pt-BR");

function dataLocal(data) {
  const valor = String(data || "").slice(0, 10);
  if (!/^\d{4}-\d{2}-\d{2}$/.test(valor)) return null;
  const [ano, mes, dia] = valor.split("-").map(Number);
  return new Date(ano, mes - 1, dia);
}

function isoLocal(data) {
  return [
    data.getFullYear(),
    String(data.getMonth() + 1).padStart(2, "0"),
    String(data.getDate()).padStart(2, "0"),
  ].join("-");
}

function formatarHora(hora) {
  return hora ? String(hora).slice(0, 5) : "Horário não informado";
}

async function buscarJson(url) {
  const response = await apiFetch(url);
  if (!response.ok) {
    const detalhe = await response.text();
    throw new Error(detalhe || `Falha ao consultar ${url}`);
  }
  return response.json();
}

export default function OverviewPage() {
  const [dados, setDados] = useState(null);
  const [erro, setErro] = useState("");
  const [carregando, setCarregando] = useState(true);

  useEffect(() => {
    let ativo = true;

    async function carregar() {
      setCarregando(true);
      setErro("");
      try {
        const hoje = new Date();
        const inicio = new Date(hoje.getFullYear(), hoje.getMonth() - 5, 1);
        const dataInicio = isoLocal(inicio);
        const dataFim = isoLocal(hoje);

        const [resumo, colaboradores, treinamentos, afastados] = await Promise.all([
          buscarJson(`${API_URL}/api/relatorios/resumo?apenasAtivos=true&dataInicio=${dataInicio}&dataFim=${dataFim}`),
          buscarJson(`${API_URL}/api/colaboradores?ativos=true`),
          buscarJson(`${API_URL}/api/treinamentos`),
          buscarJson(`${API_URL}/api/afastamentos`),
        ]);

        if (ativo) {
          setDados({
            resumo,
            colaboradores,
            treinamentos,
            afastados,
            dataInicio,
            dataFim,
          });
        }
      } catch (error) {
        if (ativo) setErro(error.message || "Não foi possível carregar os dados da Visão Geral.");
      } finally {
        if (ativo) setCarregando(false);
      }
    }

    carregar();
    return () => {
      ativo = false;
    };
  }, []);

  const painel = useMemo(() => {
    if (!dados) return null;

    const idsAtivos = new Set(dados.colaboradores.map((item) => Number(item.id)));
    const participacoesAtivas = (dados.resumo.colaboradores || []).filter(
      (item) => idsAtivos.has(Number(item.colaboradorId)),
    );

    const presencas = participacoesAtivas.reduce((soma, item) => soma + Number(item.presencas || 0), 0);
    const faltas = participacoesAtivas.reduce((soma, item) => soma + Number(item.faltas || 0), 0);
    const totalParticipacoes = presencas + faltas;
    const taxa = totalParticipacoes ? (presencas / totalParticipacoes) * 100 : 0;

    const hoje = dataLocal(dados.dataFim);
    const treinamentosRealizados = dados.treinamentos.filter((item) => {
      const data = dataLocal(item.data);
      const fim = dataLocal(item.dataDia2 || item.data);
      return item.situacao === "Realizado"
        && data && fim && data >= dataLocal(dados.dataInicio) && data <= hoje && fim <= hoje;
    });

    const proximos = dados.treinamentos
      .filter((item) => {
        const fim = dataLocal(item.dataDia2 || item.data);
        return ["Agendado", "Remarcado"].includes(item.situacao) && fim && fim >= hoje;
      })
      .sort((a, b) => String(a.data).localeCompare(String(b.data)) || String(a.horaInicio).localeCompare(String(b.horaInicio)))
      .slice(0, 3);

    const monitoramento = participacoesAtivas
      .filter((item) => Number(item.participacoes) > 0 && Number(item.taxaAssiduidade) <= 30)
      .sort((a, b) => Number(a.taxaAssiduidade) - Number(b.taxaAssiduidade));

    const meses = [];
    for (let deslocamento = 5; deslocamento >= 0; deslocamento--) {
      const data = new Date(hoje.getFullYear(), hoje.getMonth() - deslocamento, 1);
      const chave = `${String(data.getMonth() + 1).padStart(2, "0")}/${data.getFullYear()}`;
      const registro = (dados.resumo.evolucao || []).find((item) => item.mes === chave);
      meses.push({
        mes: new Intl.DateTimeFormat("pt-BR", { month: "short" }).format(data).replace(".", ""),
        valor: registro ? Number(registro.taxaAssiduidade || 0) : 0,
      });
    }

    const idsAtivos = new Set(dados.colaboradores.map(c => Number(c.id)));
    const idsAfastados = new Set((dados.afastados || [])
      .map(a => Number(a.colaboradorId))
      .filter(id => idsAtivos.has(id)));

    return {
      ativos: Math.max(0, idsAtivos.size - idsAfastados.size),
      afastados: idsAfastados.size,
      realizados: treinamentosRealizados.length,
      presencas,
      taxa,
      meses,
      proximos,
      monitoramento,
    };
  }, [dados]);

  return (
    <div className="dashboard-content">
      <div className="dashboard-heading">
        <div>
          <h2>Painel de acompanhamento</h2>
          <p>Resumo das atividades de Educação Continuada.</p>
        </div>
        <span className="demo-label dashboard-real-label">
          <CheckCircle2 size={14} />
          Dados reais
        </span>
      </div>

      {carregando ? (
        <div className="dashboard-feedback">Carregando dados reais do sistema...</div>
      ) : erro ? (
        <div className="dashboard-feedback dashboard-error">
          <AlertTriangle size={17} />
          <span>Não foi possível carregar a Visão Geral: {erro}</span>
        </div>
      ) : painel ? (
        <>
          <section className="metrics-grid">
            {[
              { titulo: "Colaboradores ativos", valor: numero.format(painel.ativos), detalhe: "Cadastro atual de colaboradores", icon: Users, cor: "blue" },
              { titulo: "Colaboradores afastados", valor: numero.format(painel.afastados), detalhe: "Afastamentos vigentes", icon: UserRound, cor: "orange" },
              { titulo: "Treinamentos realizados", valor: numero.format(painel.realizados), detalhe: "Nos últimos 6 meses", icon: GraduationCap, cor: "purple" },
              { titulo: "Participações registradas", valor: numero.format(painel.presencas), detalhe: "Presenças confirmadas", icon: ClipboardCheck, cor: "green" },
              { titulo: "Taxa de assiduidade", valor: `${painel.taxa.toLocaleString("pt-BR", { minimumFractionDigits: 1, maximumFractionDigits: 1 })}%`, detalhe: "Sobre as participações concluídas", icon: TrendingUp, cor: "orange" },
            ].map(({ titulo, valor, detalhe, icon: Icon, cor }) => (
              <article className="metric-card" key={titulo}>
                <div className={`metric-icon ${cor}`}><Icon size={21} /></div>
                <div className="metric-info">
                  <span>{titulo}</span>
                  <strong>{valor}</strong>
                  <small>{detalhe}</small>
                </div>
              </article>
            ))}
          </section>

          <section className="dashboard-grid">
            <article className="panel chart-panel">
              <div className="panel-heading">
                <div>
                  <h3>Evolução da assiduidade</h3>
                  <p>Percentual de presença por mês</p>
                </div>
                <span className="panel-period">Últimos 6 meses</span>
              </div>
              <div className="chart-area">
                <div className="chart-y-axis">
                  <span>100%</span><span>75%</span><span>50%</span><span>25%</span><span>0%</span>
                </div>
                <div className="chart-content">
                  <div className="chart-grid-lines"><span /><span /><span /><span /><span /></div>
                  <div className="chart-bars">
                    {painel.meses.map((item) => (
                      <div className="chart-column" key={item.mes}>
                        <div className="chart-bar-wrapper">
                          <div className="chart-bar" style={{ height: `${Math.min(100, Math.max(0, item.valor))}%` }} title={`${item.valor.toLocaleString("pt-BR", { maximumFractionDigits: 1 })}%`} />
                        </div>
                        <span>{item.mes}</span>
                      </div>
                    ))}
                  </div>
                </div>
              </div>
              <div className="chart-legend"><span className="legend-dot" />Taxa de assiduidade</div>
            </article>

            <article className="panel trainings-panel">
              <div className="panel-heading">
                <div><h3>Próximos treinamentos</h3><p>Programação prevista</p></div>
                <CalendarDays size={19} />
              </div>
              <div className="training-list">
                {painel.proximos.length ? painel.proximos.map((treinamento) => {
                  const data = dataLocal(treinamento.data);
                  return (
                    <div className="training-item" key={treinamento.id}>
                      <div className="training-date">
                        <strong>{String(data.getDate()).padStart(2, "0")}</strong>
                        <span>{new Intl.DateTimeFormat("pt-BR", { month: "short" }).format(data).replace(".", "").toUpperCase()}</span>
                      </div>
                      <div className="training-info">
                        <strong>{treinamento.titulo}</strong>
                        <span>{treinamento.publico || "Público não informado"}</span>
                        <small><Clock3 size={12} />{formatarHora(treinamento.horaInicio)}</small>
                      </div>
                    </div>
                  );
                }) : <p className="dashboard-empty">Não há treinamentos futuros agendados.</p>}
              </div>
            </article>
          </section>

          <section className="panel monitoring-panel">
            <div className="panel-heading">
              <div>
                <h3>Monitoramento de assiduidade</h3>
                <p>Colaboradores com taxa de presença igual ou inferior a 30%</p>
              </div>
              <span className="monitoring-count">{painel.monitoramento.length} registros</span>
            </div>
            <div className="monitoring-table-wrapper">
              <table className="monitoring-table">
                <thead><tr><th>Colaborador</th><th>Cargo</th><th>Taxa de presença</th><th>Situação</th></tr></thead>
                <tbody>
                  {painel.monitoramento.length ? painel.monitoramento.map((colaborador) => (
                    <tr key={colaborador.colaboradorId}>
                      <td><div className="collaborator-name"><div className="collaborator-avatar"><UserRound size={16} /></div>{colaborador.nome}</div></td>
                      <td>{colaborador.cargo || "Não informado"}</td>
                      <td>
                        <div className="attendance-cell">
                          <strong>{Number(colaborador.taxaAssiduidade).toLocaleString("pt-BR", { maximumFractionDigits: 1 })}%</strong>
                          <div className="attendance-track"><span style={{ width: `${Math.max(0, Math.min(100, Number(colaborador.taxaAssiduidade)))}%` }} /></div>
                        </div>
                      </td>
                      <td><span className="status-warning"><AlertTriangle size={13} />Atenção</span></td>
                    </tr>
                  )) : <tr><td colSpan="4" className="dashboard-empty-cell">Nenhum colaborador ativo com taxa igual ou inferior a 30% no período.</td></tr>}
                </tbody>
              </table>
            </div>
            <div className="monitoring-note">
              <CheckCircle2 size={15} />
              <span>A regra considera apenas participações concluídas: presenças e ausências. Pendências e cancelamentos não entram no cálculo.</span>
            </div>
          </section>
          <footer className="page-footer"><span>Sistema de Assiduidade</span><span>Nova versão · Em desenvolvimento</span></footer>
        </>
      ) : null}
    </div>
  );
}
