"use client";

import { useEffect, useState } from "react";

interface PaymentResult {
  session_id: string;
  session_status: string;
  payment_status: string;
  amount_total: number | null;
  currency: string | null;
}

export default function Status() {

  const [result, setResult] =
      useState<PaymentResult | null>(null);

  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {

    const controller = new AbortController();

    async function checkStatus() {

      setLoading(true);
      setError("");
      setResult(null);

      try {
        const sessionId = new URLSearchParams(
            window.location.search
        ).get("session_id");

        if (!sessionId) {
          throw new Error("Session ID is missing");
        }

        const response = await fetch(
            `/api/stripe/status?session_id=${encodeURIComponent(sessionId)}`,
            {
              cache: "no-store",
              signal: controller.signal
            }
        );

        const data = await response.json();

        if (!response.ok) {
          throw new Error(
              typeof data.detail === "string"
                  ? data.detail
                  : "Unable to check payment status"
          );
        }

        if (!controller.signal.aborted) {
          setResult(data);
        }

      } catch (err) {
        if (!controller.signal.aborted) {
          setError(
              err instanceof Error
                  ? err.message
                  : "Something went wrong"
          );
        }
      } finally {
        if (!controller.signal.aborted) {
          setLoading(false);
        }
      }
    }

    checkStatus();

    return () => controller.abort();

  }, [attempt]);

  const paid =
      result?.session_status === "complete" &&
      result?.payment_status === "paid";

  const expired = result?.session_status === "expired";

  const status = paid
      ? "success"
      : expired || error
          ? "failed"
          : "pending";

  const amount =
      result?.currency === "usd" &&
      result.amount_total !== null
          ? new Intl.NumberFormat("en-US", {
            style: "currency",
            currency: "USD"
          }).format(result.amount_total / 100)
          : null;

  return (
      <main>
        <section className="card result-card">

          {/* Header */}
          <header className="result-header">
            <span className="brand">Payment Gateway</span>
            <span className="test-badge">Test mode</span>
          </header>

          {/* Loading */}
          {loading ? (
              <>
                <div className="spinner" />

                <h1 className="result-title">
                  Checking payment
                </h1>

                <p className="result-description">
                  Verifying the test payment status...
                </p>
              </>

          ) : error ? (

              /* Error */
              <>
                <div className="status-icon failed">
                  !
                </div>

                <h1 className="result-title">
                  Status unavailable
                </h1>

                <p className="error">{error}</p>
              </>

          ) : result ? (

              /* Result */
              <>
                <div className={`status-icon ${status}`}>
                  {paid ? "✓" : expired ? "×" : "…"}
                </div>

                <h1 className="result-title">
                  {paid
                      ? "Payment successful"
                      : expired
                          ? "Session expired"
                          : "Payment not confirmed"}
                </h1>

                <p className="result-description">
                  {paid
                      ? "Your test payment was confirmed."
                      : expired
                          ? "This checkout session has expired."
                          : "The payment has not been confirmed."}
                </p>

                {amount && (
                    <div className="result-amount">
                      {amount}
                    </div>
                )}

                {/* Payment details */}
                <div className="result-details">

                  <div className="detail-row">

                                <span className="detail-label">
                                    Payment status
                                </span>

                    <span className={`status-badge ${status}`}>
                                    {result.payment_status}
                                </span>
                  </div>

                  <div className="detail-row">

                                <span className="detail-label">
                                    Session status
                                </span>

                    <strong>
                      {result.session_status}
                    </strong>
                  </div>

                  <div className="detail-row">

                                <span className="detail-label">
                                    Payment provider
                                </span>

                    <strong>Stripe</strong>
                  </div>

                </div>
              </>

          ) : null}

          {/* Actions */}
          {!loading && !paid && !expired && (

              <button
                  className="primary"
                  onClick={() => setAttempt(value => value + 1)}
              >
                Refresh Status
              </button>

          )}

          <a
              className={paid || expired ? "primary" : "back-link"}
              href="/"
          >
            Back to Checkout
          </a>

          <footer className="result-footer">
            Test environment only · No order fulfilled
          </footer>

        </section>
      </main>
  );
}