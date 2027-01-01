"use client";
import { Skeleton } from "@/components/Feedback";

import React, { useCallback, useEffect, useState } from "react";
import { StoreShell } from "@/components/StoreShell";
import { useStore } from "@/components/StoreContext";

interface StoredSessionItem {
  id?: string | number;
  sessionId?: string;
  ipAddress?: string;
  userAgent?: string;
  lastActiveAt?: string;
  current?: boolean;
}

interface LoginHistoryItem {
  id?: string | number;
  ipAddress?: string;
  userAgent?: string;
  status?: string;
  loginAt?: string;
  createdAt?: string;
}

interface ConnectedAppItem {
  clientId: string;
  clientName?: string;
  scopes?: string[];
}

export default function SettingsPage() {
  const { authenticated, authLoading } = useStore();
  const [partial, setPartial] = useState(false);
  const [sessions, setSessions] = useState<StoredSessionItem[]>([]);
  const [history, setHistory] = useState<LoginHistoryItem[]>([]);
  const [apps, setApps] = useState<ConnectedAppItem[]>([]);
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [statusMsg, setStatusMsg] = useState<string | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  const loadAccountData = useCallback(async () => {
    try {
      const [sRes, hRes, aRes] = await Promise.all([
        fetch("/api/store/iam/me/user-sessions", { cache: "no-store" }),
        fetch("/api/store/iam/me/login-history", { cache: "no-store" }),
        fetch("/api/store/iam/me/connected-apps", { cache: "no-store" }),
      ]);
      setPartial(!sRes.ok || !hRes.ok || !aRes.ok);
      if (sRes.ok) {
        const sData = await sRes.json();
        setSessions(Array.isArray(sData) ? sData : sData.content || []);
      }
      if (hRes.ok) {
        const hData = await hRes.json();
        setHistory(Array.isArray(hData) ? hData : hData.content || []);
      }
      if (aRes.ok) {
        const aData = await aRes.json();
        setApps(Array.isArray(aData) ? aData : []);
      }
    } catch {
      setPartial(true);
    }
  }, []);

  useEffect(() => {
    if (!authLoading && authenticated) {
      void loadAccountData();
    }
  }, [authLoading, authenticated, loadAccountData]);

  const changePassword = async (e: React.FormEvent) => {
    e.preventDefault();
    setStatusMsg(null);
    setErrorMsg(null);
    try {
      const res = await fetch("/api/store/iam/me/password", {
        method: "PUT",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ currentPassword, newPassword }),
      });
      if (res.ok) {
        setStatusMsg("Password updated successfully.");
        setCurrentPassword("");
        setNewPassword("");
      } else {
        const data = await res.json().catch(() => ({}));
        setErrorMsg(data.detail || data.message || `Password change failed (${res.status})`);
      }
    } catch { setErrorMsg("Connection interrupted. Please try again."); }
  };

  const revokeApp = async (clientId: string) => {
    try {
      const res = await fetch(`/api/store/iam/me/connected-apps/${encodeURIComponent(clientId)}`, {
        method: "DELETE",
      });
      if (res.ok) {
        setApps((prev) => prev.filter((a) => a.clientId !== clientId));
      } else { setErrorMsg("Could not disconnect this app. Please try again."); }
    } catch { setErrorMsg("Connection interrupted. Please try again."); }
  };

  const iamPortalUrl = process.env.NEXT_PUBLIC_IAM_PORTAL_URL || "/api/auth/account";

  return (
    <StoreShell>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 12, marginBottom: 20 }}>
        <div>
          <h1 style={{ margin: 0 }}>Account Settings</h1>
          <p className="sf-muted" style={{ margin: "4px 0 0" }}>
            Review your sign-ins, devices and connected apps.
          </p>
        </div>
        <a href={iamPortalUrl} target="_blank" rel="noreferrer" className="sf-btn">
          Manage account security ↗
        </a>
      </div>

      {partial && <p role="alert" className="sf-alert">Some account activity could not be loaded. <button className="sf-btn" onClick={loadAccountData}>Retry</button></p>}
      {authLoading ? (
        <Skeleton label="Loading account settings..." />
      ) : !authenticated ? (
        <div className="sf-card">
          <p className="sf-muted">Sign in to manage your account settings.</p>
          <a href="/api/auth/login?returnTo=/settings" className="sf-btn sf-btn-primary">
            Sign in
          </a>
        </div>
      ) : (
        <div style={{ display: "grid", gap: 20 }}>
          <form onSubmit={changePassword} className="sf-card" style={{ maxWidth: 520 }}>
            <h2 style={{ margin: "0 0 12px", fontSize: "1.1rem" }}>Change Password</h2>
            {statusMsg && <div className="sf-alert sf-alert-success">{statusMsg}</div>}
            {errorMsg && <div className="sf-alert sf-alert-error">{errorMsg}</div>}
            <div className="sf-field">
              <label htmlFor="cur-pw">Current Password</label>
              <input
                id="cur-pw"
                type="password"
                className="sf-input"
                required
                value={currentPassword}
                onChange={(e) => setCurrentPassword(e.target.value)}
              />
            </div>
            <div className="sf-field">
              <label htmlFor="new-pw">New Password</label>
              <input
                id="new-pw"
                type="password"
                className="sf-input"
                required
                minLength={8}
                value={newPassword}
                onChange={(e) => setNewPassword(e.target.value)}
              />
            </div>
            <button type="submit" className="sf-btn sf-btn-primary">
              Update Password
            </button>
          </form>

          <div className="sf-two-col">
            <div className="sf-card">
              <h2 style={{ margin: "0 0 12px", fontSize: "1.1rem" }}>Connected Applications</h2>
              {apps.length === 0 ? (
                <p className="sf-muted">No consented OAuth2 applications recorded.</p>
              ) : (
                <ul style={{ margin: 0, paddingLeft: 18 }}>
                  {apps.map((app) => (
                    <li key={app.clientId} style={{ marginBottom: 10 }}>
                      <strong>{app.clientName || app.clientId}</strong>
                      <div className="sf-muted">Scopes: {(app.scopes || []).join(", ") || "—"}</div>
                      <button
                        type="button"
                        className="sf-btn sf-btn-danger"
                        style={{ marginTop: 6, padding: "4px 10px", fontSize: "0.78rem" }}
                        onClick={() => revokeApp(app.clientId)}
                      >
                        Revoke Access
                      </button>
                    </li>
                  ))}
                </ul>
              )}
            </div>

            <div className="sf-card">
              <h2 style={{ margin: "0 0 12px", fontSize: "1.1rem" }}>Active Sessions ({sessions.length})</h2>
              {sessions.length === 0 ? (
                <p className="sf-muted">No stored sessions found.</p>
              ) : (
                <ul style={{ margin: 0, paddingLeft: 18, fontSize: "0.86rem" }}>
                  {sessions.map((s, idx) => (
                    <li key={String(s.id ?? s.sessionId ?? idx)} style={{ marginBottom: 8 }}>
                      <div>{s.ipAddress || "Unknown IP"} {s.current ? "(Current)" : ""}</div>
                      <div className="sf-muted">{s.userAgent || "Browser session"}</div>
                    </li>
                  ))}
                </ul>
              )}
            </div>
          </div>

          <div className="sf-card">
            <h2 style={{ margin: "0 0 12px", fontSize: "1.1rem" }}>Recent Login History</h2>
            {history.length === 0 ? (
              <p className="sf-muted">No login history entries available.</p>
            ) : (
              <table className="sf-table">
                <thead>
                  <tr>
                    <th>Status</th>
                    <th>IP Address</th>
                    <th>User Agent</th>
                    <th>Timestamp</th>
                  </tr>
                </thead>
                <tbody>
                  {history.slice(0, 10).map((item, idx) => (
                    <tr key={String(item.id ?? idx)}>
                      <td><span className="sf-badge">{item.status || "RECORDED"}</span></td>
                      <td>{item.ipAddress || "—"}</td>
                      <td className="sf-muted">{item.userAgent || "—"}</td>
                      <td className="sf-muted">{item.loginAt || item.createdAt || "—"}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            )}
          </div>
        </div>
      )}
    </StoreShell>
  );
}
