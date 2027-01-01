"use client";
import { Skeleton } from "@/components/Feedback";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { StoreShell } from "@/components/StoreShell";
import { useStore } from "@/components/StoreContext";
import { formatMoney, type OrderSummary, type PaymentAttempt } from "@/lib/store-types";

export default function OrderResultPage() {
  const params = useParams<{ id: string }>();
  const { authenticated, authLoading } = useStore();
  const [order, setOrder] = useState<OrderSummary | null>(null);
  const [attempts, setAttempts] = useState<PaymentAttempt[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (authLoading || !authenticated) {
      if (!authLoading) setLoading(false);
      return;
    }
    let active = true;
    (async () => {
      try {
        const [oRes, pRes] = await Promise.all([
          fetch(`/api/store/orders/${params.id}`, { cache: "no-store" }),
          fetch(`/api/store/payments/orders/${params.id}`, { cache: "no-store" }),
        ]);
        if (!oRes.ok) throw new Error(`Order lookup failed (${oRes.status})`);
        if (active) setOrder((await oRes.json()) as OrderSummary);
        if (pRes.ok && active) {
          const list = (await pRes.json()) as PaymentAttempt[];
          setAttempts(Array.isArray(list) ? list : []);
        }
      } catch (err) {
        if (active) setError(err instanceof Error ? err.message : "Failed to load result");
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [authLoading, authenticated, params.id]);

  const latest = attempts[0];
  const isPaid = order?.orderStatus === "PAID";

  return (
    <StoreShell>
      <div className="sf-card" style={{ maxWidth: 680, margin: "0 auto" }}>
        {loading || authLoading ? (
          <Skeleton label="Loading order result..." />
        ) : !authenticated ? (
          <div>
            <p className="sf-muted">Sign in to view your order result.</p>
            <a href={`/api/auth/login?returnTo=/orders/${params.id}/result`} className="sf-btn sf-btn-primary">
              Sign in
            </a>
          </div>
        ) : error || !order ? (
          <div className="sf-alert sf-alert-error">{error || "Order not found"}</div>
        ) : (
          <div>
            <span className={`sf-badge ${isPaid ? "sf-badge-success" : "sf-badge-warning"}`}>
              {order.orderStatus}
            </span>
            <h1 style={{ margin: "10px 0 6px" }}>
              {isPaid ? "Payment Confirmed" : "Order Awaiting Payment"}
            </h1>
            <p className="sf-muted" style={{ margin: "0 0 18px" }}>
              Order <code>{order.orderId}</code> · Total{" "}
              <strong>{formatMoney(order.totalAmount, order.currency)}</strong>
            </p>

            {latest && (
              <div className="sf-alert" style={{ marginBottom: 18 }}>
                Latest attempt: <strong>{latest.provider}{latest.provider_reference?.startsWith("cs_test_") ? " Sandbox" : ""}</strong> ({latest.status})
                {latest.provider_reference ? ` · Ref: ${latest.provider_reference}` : ""}
              </div>
            )}

            <div style={{ display: "flex", gap: 10, flexWrap: "wrap" }}>
              {!isPaid && (
                <Link href={`/checkout/${order.orderId}`} className="sf-btn sf-btn-primary">
                  Retry Checkout
                </Link>
              )}
              <Link href={`/orders/${order.orderId}`} className="sf-btn">
                View Order Details
              </Link>
              <Link href="/orders" className="sf-btn">
                Order History
              </Link>
            </div>
          </div>
        )}
      </div>
    </StoreShell>
  );
}
