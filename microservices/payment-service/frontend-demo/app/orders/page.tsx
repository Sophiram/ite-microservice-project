"use client";
import { Skeleton, EmptyShelf } from "@/components/Feedback";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { StoreShell } from "@/components/StoreShell";
import { useStore } from "@/components/StoreContext";
import { formatMoney, type OrderSummary } from "@/lib/store-types";

export default function OrdersHistoryPage() {
  const { authenticated, authLoading } = useStore();
  const [orders, setOrders] = useState<OrderSummary[]>([]);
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
        const res = await fetch("/api/store/orders", { cache: "no-store" });
        if (!res.ok) throw new Error("Unable to load items. Please try again.");
        const data = (await res.json()) as OrderSummary[];
        if (active) setOrders(Array.isArray(data) ? data : []);
      } catch (err) {
        if (active) setError(err instanceof Error ? err.message : "Failed to load orders");
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [authLoading, authenticated]);

  return (
    <StoreShell>
      <h1 style={{ margin: "0 0 6px" }}>Order History</h1>
      <p className="sf-muted" style={{ margin: "0 0 20px" }}>
        Track orders and pick up where you left off.
      </p>

      {authLoading || loading ? (
        <Skeleton label="Loading order history..." />
      ) : !authenticated ? (
        <div className="sf-card">
          <p className="sf-muted">Sign in to view your order history.</p>
          <a href="/api/auth/login?returnTo=/orders" className="sf-btn sf-btn-primary">
            Sign in
          </a>
        </div>
      ) : error ? (
        <div className="sf-alert sf-alert-error">{error}</div>
      ) : orders.length === 0 ? (
        <EmptyShelf message="You have not placed any orders yet." />
      ) : (
        <div className="sf-card">
          <table className="sf-table">
            <thead>
              <tr>
                <th>Order ID</th>
                <th>Status</th>
                <th>Total</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {orders.map((order) => (
                <tr key={order.orderId}>
                  <td><code>{order.orderId}</code></td>
                  <td>
                    <span className={`sf-badge ${order.orderStatus === "PAID" ? "sf-badge-success" : "sf-badge-warning"}`}>
                      {order.orderStatus}
                    </span>
                  </td>
                  <td><strong>{formatMoney(order.totalAmount, order.currency)}</strong></td>
                  <td style={{ display: "flex", gap: 8 }}>
                    <Link href={`/orders/${order.orderId}`} className="sf-btn">
                      Details
                    </Link>
                    {order.orderStatus === "PENDING" && (
                      <Link href={`/checkout/${order.orderId}`} className="sf-btn sf-btn-primary">
                        Pay Now
                      </Link>
                    )}
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </StoreShell>
  );
}
