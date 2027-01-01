"use client";
import { Skeleton } from "@/components/Feedback";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { StoreShell } from "@/components/StoreShell";
import { useStore } from "@/components/StoreContext";
import { formatMoney, type OrderDetail, type PaymentAttempt } from "@/lib/store-types";

export default function OrderDetailsPage() {
  const params = useParams<{ id: string }>();
  const { authenticated, authLoading } = useStore();
  const [order, setOrder] = useState<OrderDetail | null>(null);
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
          fetch(`/api/store/orders/${params.id}/details`, { cache: "no-store" }),
          fetch(`/api/store/payments/orders/${params.id}`, { cache: "no-store" }),
        ]);
        if (!oRes.ok) throw new Error(oRes.status === 404 ? "Order not found" : `Error ${oRes.status}`);
        if (active) setOrder((await oRes.json()) as OrderDetail);
        if (pRes.ok && active) {
          const list = (await pRes.json()) as PaymentAttempt[];
          setAttempts(Array.isArray(list) ? list : []);
        }
      } catch (err) {
        if (active) setError(err instanceof Error ? err.message : "Failed to load order");
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [authLoading, authenticated, params.id]);

  return (
    <StoreShell>
      <div style={{ marginBottom: 16 }}>
        <Link href="/orders" className="sf-muted">
          ← Back to Order History
        </Link>
      </div>

      {authLoading || loading ? (
        <Skeleton label="Loading order details..." />
      ) : !authenticated ? (
        <div className="sf-card">
          <a href={`/api/auth/login?returnTo=/orders/${params.id}`} className="sf-btn sf-btn-primary">
            Sign in
          </a>
        </div>
      ) : error || !order ? (
        <div className="sf-alert sf-alert-error">{error || "Order not found"}</div>
      ) : (
        <div className="sf-two-col">
          <div className="sf-card">
            <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", marginBottom: 12 }}>
              <h1 style={{ margin: 0, fontSize: "1.35rem" }}>Order Details</h1>
              <span className={`sf-badge ${order.orderStatus === "PAID" ? "sf-badge-success" : "sf-badge-warning"}`}>
                {order.orderStatus}
              </span>
            </div>

            <p className="sf-muted" style={{ marginTop: 0 }}>
              Order ID: <code>{order.orderId}</code>
              <br />
              Tracking ID: <code>{order.trackingId}</code>
            </p>

            {order.deliveryAddress && (
              <div style={{ marginBottom: 16 }}>
                <strong>Delivery Address</strong>
                <div className="sf-muted">
                  {order.deliveryAddress.street}, {order.deliveryAddress.city} {order.deliveryAddress.postalCode}
                </div>
              </div>
            )}

            <table className="sf-table">
              <thead>
                <tr>
                  <th>Product ID</th>
                  <th>Qty</th>
                  <th>Unit Price</th>
                  <th>Subtotal</th>
                </tr>
              </thead>
              <tbody>
                {order.items.map((item, idx) => (
                  <tr key={`${item.productId}-${idx}`}>
                    <td><code>{item.productId}</code></td>
                    <td>{item.quantity}</td>
                    <td>{formatMoney(item.price, order.currency)}</td>
                    <td><strong>{formatMoney(item.subTotal, order.currency)}</strong></td>
                  </tr>
                ))}
              </tbody>
            </table>

            <div style={{ display: "flex", justifyContent: "space-between", marginTop: 16, fontSize: "1.1rem" }}>
              <span>Order total</span>
              <strong>{formatMoney(order.totalAmount, order.currency)}</strong>
            </div>
          </div>

          <div className="sf-card">
            <h2 style={{ margin: "0 0 12px", fontSize: "1.1rem" }}>Payments</h2>
            {order.orderStatus === "PENDING" && attempts.some(a => a.status === "PAID") &&
              <p role="status">Payment confirmed. Order update pending. Do not pay again.</p>}
            {order.orderStatus === "PENDING" && !attempts.some(a => a.status === "PAID") && (
              <Link href={`/checkout/${order.orderId}`} className="sf-btn sf-btn-primary" style={{ width: "100%", marginBottom: 14 }}>
                Proceed to Payment
              </Link>
            )}

            {attempts.length === 0 ? (
              <p className="sf-muted">No payment attempts yet.</p>
            ) : (
              <ul style={{ margin: 0, paddingLeft: 18, fontSize: "0.86rem" }}>
                {attempts.map((a) => (
                  <li key={a.id} style={{ marginBottom: 8 }}>
                    <strong>{a.provider}{a.provider_reference?.startsWith("cs_test_") ? " Sandbox" : ""}</strong> · {a.status} · {formatMoney(a.amount_minor / 100, a.currency)}
                    {a.provider_reference && <div className="sf-muted">Ref: {a.provider_reference}</div>}
                  </li>
                ))}
              </ul>
            )}
          </div>
        </div>
      )}
    </StoreShell>
  );
}
