import { useEffect, useState } from "react";
import { apiFetch, getAuthToken, setAuthToken } from "./lib/api.js";

const painel = {
  minHeight: "100vh", display: "grid", placeItems: "center",
  padding: 24, background: "#f4f6fa", fontFamily: "Inter, system-ui, sans-serif",
};
const cartao = {
  width: "min(100%, 430px)", padding: 32, borderRadius: 18,
  background: "#fff", boxShadow: "0 12px 40px rgba(22, 35, 61, .09)",
};
const campo = {
  width: "100%", boxSizing: "border-box", padding: "12px 13px",
  border: "1px solid #dce2eb", borderRadius: 9, fontSize: 14, marginTop: 7,
};
const botao = {
  width: "100%", padding: 13, marginTop: 16, border: 0, borderRadius: 9,
  color: "#fff", background: "#254b70", fontWeight: 650, cursor: "pointer",
};
const rotulo = { display: "block", marginTop: 16, color: "#43516a", fontSize: 13, fontWeight: 600 };
const aviso = { marginTop: 14, color: "#a13f3f", fontSize: 13, lineHeight: 1.5 };

export default function AuthGate({ render }) {
  const [perfil, setPerfil] = useState(null);
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [carregando, setCarregando] = useState(true);
  const [erro, setErro] = useState("");

  useEffect(() => {
    let ativo = true;
    async function validarSessao() {
      if (!getAuthToken()) {
        if (ativo) setCarregando(false);
        return;
      }
      try {
        const response = await apiFetch("/api/auth/me");
        if (!response.ok) throw new Error("Sessão inválida ou expirada.");
        const data = await response.json();
        if (ativo) setPerfil(data);
      } catch {
        setAuthToken(null);
        if (ativo) setPerfil(null);
      } finally {
        if (ativo) setCarregando(false);
      }
    }
    validarSessao();
    return () => { ativo = false; };
  }, []);

  async function entrar(event) {
    event.preventDefault();
    setErro("");
    setCarregando(true);
    try {
      const response = await fetch(`${import.meta.env.VITE_API_URL || ""}/api/auth/login`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ username: username.trim(), password }),
      });
      const data = await response.json().catch(() => ({}));
      if (!response.ok) throw new Error(data.detail || data.message || data.erro || "Usuário ou senha inválidos.");
      setAuthToken(data.token);
      setPassword("");
      setPerfil({ username: data.username, perfil: data.perfil });
    } catch (e) {
      setErro(e.message || "Não foi possível entrar.");
    } finally {
      setCarregando(false);
    }
  }

  async function sair() {
    try { await apiFetch("/api/auth/logout", { method: "POST" }); } catch { /* remove token localmente */ }
    setAuthToken(null);
    setPerfil(null);
  }

  if (carregando && !perfil) {
    return <main style={painel}><section style={cartao}>Verificando sessão...</section></main>;
  }
  if (perfil) return render({ perfil, onSignOut: sair });

  return <main style={painel}>
    <section style={cartao}>
      <div style={{ color: "#254b70", fontWeight: 750, fontSize: 22 }}>Assiduidade</div>
      <div style={{ color: "#78849a", fontSize: 12, marginTop: 4 }}>Educação Continuada · Acesso administrativo</div>
      <h2 style={{ fontSize: 18, marginTop: 28 }}>Entrar no sistema</h2>
      <form onSubmit={entrar}>
        <label style={rotulo}>Nome de usuário<input style={campo} type="text" autoComplete="username" value={username} onChange={(e) => setUsername(e.target.value)} required /></label>
        <label style={rotulo}>Senha<input style={campo} type="password" autoComplete="current-password" value={password} onChange={(e) => setPassword(e.target.value)} required /></label>
        <button style={botao} disabled={carregando}>{carregando ? "Validando..." : "Entrar"}</button>
      </form>
      {erro && <p role="alert" style={aviso}>{erro}</p>}
    </section>
  </main>;
}
