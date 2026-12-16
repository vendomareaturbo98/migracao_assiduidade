const API_URL = import.meta.env.VITE_API_URL || "";
const TOKEN_KEY = "assiduidade_admin_session";

export function getAuthToken() {
  return sessionStorage.getItem(TOKEN_KEY);
}

export function setAuthToken(token) {
  if (token) sessionStorage.setItem(TOKEN_KEY, token);
  else sessionStorage.removeItem(TOKEN_KEY);
}

export async function apiFetch(path, options = {}) {
  const url = typeof path === "string" && (path.startsWith("http://") || path.startsWith("https://"))
    ? path
    : (typeof path === "string" ? `${API_URL}${path}` : path);
  const parsed = new URL(typeof url === "string" ? url : url.url, window.location.origin);
  const publico = parsed.pathname === "/api/health" || parsed.pathname.startsWith("/api/presenca/");
  const headers = new Headers(options.headers || (typeof Request !== "undefined" && path instanceof Request ? path.headers : undefined));

  if (!publico) {
    const token = getAuthToken();
    if (!token) throw new Error("Sua sessão expirou. Entre novamente para continuar.");
    headers.set("Authorization", `Bearer ${token}`);
  }

  return fetch(url, { ...options, headers });
}
