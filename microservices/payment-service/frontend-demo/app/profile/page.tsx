"use client";
import { Skeleton } from "@/components/Feedback";

import React, { useEffect, useState } from "react";
import { StoreShell } from "@/components/StoreShell";
import { useStore } from "@/components/StoreContext";

export default function ProfilePage() {
  const { authenticated, authLoading, user, customer, refreshSession } = useStore();
  const [givenName, setGivenName] = useState("");
  const [familyName, setFamilyName] = useState("");
  const [email, setEmail] = useState("");
  const [phoneNumber, setPhoneNumber] = useState("+85512345678");
  const [saving, setSaving] = useState(false);
  const [message, setMessage] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (customer) {
      setGivenName(customer.givenName || "");
      setFamilyName(customer.familyName || "");
      setEmail(customer.email || "");
      setPhoneNumber(customer.phoneNumber || "");
    } else if (user) {
      setEmail(user.email || "");
      const parts = (user.name || "").split(" ");
      setGivenName(parts[0] || user.username || "");
      setFamilyName(parts.slice(1).join(" ") || "Customer");
    }
  }, [customer, user]);

  const onSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!user) return;
    setSaving(true);
    setMessage(null);
    setError(null);
    try {
      const res = customer
        ? await fetch(`/api/store/customers/${customer.customerId}`, {
            method: "PUT",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({ familyName, givenName }),
          })
        : await fetch("/api/store/customers", {
            method: "POST",
            headers: { "Content-Type": "application/json" },
            body: JSON.stringify({
              username: user.username,
              familyName,
              givenName,
              email,
              phoneNumber,
            }),
          });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.message || data.detail || `Profile save failed (${res.status})`);
      }
      await refreshSession();
      setMessage(customer ? "Customer profile updated." : "Profile created.");
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to save profile");
    } finally {
      setSaving(false);
    }
  };

  return (
    <StoreShell>
      <h1 style={{ margin: "0 0 6px" }}>Customer Profile</h1>
      <p className="sf-muted" style={{ margin: "0 0 20px" }}>
        Keep your contact details up to date for future orders.
      </p>

      {authLoading ? (
        <Skeleton label="Loading profile..." />
      ) : !authenticated || !user ? (
        <div className="sf-card">
          <p className="sf-muted">Sign in to view or create your customer profile.</p>
          <a href="/api/auth/login?returnTo=/profile" className="sf-btn sf-btn-primary">
            Sign in
          </a>
        </div>
      ) : (
        <div className="sf-two-col">
          <div className="sf-card">
            <h2 style={{ margin: "0 0 12px", fontSize: "1.1rem" }}>Sign-in details</h2>
            <dl style={{ display: "grid", gridTemplateColumns: "130px 1fr", gap: "8px 10px", fontSize: "0.88rem" }}>
              <dt className="sf-muted">Username</dt>
              <dd style={{ margin: 0 }}><strong>{user.username}</strong></dd>
              <dt className="sf-muted">Email</dt>
              <dd style={{ margin: 0 }}>{user.email || "—"}</dd>
            </dl>
          </div>

          <form onSubmit={onSubmit} className="sf-card">
            <h2 style={{ margin: "0 0 12px", fontSize: "1.1rem" }}>
              {customer ? "Contact details" : "Create Customer Profile"}
            </h2>

            {message && <div className="sf-alert sf-alert-success">{message}</div>}
            {error && <div className="sf-alert sf-alert-error">{error}</div>}

            {customer && (
              <div style={{ display: "flex", gap: 8, marginBottom: 12 }}>
                <span className="sf-badge sf-badge-success">{customer.status}</span>
                <span className="sf-badge">{customer.segment}</span>
              </div>
            )}

            <div className="sf-field">
              <label htmlFor="givenName">Given Name</label>
              <input
                id="givenName"
                className="sf-input"
                required
                value={givenName}
                onChange={(e) => setGivenName(e.target.value)}
              />
            </div>

            <div className="sf-field">
              <label htmlFor="familyName">Family Name</label>
              <input
                id="familyName"
                className="sf-input"
                required
                value={familyName}
                onChange={(e) => setFamilyName(e.target.value)}
              />
            </div>

            {!customer && (
              <>
                <div className="sf-field">
                  <label htmlFor="email">Email</label>
                  <input
                    id="email"
                    type="email"
                    className="sf-input"
                    required
                    value={email}
                    onChange={(e) => setEmail(e.target.value)}
                  />
                </div>
                <div className="sf-field">
                  <label htmlFor="phone">Phone Number</label>
                  <input
                    id="phone"
                    className="sf-input"
                    required
                    value={phoneNumber}
                    onChange={(e) => setPhoneNumber(e.target.value)}
                  />
                </div>
              </>
            )}

            <button type="submit" className="sf-btn sf-btn-primary" disabled={saving}>
              {saving ? "Saving..." : customer ? "Update Name" : "Create Customer Profile"}
            </button>
          </form>
        </div>
      )}
    </StoreShell>
  );
}
