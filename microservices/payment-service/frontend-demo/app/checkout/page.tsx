"use client";
import { Skeleton } from "@/components/Feedback";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { StoreShell } from "@/components/StoreShell";
import { useStore } from "@/components/StoreContext";
import { formatMoney, type OrderSummary } from "@/lib/store-types";

export default function CheckoutIndexPage() {
  const { authenticated, authLoading } = useStore();
  const [orders, setOrders] = useState<OrderSummary[]>([]);
  const [loading, setLoading] = useState(true);

  useEffect(() => {
    if (!authenticated) {
      setLoading(false);
      return;
    }
    let active = true;
    (async () => {
      try {
        const res = await fetch("/api/store/orders", { cache: "no-store" });
        if (res.ok && active) {
          const data = (await res.json()) as OrderSummary[];
          setOrders(Array.isArray(data) ? data.filter((o) => o.orderStatus === "PENDING") : []);
        }
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [authenticated]);

  return (
    <StoreShell>
      <h1 style={{ margin: "0 0 6px" }}>Checkout</h1>
      <p className="sf-muted" style={{ margin: "0 0 20px" }}>
        Choose a pending order to see available payment methods.
      </p>

      {authLoading || loading ? (
        <Skeleton label="Loading pending orders..." />
      ) : !authenticated ? (
        <div className="sf-card">
          <p className="sf-muted">Sign in to access checkout.</p>
          <a href="/api/auth/login?returnTo=/checkout" className="sf-btn sf-btn-primary">
            Sign in
          </a>
        </div>
      ) : orders.length === 0 ? (
        <div className="sf-card">
          <p className="sf-muted" style={{ margin: "0 0 12px" }}>
            No pending orders found. Add products to your cart to place an order.
          </p>
          <Link href="/products" className="sf-btn sf-btn-primary">
            Browse Products
          </Link>
        </div>
      ) : (
        <div className="sf-grid">
          {orders.map((order) => (
            <div key={order.orderId} className="sf-card">
              <div style={{ display: "flex", justifyContent: "space-between", marginBottom: 8 }}>
                <span className="sf-badge sf-badge-warning">{order.orderStatus}</span>
                <strong>{formatMoney(order.totalAmount, order.currency)}</strong>
              </div>
              <p className="sf-muted" style={{ fontSize: "0.8rem", wordBreak: "break-all" }}>
                Order: <code>{order.orderId}</code>
              </p>
              <Link href={`/checkout/${order.orderId}`} className="sf-btn sf-btn-primary" style={{ width: "100%" }}>
                Pay This Order
              </Link>
            </div>
          ))}
        </div>
      )}
    </StoreShell>
  );
}
