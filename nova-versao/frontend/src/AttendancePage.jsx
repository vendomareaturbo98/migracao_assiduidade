import { useState } from "react";
import { Activity, CalendarDays, CheckCircle2, Clock3, LoaderCircle, Search, ShieldCheck, UserRound, Users } from "lucide-react";
import "./AttendancePage.css";

const API_URL = import.meta.env.VITE_API_URL || "";
const CARGOS_EXTERNOS = [
  "Enfermeiro",
  "Técnico de Enfermagem",
  "Auxiliar de Enfermagem",
  "Auxiliar de Saúde",
  "Médico",
  "Acadêmico de Enfermagem",
  "Acadêmico de Técnico de Enfermagem",
];
const VINCULOS_EXTERNOS = ["HuBrasil", "RJU", "UFU", "ESTES"];

function formatDate(value) {
  if (!value) return "";
  const [year, month, day] = String(value).slice(0, 10).split("-");
  return `${day}/${month}/${year}`;
}

function formatTime(value) {
  return value ? String(value).slice(0, 5) : "";
}

export default function AttendancePage() {
  const [tipo, setTipo] = useState("colaborador");
  const [matricula, setMatricula] = useState("");
  const [nome, setNome] = useState("");
  const [cargo, setCargo] = useState("");
  const [vinculo, setVinculo] = useState("");
  const [treinamentos, setTreinamentos] = useState([]);
  const [consultou, setConsultou] = useState(false);
  const [carregando, setCarregando] = useState(false);
  const [confirmandoId, setConfirmandoId] = useState(null);
  const [mensagem, setMensagem] = useState(null);

  function trocarTipo(novoTipo) {
    setTipo(novoTipo);
    setTreinamentos([]);
    setConsultou(false);
    setMensagem(null);
  }

  async function consultar(event) {
    event.preventDefault();
    const valor = matricula.trim();
    if (!valor) {
      setMensagem({ tipo: "erro", texto: "Informe sua matrícula para continuar." });
      return;
    }
    if (tipo === "externo" && !nome.trim()) {
      setMensagem({ tipo: "erro", texto: "Informe seu nome completo para continuar." });
      return;
    }
    if (tipo === "externo" && (!cargo || !vinculo)) {
      setMensagem({ tipo: "erro", texto: "Selecione seu cargo e seu vínculo para continuar." });
      return;
    }

    setCarregando(true);
    setMensagem(null);
    setConsultou(false);
    setTreinamentos([]);

    try {
      const endpoint = tipo === "externo"
        ? `${API_URL}/api/presenca/externo/treinamentos?nome=${encodeURIComponent(nome.trim())}&matricula=${encodeURIComponent(valor)}&cargo=${encodeURIComponent(cargo)}&vinculo=${encodeURIComponent(vinculo)}`
        : `${API_URL}/api/presenca/treinamentos?matricula=${encodeURIComponent(valor)}`;
      const response = await fetch(endpoint);
      const data = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(data.erro || data.message || "Não foi possível consultar seus treinamentos.");
      setTreinamentos(Array.isArray(data.treinamentos) ? data.treinamentos : []);
      if (tipo === "colaborador") setNome(data.nome || "");
      setConsultou(true);
    } catch (error) {
      setMensagem({ tipo: "erro", texto: error.message });
    } finally {
      setCarregando(false);
    }
  }

  async function confirmar(treinamento) {
    setConfirmandoId(treinamento.id);
    setMensagem(null);
    try {
      const externo = tipo === "externo";
      const response = await fetch(
        `${API_URL}/api/presenca${externo ? "/externo" : ""}/confirmar`,
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            matricula: matricula.trim(),
            treinamentoId: treinamento.id,
            ...(externo ? { nome: nome.trim(), cargo, vinculo } : {}),
          }),
        },
      );
      const data = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(data.erro || data.message || "Não foi possível confirmar sua presença.");
      setTreinamentos((anteriores) =>
        anteriores.map((item) => item.id === treinamento.id ? { ...item, confirmada: true } : item),
      );
      setMensagem({ tipo: "sucesso", texto: data.mensagem || "Presença confirmada com sucesso." });
    } catch (error) {
      setMensagem({ tipo: "erro", texto: error.message });
    } finally {
      setConfirmandoId(null);
    }
  }

  return (
    <main className="attendance-page">
      <section className="attendance-card">
        <header className="attendance-brand">
          <div className="attendance-brand-icon"><Activity size={24} /></div>
          <div><strong>Assiduidade</strong><span>Educação Continuada</span></div>
        </header>

        <div className="attendance-intro">
          <div className="attendance-symbol"><ShieldCheck size={27} /></div>
          <h1>Confirmação de presença</h1>
          <p>Selecione seu tipo de vínculo e informe seus dados para consultar os treinamentos disponíveis hoje.</p>
        </div>

        <div className="attendance-tabs" role="tablist" aria-label="Tipo de participante">
          <button type="button" role="tab" aria-selected={tipo === "colaborador"} className={tipo === "colaborador" ? "active" : ""} onClick={() => trocarTipo("colaborador")}>
            <UserRound size={16} /> Colaborador
          </button>
          <button type="button" role="tab" aria-selected={tipo === "externo"} className={tipo === "externo" ? "active" : ""} onClick={() => trocarTipo("externo")}>
            <Users size={16} /> Membro externo
          </button>
        </div>

        <form className="attendance-form" onSubmit={consultar}>
          {tipo === "externo" && (
            <>
              <label htmlFor="nome-externo">Nome completo</label>
              <input
                id="nome-externo"
                type="text"
                autoComplete="name"
                placeholder="Digite seu nome completo"
                value={nome}
                onChange={(event) => setNome(event.target.value)}
                disabled={carregando || confirmandoId !== null}
              />
            </>
          )}
          {tipo === "colaborador" && consultou && nome && <div className="attendance-message success"><span>Colaborador identificado: <strong>{nome}</strong></span></div>}
          <label htmlFor="matricula">Matrícula</label>
          <div className="attendance-input-wrap">
            <input
              id="matricula"
              inputMode={tipo === "colaborador" ? "numeric" : "text"}
              autoComplete="off"
              placeholder={tipo === "colaborador" ? "Digite sua matrícula" : "Digite sua matrícula ou identificação"}
              value={matricula}
              onChange={(event) => setMatricula(event.target.value)}
              disabled={carregando || confirmandoId !== null}
            />
            <button type="submit" disabled={carregando || !matricula.trim()}>
              {carregando ? <LoaderCircle className="spin" size={18} /> : <Search size={18} />}
              Consultar
            </button>
          </div>

          {tipo === "externo" && (
            <div className="attendance-external-fields">
              <div>
                <label htmlFor="cargo-externo">Cargo</label>
                <select id="cargo-externo" value={cargo} onChange={(event) => setCargo(event.target.value)} disabled={carregando || confirmandoId !== null}>
                  <option value="">Selecione seu cargo</option>
                  {CARGOS_EXTERNOS.map((item) => <option key={item} value={item}>{item}</option>)}
                </select>
              </div>
              <div>
                <label htmlFor="vinculo-externo">Vínculo</label>
                <select id="vinculo-externo" value={vinculo} onChange={(event) => setVinculo(event.target.value)} disabled={carregando || confirmandoId !== null}>
                  <option value="">Selecione seu vínculo</option>
                  {VINCULOS_EXTERNOS.map((item) => <option key={item} value={item}>{item}</option>)}
                </select>
              </div>
            </div>
          )}
        </form>

        {mensagem && (
          <div className={`attendance-message ${mensagem.tipo}`} role="status">
            {mensagem.tipo === "sucesso" && <CheckCircle2 size={18} />}
            <span>{mensagem.texto}</span>
          </div>
        )}

        {consultou && (
          <section className="attendance-results" aria-live="polite">
            <div className="attendance-results-heading"><h2>Treinamentos disponíveis hoje</h2><span>{treinamentos.length}</span></div>
            {treinamentos.length === 0 ? (
              <div className="attendance-empty">
                <CalendarDays size={24} />
                <strong>Nenhum treinamento disponível</strong>
                <p>Não encontramos treinamentos disponíveis para confirmação na data de hoje.</p>
              </div>
            ) : (
              <div className="attendance-training-list">
                {treinamentos.map((treinamento) => (
                  <article className="attendance-training" key={treinamento.id}>
                    <div className="attendance-training-title">
                      <h3>{treinamento.titulo}</h3>
                      {treinamento.confirmada
                        ? <span className="attendance-confirmed"><CheckCircle2 size={14} /> Presença confirmada</span>
                        : <span className="attendance-available">Disponível</span>}
                    </div>
                    <div className="attendance-training-meta">
                      <span><CalendarDays size={15} /> {formatDate(treinamento.data)}{treinamento.dataDia2 ? ` e ${formatDate(treinamento.dataDia2)}` : ""}</span>
                      <span><Clock3 size={15} /> {formatTime(treinamento.horaInicio)} às {formatTime(treinamento.horaFim)}</span>
                    </div>
                    <button
                      className={`attendance-confirm-button ${treinamento.confirmada ? "done" : ""}`}
                      type="button"
                      disabled={treinamento.confirmada || confirmandoId !== null}
                      onClick={() => confirmar(treinamento)}
                    >
                      {confirmandoId === treinamento.id
                        ? <><LoaderCircle className="spin" size={17} /> Confirmando...</>
                        : treinamento.confirmada
                          ? <><CheckCircle2 size={17} /> Presença já registrada</>
                          : "Confirmar minha presença"}
                    </button>
                  </article>
                ))}
              </div>
            )}
          </section>
        )}

        <footer className="attendance-footer">
          <span>Hospital Universitário · Educação Continuada</span>
          <span>Confirmação individual de presença</span>
        </footer>
      </section>
    </main>
  );
}
