import React from "react";
import ReactDOM from "react-dom/client";
import App from "./App.jsx";
import AttendancePage from "./AttendancePage.jsx";
import AuthGate from "./AuthGate.jsx";
import "./styles/global.css";

const isAttendancePage = window.location.pathname.replace(/\/$/, "") === "/presenca";
ReactDOM.createRoot(document.getElementById("root")).render(
  <React.StrictMode>
    {isAttendancePage ? <AttendancePage /> : <AuthGate render={({ perfil, onSignOut }) => <App perfil={perfil} onSignOut={onSignOut} />} />}
  </React.StrictMode>
);
