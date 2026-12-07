import { useState } from "react";
import { Activity, CalendarDays, CheckCircle2, Clock3, LoaderCircle, Search, ShieldCheck } from "lucide-react";
import "./AttendancePage.css";

const API_URL = import.meta.env.VITE_API_URL || "";

function formatDate(value) {
  if (!value) return "";
  const [year, month, day] = String(value).slice(0, 10).split("-");
  return `${day}/${month}/${year}`;
}

function formatTime(value) {
  return value ? String(value).slice(0, 5) : "";
}

export default function AttendancePage() {
  const [matricula, setMatricula] = useState("");
  const [treinamentos, setTreinamentos] = useState([]);
  const [consultou, setConsultou] = useState(false);
  const [carregando, setCarregando] = useState(false);
  const [confirmandoId, setConfirmandoId] = useState(null);
  const [mensagem, setMensagem] = useState(null);

  async function consultar(event) {
    event.preventDefault();
    const valor = matricula.trim();
    if (!valor) {
      setMensagem({ tipo: "erro", texto: "Informe sua matrícula para continuar." });
      return;
    }

    setCarregando(true);
    setMensagem(null);
    setConsultou(false);
    setTreinamentos([]);

    try {
      const response = await fetch(
        `${API_URL}/api/presenca/treinamentos?matricula=${encodeURIComponent(valor)}`,
      );
      const data = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(data.erro || data.message || "Não foi possível consultar seus treinamentos.");
      setTreinamentos(Array.isArray(data.treinamentos) ? data.treinamentos : []);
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
      const response = await fetch(`${API_URL}/api/presenca/confirmar`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ matricula: matricula.trim(), treinamentoId: treinamento.id }),
      });
      const data = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(data.erro || data.message || "Não foi possível confirmar sua presença.");

      setTreinamentos((anteriores) =>
        anteriores.map((item) =>
          item.id === treinamento.id ? { ...item, confirmada: true } : item,
        ),
      );
      setMensagem({
        tipo: "sucesso",
        texto: data.mensagem || "Presença confirmada com sucesso.",
      });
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
          <div>
            <strong>Assiduidade</strong>
            <span>Educação Continuada</span>
          </div>
        </header>

        <div className="attendance-intro">
          <div className="attendance-symbol"><ShieldCheck size={27} /></div>
          <h1>Confirmação de presença</h1>
          <p>Informe sua matrícula para consultar os treinamentos disponíveis para você hoje.</p>
        </div>

        <form className="attendance-form" onSubmit={consultar}>
          <label htmlFor="matricula">Matrícula</label>
          <div className="attendance-input-wrap">
            <input
              id="matricula"
              inputMode="numeric"
              autoComplete="off"
              placeholder="Digite sua matrícula"
              value={matricula}
              onChange={(event) => setMatricula(event.target.value)}
              disabled={carregando || confirmandoId !== null}
            />
            <button type="submit" disabled={carregando || !matricula.trim()}>
              {carregando ? <LoaderCircle className="spin" size={18} /> : <Search size={18} />}
              Consultar
            </button>
          </div>
        </form>

        {mensagem && (
          <div className={`attendance-message ${mensagem.tipo}`} role="status">
            {mensagem.tipo === "sucesso" && <CheckCircle2 size={18} />}
            <span>{mensagem.texto}</span>
          </div>
        )}

        {consultou && (
          <section className="attendance-results" aria-live="polite">
            <div className="attendance-results-heading">
              <h2>Seus treinamentos de hoje</h2>
              <span>{treinamentos.length}</span>
            </div>

            {treinamentos.length === 0 ? (
              <div className="attendance-empty">
                <CalendarDays size={24} />
                <strong>Nenhum treinamento disponível</strong>
                <p>Não encontramos treinamentos elegíveis para sua matrícula na data de hoje.</p>
              </div>
            ) : (
              <div className="attendance-training-list">
                {treinamentos.map((treinamento) => (
                  <article className="attendance-training" key={treinamento.id}>
                    <div className="attendance-training-title">
                      <h3>{treinamento.titulo}</h3>
                      {treinamento.confirmada ? (
                        <span className="attendance-confirmed"><CheckCircle2 size={14} /> Presença confirmada</span>
                      ) : (
                        <span className="attendance-available">Disponível</span>
                      )}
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
                      {confirmandoId === treinamento.id ? (
                        <><LoaderCircle className="spin" size={17} /> Confirmando...</>
                      ) : treinamento.confirmada ? (
                        <><CheckCircle2 size={17} /> Presença já registrada</>
                      ) : (
                        "Confirmar minha presença"
                      )}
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
