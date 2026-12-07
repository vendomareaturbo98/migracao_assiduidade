import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";

export default defineConfig({
  plugins: [react()],
  server: {
    host: "0.0.0.0",
    port: 5173,

    // O navegador acessa o frontend pela URL pública encaminhada pelo Codespaces.
    cors: {
      origin: "https://silver-space-broccoli-p7wxwwj9wjrj3555-5173.app.github.dev",
    },

    proxy: {
      "/api": {
        target: process.env.VITE_BACKEND_PROXY || "http://localhost:8080",
        changeOrigin: true,
        // A chamada ao backend é interna (proxy same-origin para o navegador).
        // Remove Origin para o Spring não rejeitar uma origem externa nessa etapa.
        configure: (proxy) => {
          proxy.on("proxyReq", (proxyReq) => {
            proxyReq.removeHeader("origin");
          });
        },
      },
    },
  },
});
