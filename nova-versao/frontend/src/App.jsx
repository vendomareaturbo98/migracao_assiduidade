import { useEffect, useState } from "react";
import CollaboratorsPage from "./CollaboratorsPage.jsx";
import TrainingPage from "./TrainingPage.jsx";
import PresencesPage from "./PresencesPage.jsx";
import ReportsPage from "./ReportsPage.jsx";
import OverviewPage from "./OverviewPage.jsx";
import {
  Activity,
  BookOpenCheck,
  ClipboardCheck,
  GraduationCap,
  LayoutDashboard,
  Users,
} from "lucide-react";

const API_URL = import.meta.env.VITE_API_URL || "";

const navigation = [
  { label: "Visão geral", icon: LayoutDashboard },
  { label: "Colaboradores", icon: Users },
  { label: "Treinamentos", icon: GraduationCap },
  { label: "Presenças", icon: ClipboardCheck },
  { label: "Relatórios", icon: BookOpenCheck },
];

export default function App({ perfil, onSignOut }) {
  const [activePage, setActivePage] = useState("Visão geral");
  const [apiStatus, setApiStatus] = useState("verificando");

  useEffect(() => {
    let mounted = true;

    fetch(`${API_URL}/api/health`)
      .then((response) => {
        if (!response.ok) throw new Error("API indisponível");
        return response.json();
      })
      .then(() => {
        if (mounted) setApiStatus("conectada");
      })
      .catch(() => {
        if (mounted) setApiStatus("indisponível");
      });

    return () => {
      mounted = false;
    };
  }, []);

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <div className="brand-mark"><Activity size={22} /></div>
          <div><strong>Assiduidade</strong><span>Educação Continuada</span></div>
        </div>

        <div className="nav-caption">MENU PRINCIPAL</div>
        <nav className="main-nav" aria-label="Navegação principal">
          {navigation.map(({ label, icon: Icon }) => (
            <button
              className={`nav-item ${activePage === label ? "active" : ""}`}
              key={label}
              onClick={() => setActivePage(label)}
            >
              <Icon size={18} strokeWidth={1.9} />
              <span>{label}</span>
            </button>
          ))}
        </nav>

        <div className="sidebar-footer">
          <span className={`status-dot ${apiStatus}`} />
          <span>API {apiStatus === "conectada" ? "conectada" : apiStatus === "verificando" ? "verificando" : "indisponível"}</span>
        </div>
      </aside>

      <main className="main-area">
        <header className="topbar">
          <div>
            <span className="eyebrow">SISTEMA DE ASSIDUIDADE</span>
            <h1>{activePage}</h1>
            <p className="topbar-subtitle">Educação Continuada · Acompanhamento de treinamentos</p>
          </div>
          <div style={{ display: "flex", alignItems: "center", gap: 12, flexWrap: "wrap", justifyContent: "flex-end" }}>
            <div className="topbar-tag">
              <span className="status-dot conectada" />
              Ambiente de desenvolvimento · {perfil?.perfil === "ADMIN" ? "Administrador" : "Consulta"}
            </div>
            <span style={{ color: "#657187", fontSize: 12 }}>{perfil?.username}</span>
            <button type="button" onClick={onSignOut} style={{ border: "1px solid #dce2eb", borderRadius: 8, padding: "8px 11px", color: "#40516a", background: "#fff", cursor: "pointer", fontSize: 12 }}>Sair</button>
          </div>
        </header>

        {perfil?.perfil === "CONSULTA" && <div style={{ marginBottom: 16, padding: "10px 14px", border: "1px solid #dce5ef", borderRadius: 9, color: "#53647a", background: "#f7f9fc", fontSize: 12 }}>Perfil de consulta: as operações de alteração são bloqueadas pela API.</div>}

        {activePage === "Visão geral" ? (
          <OverviewPage />
        ) : activePage === "Colaboradores" ? (
          <CollaboratorsPage />
        ) : activePage === "Treinamentos" ? (
          <TrainingPage />
        ) : activePage === "Presenças" ? (
          <PresencesPage />
        ) : activePage === "Relatórios" ? (
          <ReportsPage />
        ) : (
          <section className="module-placeholder">
            <div className="placeholder-icon"><BookOpenCheck size={24} /></div>
            <h2>{activePage}</h2>
            <p>Estrutura reservada. A funcionalidade será implementada na próxima etapa.</p>
          </section>
        )}
      </main>
    </div>
  );
}
