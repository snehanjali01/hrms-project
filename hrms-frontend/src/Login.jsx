import { useEffect, useState } from "react";
import api from "./api";

// Public demo accounts, created by the backend's demo data seeder (also listed in the README)
const DEMO_USERS = ["admin", "hr", "manager", "employee"];
const DEMO_PASSWORD = "Demo@12345";

// The free server sleeps when idle, so keep retrying for about three minutes while it starts
const WAKE_UP_RETRIES = 9;
const WAKE_UP_RETRY_MS = 20000;
const wait = (ms) => new Promise((resolve) => setTimeout(resolve, ms));

function Login({ onLoginSuccess }) {
  const [username, setUsername] = useState("");
  const [password, setPassword] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const [slow, setSlow] = useState(false);

  // Show a notice if signing in takes a while, which usually means the server is waking up
  useEffect(() => {
    if (!loading) return;
    const timer = setTimeout(() => setSlow(true), 4000);
    return () => {
      clearTimeout(timer);
      setSlow(false);
    };
  }, [loading]);

  function fillDemoUser(name) {
    setUsername(name);
    setPassword(DEMO_PASSWORD);
    setError("");
  }

  async function handleSubmit(e) {
    e.preventDefault();
    setError("");
    setLoading(true);

    try {
      for (let attempt = 0; ; attempt++) {
        try {
          const response = await api.post("/auth/login", { username, password });
          onLoginSuccess(response.data);
          return;
        } catch (err) {
          // A sleeping free server answers 502/503 or nothing at all until it has started
          const serverAsleep = !err.response || err.response.status >= 500;
          if (!serverAsleep) {
            setError(err.response.data?.message || "Invalid username or password");
            return;
          }
          if (attempt >= WAKE_UP_RETRIES) {
            setError("Could not reach the server. Please try again in a minute.");
            return;
          }
          await wait(WAKE_UP_RETRY_MS);
        }
      }
    } finally {
      setLoading(false);
    }
  }

  return (
    <div
      style={{
        height: "100vh",
        width: "100%",
        display: "flex",
        alignItems: "center",
        justifyContent: "center",
        fontFamily: "'Poppins', 'Segoe UI', sans-serif",
        background: "linear-gradient(135deg, #0a1f44 0%, #14315c 100%)",
      }}
    >
      <div
        style={{
          background: "#f5f0e6",
          borderRadius: "16px",
          padding: "48px 40px",
          width: "360px",
          boxShadow: "0 12px 32px rgba(0,0,0,0.35)",
        }}
      >
        <div style={{ textAlign: "center", marginBottom: "32px" }}>
          <div
            style={{
              width: "64px",
              height: "64px",
              borderRadius: "16px",
              background: "#0a1f44",
              display: "flex",
              alignItems: "center",
              justifyContent: "center",
              margin: "0 auto 16px",
            }}
          >
            <span style={{ fontSize: "26px", fontWeight: "700", color: "#f5f0e6" }}>
              H
            </span>
          </div>
          <h1 style={{ fontSize: "24px", fontWeight: "700", color: "#0a1f44", margin: 0 }}>
            Welcome back
          </h1>
          <p style={{ fontSize: "14px", color: "#555", marginTop: "6px" }}>
            Sign in to your HRMS account
          </p>
        </div>

        <form onSubmit={handleSubmit}>
          <label style={labelStyle}>Username</label>
          <input
            type="text"
            value={username}
            onChange={(e) => setUsername(e.target.value)}
            style={inputStyle}
            required
          />

          <label style={labelStyle}>Password</label>
          <input
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            style={inputStyle}
            required
          />

          {error && (
            <p style={{ color: "#b91c1c", fontSize: "13px", marginTop: "4px" }}>
              {error}
            </p>
          )}

          <button type="submit" disabled={loading} style={buttonStyle}>
            {loading ? "Signing in..." : "Sign In"}
          </button>

          {slow && (
            <p style={{ color: "#92400e", fontSize: "13px", marginTop: "10px" }}>
              The free demo server is waking up. This can take 3–4 minutes.
            </p>
          )}
        </form>

        <div style={{ marginTop: "20px", textAlign: "center" }}>
          <p style={{ fontSize: "12px", color: "#555", marginBottom: "8px" }}>
            Try a demo account
          </p>
          <div style={{ display: "flex", gap: "6px", justifyContent: "center" }}>
            {DEMO_USERS.map((name) => (
              <button
                key={name}
                type="button"
                onClick={() => fillDemoUser(name)}
                style={demoButtonStyle}
              >
                {name}
              </button>
            ))}
          </div>
        </div>
      </div>
    </div>
  );
}

const labelStyle = {
  display: "block",
  fontSize: "13px",
  fontWeight: "600",
  color: "#0a1f44",
  marginBottom: "6px",
  marginTop: "16px",
};

const inputStyle = {
  width: "100%",
  padding: "10px 12px",
  borderRadius: "8px",
  border: "1px solid #d6d0c4",
  fontSize: "14px",
  fontFamily: "inherit",
  boxSizing: "border-box",
  outline: "none",
};

const buttonStyle = {
  width: "100%",
  marginTop: "24px",
  padding: "12px",
  borderRadius: "8px",
  border: "none",
  background: "#0a1f44",
  color: "#f5f0e6",
  fontSize: "15px",
  fontWeight: "600",
  cursor: "pointer",
};

const demoButtonStyle = {
  padding: "6px 10px",
  borderRadius: "999px",
  border: "1px solid #0a1f44",
  background: "transparent",
  color: "#0a1f44",
  fontSize: "12px",
  fontFamily: "inherit",
  cursor: "pointer",
};

export default Login;