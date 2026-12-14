import { useEffect, useState } from "react";
import { supabase, supabaseConfigured } from "./lib/supabase.js";
import { apiFetch } from "./lib/api.js";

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
  const [session, setSession] = useState(null);
  const [carregando, setCarregando] = useState(true);
  const [etapa, setEtapa] = useState("login");
  const [perfil, setPerfil] = useState(null);
  const [email, setEmail] = useState("");
  const [senha, setSenha] = useState("");
  const [codigo, setCodigo] = useState("");
  const [erro, setErro] = useState("");
  const [mensagem, setMensagem] = useState("");
  const [fatorId, setFatorId] = useState("");
  const [qrCode, setQrCode] = useState("");
  const [segredo, setSegredo] = useState("");
  const [desafioId, setDesafioId] = useState("");
  const [novaSenha, setNovaSenha] = useState("");
  const [recuperacao, setRecuperacao] = useState(false);

  useEffect(() => {
    if (!supabaseConfigured) {
      setCarregando(false);
      setErro("As variáveis VITE_SUPABASE_URL e VITE_SUPABASE_ANON_KEY não estão configuradas neste ambiente.");
      return;
    }

    let ativo = true;

    // Registra o listener antes de consultar a sessão para não perder PASSWORD_RECOVERY.
    const { data: listener } = supabase.auth.onAuthStateChange((event, nextSession) => {
      if (!ativo) return;

      if (event === "PASSWORD_RECOVERY") {
        setRecuperacao(true);
        setEtapa("login");
      }

      setSession(nextSession);

      if (!nextSession) {
        setPerfil(null);
        setEtapa("login");
      }
    });

    // Consulta a sessão somente depois que o listener está ativo.
    supabase.auth.getSession().then(({ data, error: sessionError }) => {
      if (!ativo) return;
      if (sessionError) setErro(sessionError.message);
      setSession(data.session);
      setCarregando(false);
    });

    return () => {
      ativo = false;
      listener.subscription.unsubscribe();
    };
  }, []);

  useEffect(() => {
    if (!session?.access_token) {
      setPerfil(null);
      if (!carregando) setEtapa("login");
      return;
    }
    let ativo = true;
    async function validarSessao() {
      setErro("");
      try {
        const { data: assurance, error: assuranceError } =
          await supabase.auth.mfa.getAuthenticatorAssuranceLevel();
        if (assuranceError) throw assuranceError;
        if (assurance?.currentLevel !== "aal2") {
          const { data: factors, error: factorsError } = await supabase.auth.mfa.listFactors();
          if (factorsError) throw factorsError;
          const verified = factors?.totp?.find((factor) => factor.status === "verified");
          if (verified) {
            setFatorId(verified.id);
            setQrCode("");
            setEtapa("mfa");
          } else {
            setEtapa("configurar-mfa");
          }
          return;
        }
        const response = await apiFetch("/api/acesso/me");
        const data = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(data.message || data.erro || "Acesso não autorizado.");
        if (ativo) {
          setPerfil(data);
          setEtapa("app");
        }
      } catch (e) {
        if (ativo) {
          setPerfil(null);
          setErro(e.message || "Não foi possível validar seu acesso.");
          setEtapa("erro");
        }
      }
    }
    validarSessao();
    return () => { ativo = false; };
  }, [session?.access_token]);

  async function entrar(event) {
    event.preventDefault();
    setErro(""); setMensagem(""); setCarregando(true);
    try {
      const { data, error } = await supabase.auth.signInWithPassword({ email: email.trim(), password: senha });
      if (error) throw error;
      setSession(data.session);
      setSenha("");
    } catch (e) {
      setErro(e.message || "Não foi possível entrar.");
    } finally {
      setCarregando(false);
    }
  }

  async function recuperarSenha() {
    setErro(""); setMensagem("");
    try {
      const { error } = await supabase.auth.resetPasswordForEmail(email.trim(), {
        redirectTo: window.location.origin,
      });
      if (error) throw error;
      setMensagem("Se o endereço estiver cadastrado, você receberá as instruções de recuperação.");
    } catch (e) {
      setErro(e.message);
    }
  }

  async function atualizarSenha(event) {
    event.preventDefault(); setErro(""); setMensagem("");
    try {
      const { error } = await supabase.auth.updateUser({ password: novaSenha });
      if (error) throw error;
      setRecuperacao(false); setNovaSenha("");
      setMensagem("Senha atualizada. Continue com a autenticação multifator.");
    } catch (e) { setErro(e.message); }
  }

  async function iniciarConfiguracaoMfa() {
    setErro(""); setCarregando(true);
    try {
      const { data, error } = await supabase.auth.mfa.enroll({
        factorType: "totp",
        friendlyName: "Microsoft Authenticator",
      });
      if (error) throw error;
      setFatorId(data.id);
      setQrCode(data.totp.qr_code);
      setSegredo(data.totp.secret);
      setEtapa("configurar-mfa");
    } catch (e) { setErro(e.message); }
    finally { setCarregando(false); }
  }

  async function confirmarMfa(event) {
    event.preventDefault(); setErro(""); setCarregando(true);
    try {
      let challenge = desafioId;
      if (!challenge) {
        const { data, error } = await supabase.auth.mfa.challenge({ factorId: fatorId });
        if (error) throw error;
        challenge = data.id;
        setDesafioId(challenge);
      }
      const { error } = await supabase.auth.mfa.verify({
        factorId: fatorId,
        challengeId: challenge,
        code: codigo.trim(),
      });
      if (error) throw error;
      setCodigo(""); setDesafioId("");
      const { data } = await supabase.auth.getSession();
      setSession(data.session);
    } catch (e) {
      setErro(e.message || "Código inválido. Confira o aplicativo autenticador e tente novamente.");
    } finally { setCarregando(false); }
  }

  async function sair() {
    await supabase.auth.signOut();
    setSession(null); setPerfil(null); setEtapa("login");
  }

  if (carregando && !session) {
    return <main style={painel}><section style={cartao}>Verificando sessão...</section></main>;
  }
  if (etapa === "app" && perfil) return render({ perfil, onSignOut: sair });
  if (etapa === "erro" && session) {
    return <main style={painel}><section style={cartao}>
      <h2>Acesso não autorizado</h2><p style={aviso}>{erro}</p>
      <button style={botao} onClick={sair}>Sair</button>
    </section></main>;
  }

  return <main style={painel}>
    <section style={cartao}>
      <div style={{ color: "#254b70", fontWeight: 750, fontSize: 22 }}>Assiduidade</div>
      <div style={{ color: "#78849a", fontSize: 12, marginTop: 4 }}>Educação Continuada · Acesso administrativo</div>
      {recuperacao ? <>
        <h2 style={{ fontSize: 18, marginTop: 28 }}>Definir nova senha</h2>
        <form onSubmit={atualizarSenha}>
          <label style={rotulo}>Nova senha<input style={campo} type="password" minLength="8" autoComplete="new-password" value={novaSenha} onChange={(e) => setNovaSenha(e.target.value)} required /></label>
          <button style={botao} disabled={carregando}>Atualizar senha</button>
        </form>
      </> : etapa === "configurar-mfa" ? <>
        <h2 style={{ fontSize: 18, marginTop: 28 }}>Configurar autenticação multifator</h2>
        <p style={{ color: "#66738a", fontSize: 13, lineHeight: 1.5 }}>Use o Microsoft Authenticator para adicionar uma conta. Depois informe o código de seis dígitos para validar.</p>
        {!fatorId ? <button style={botao} onClick={iniciarConfiguracaoMfa} disabled={carregando}>Configurar autenticador</button> : <>
          {qrCode && <img src={qrCode} alt="QR Code para configurar o autenticador" style={{ display: "block", width: 190, height: 190, margin: "18px auto" }} />}
          {segredo && <p style={{ fontSize: 12, overflowWrap: "anywhere" }}>Chave manual: <strong>{segredo}</strong></p>}
          <form onSubmit={confirmarMfa}>
            <label style={rotulo}>Código de verificação<input style={campo} inputMode="numeric" autoComplete="one-time-code" maxLength="6" value={codigo} onChange={(e) => setCodigo(e.target.value)} required /></label>
            <button style={botao} disabled={carregando || codigo.trim().length < 6}>Validar e continuar</button>
          </form>
        </>}
      </> : etapa === "mfa" ? <>
        <h2 style={{ fontSize: 18, marginTop: 28 }}>Confirmar autenticação</h2>
        <p style={{ color: "#66738a", fontSize: 13 }}>Informe o código atual do Microsoft Authenticator para liberar o acesso.</p>
        <form onSubmit={confirmarMfa}>
          <label style={rotulo}>Código de seis dígitos<input style={campo} inputMode="numeric" autoComplete="one-time-code" maxLength="6" value={codigo} onChange={(e) => setCodigo(e.target.value)} required /></label>
          <button style={botao} disabled={carregando || codigo.trim().length < 6}>Verificar código</button>
        </form>
      </> : <>
        <h2 style={{ fontSize: 18, marginTop: 28 }}>Entrar no sistema</h2>
        <form onSubmit={entrar}>
          <label style={rotulo}>E-mail institucional<input style={campo} type="email" autoComplete="username" value={email} onChange={(e) => setEmail(e.target.value)} required /></label>
          <label style={rotulo}>Senha<input style={campo} type="password" autoComplete="current-password" value={senha} onChange={(e) => setSenha(e.target.value)} required /></label>
          <button style={botao} disabled={carregando}>Entrar</button>
        </form>
        <button type="button" onClick={recuperarSenha} style={{ marginTop: 14, padding: 0, border: 0, color: "#315f88", background: "transparent", cursor: "pointer", fontSize: 13 }}>Esqueci minha senha</button>
      </>}
      {erro && <p role="alert" style={aviso}>{erro}</p>}
      {mensagem && <p role="status" style={{ ...aviso, color: "#347b63" }}>{mensagem}</p>}
    </section>
  </main>;
}
