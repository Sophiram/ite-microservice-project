"use client";

import { useState } from "react";
import { StoreShell } from "@/components/StoreShell";

const modes = [
  {
    id: "hosted_page",
    name: "Hosted page",
    component: "Redirect",
    host: "Stripe-hosted",
    control: "Lowest",
    use: "A fast setup when a redirect is acceptable.",
    preview: "Customer leaves the shop and returns after the provider flow.",
  },
  {
    id: "embedded_page",
    name: "Embedded page",
    component: "EmbeddedCheckout",
    host: "Embedded provider UI",
    control: "Some",
    use: "A managed checkout that stays inside your page.",
    preview: "A provider checkout would render in this space in an authorized integration.",
  },
  {
    id: "form",
    name: "Checkout form",
    component: "CheckoutForm",
    host: "Provider form",
    control: "More",
    use: "A managed form surrounded by your own brand and order context.",
    preview: "A provider-managed form would render here in an authorized integration.",
  },
  {
    id: "elements",
    name: "Custom elements",
    component: "PaymentElement",
    host: "Merchant page",
    control: "Most",
    use: "A custom checkout layout with provider-managed payment fields.",
    preview: "This is an illustrative layout only; no Elements component is loaded.",
  },
] as const;

type ModeId = (typeof modes)[number]["id"];

export default function Classroom() {
  const [activeMode, setActiveMode] = useState<ModeId>("elements");
  const selected = modes.find((mode) => mode.id === activeMode) ?? modes[3];

  return (
    <StoreShell>
      <div className="sf-mode-page">
        <header className="sf-page-heading">
          <span className="sf-eyebrow">Checkout architecture</span>
          <h1>Payment UI modes</h1>
          <a className="sf-btn sf-btn-primary" href="/checkout">Choose an order for Stripe Sandbox</a>
          <p className="sf-muted">A visual guide to the four checkout patterns in the assignment.</p>
        </header>

        <div className="sf-mode-warning" role="note">
          <span aria-hidden="true">ⓘ</span>
          <p><strong>Offline demonstration only.</strong> These are explanatory previews—not Stripe-rendered UI.
            This page makes no provider requests and accepts no financial details.</p>
        </div>

        <div className="sf-mode-layout">
          <div className="sf-mode-list" role="tablist" aria-label="Payment interface modes">
            {modes.map((mode) => (
              <button
                key={mode.id}
                type="button"
                role="tab"
                aria-selected={activeMode === mode.id}
                aria-controls="mode-preview"
                id={`tab-${mode.id}`}
                className={`sf-mode-option ${activeMode === mode.id ? "is-active" : ""}`}
                onClick={() => setActiveMode(mode.id)}
              >
                <span className="sf-mode-number">{String(modes.indexOf(mode) + 1).padStart(2, "0")}</span>
                <span><strong>{mode.name}</strong><small>{mode.component}</small></span>
                <span aria-hidden="true">→</span>
              </button>
            ))}
          </div>

          <section className="sf-mode-preview" id="mode-preview" role="tabpanel" aria-labelledby={`tab-${activeMode}`}>
            <div className="sf-mode-preview-header">
              <span className="sf-eyebrow">Illustrative preview</span>
              <span className="sf-badge">REFERENCE</span>
            </div>
            <div className="sf-mode-checkout-card">
              <div className="sf-mode-mini-brand"><span className="sf-brand-mark">i</span><strong>ISTAD Market</strong></div>
              <div className="sf-mode-order"><span>Demo order · no charge</span><strong>$24.00</strong></div>
              <div className={`sf-mode-provider-placeholder mode-${activeMode}`}>
                <span className="sf-mode-placeholder-icon">{activeMode === "hosted_page" ? "↗" : activeMode === "embedded_page" ? "▣" : activeMode === "form" ? "▤" : "✦"}</span>
                <strong>{selected.name}</strong>
                <p>{selected.preview}</p>
                <small>Illustration · not a provider component</small>
              </div>
              <button type="button" className="sf-btn sf-btn-primary" disabled>Preview only · unavailable</button>
            </div>
            <div className="sf-mode-facts">
              <div><small>PAGE HOST</small><strong>{selected.host}</strong></div>
              <div><small>BRAND CONTROL</small><strong>{selected.control}</strong></div>
              <div><small>REACT COMPONENT</small><strong>{selected.component}</strong></div>
            </div>
            <p className="sf-mode-use"><strong>Best for:</strong> {selected.use}</p>
          </section>
        </div>

        <section className="sf-mode-comparison">
          <div className="sf-section-heading">
            <div><span className="sf-eyebrow">At a glance</span><h2>Choose the right experience</h2></div>
          </div>
          <div className="sf-table-scroll">
            <table className="sf-table">
              <thead><tr><th>Mode</th><th>Who hosts the UI</th><th>Customization</th><th>Typical use</th></tr></thead>
              <tbody>{modes.map((mode) => <tr key={mode.id}><td><strong>{mode.name}</strong></td><td>{mode.host}</td><td>{mode.control}</td><td>{mode.use}</td></tr>)}</tbody>
            </table>
          </div>
        </section>
      </div>
    </StoreShell>
  );
}
