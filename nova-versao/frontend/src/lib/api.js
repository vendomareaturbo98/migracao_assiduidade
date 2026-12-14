import { supabase } from "./supabase.js";

const API_URL = import.meta.env.VITE_API_URL || "";

export async function apiFetch(path, options = {}) {
  const url = typeof path === "string" && (path.startsWith("http://") || path.startsWith("https://")) ? path : (typeof path === "string" ? `${API_URL}${path}` : path);
  const parsed = new URL(typeof url === "string" ? url : url.url, window.location.origin);
  const publico =
    parsed.pathname === "/api/health" ||
    parsed.pathname.startsWith("/api/presenca/");

  const headers = new Headers(options.headers || (typeof Request !== "undefined" && path instanceof Request ? path.headers : undefined));

  if (!publico) {
    if (!supabase) throw new Error("Supabase não está configurado neste ambiente.");
    const { data, error } = await supabase.auth.getSession();
    if (error) throw error;
    if (!data.session?.access_token) {
      throw new Error("Sua sessão expirou. Entre novamente para continuar.");
    }
    headers.set("Authorization", `Bearer ${data.session.access_token}`);
  }

  return fetch(url, { ...options, headers });
}
