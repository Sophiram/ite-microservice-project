"use client";

import React, { useState } from "react";
import Link from "next/link";
import { useRouter } from "next/navigation";
import { StoreShell } from "@/components/StoreShell";
import { useStore } from "@/components/StoreContext";
import { formatMoney } from "@/lib/store-types";
import { ProductImage } from "@/components/ProductImage";

export default function CartPage() {
  const router = useRouter();
  const { authenticated, customer, cart, updateCartQty, removeFromCart, clearCart } = useStore();
  const [street, setStreet] = useState("123 Monivong Blvd");
  const [city, setCity] = useState("Phnom Penh");
  const [postalCode, setPostalCode] = useState("120101");
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const estimatedTotal = cart.reduce(
    (sum, item) => sum + item.product.unitPrice * item.quantity,
    0
  );
  const currency = cart[0]?.product.currency || "USD";
  const businessIds = Array.from(new Set(cart.map((c) => c.product.businessId)));

  const placeOrder = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    if (!authenticated) {
      window.location.href = "/api/auth/login?returnTo=/cart";
      return;
    }
    if (!customer) {
      setError("Please complete your Customer Profile first before placing an order.");
      return;
    }
    if (cart.length === 0) return;
    if (businessIds.length > 1) {
      setError("Please place separate orders per business vendor.");
      return;
    }

    setSubmitting(true);
    try {
      const payload = {
        businessId: cart[0].product.businessId,
        price: Number(estimatedTotal.toFixed(2)),
        deliveryAddress: { street, postalCode, city },
        items: cart.map((item) => ({
          productId: item.product.id,
          quantity: item.quantity,
          price: Number(item.product.unitPrice.toFixed(2)),
          subTotal: Number((item.product.unitPrice * item.quantity).toFixed(2)),
        })),
      };

      const res = await fetch("/api/store/orders", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify(payload),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        throw new Error(data.message || data.detail || `Order creation failed (${res.status})`);
      }
      clearCart();
      router.push(`/checkout/${data.orderId}`);
    } catch (err) {
      setError(err instanceof Error ? err.message : "Failed to place order");
    } finally {
      setSubmitting(false);
    }
  };

  return (
    <StoreShell>
      <h1 style={{ margin: "0 0 6px" }}>Shopping Cart</h1>
      <p className="sf-muted" style={{ margin: "0 0 20px" }}>
        Review your items and delivery address.
      </p>

      {error && <div className="sf-alert sf-alert-error">{error}</div>}

      {cart.length === 0 ? (
        <div className="sf-card">
          <p className="sf-muted" style={{ margin: "0 0 12px" }}>Your cart is empty.</p>
          <Link href="/products" className="sf-btn sf-btn-primary">
            Shop Products
          </Link>
        </div>
      ) : (
        <div className="sf-cart-layout">
          <div className="sf-card sf-cart-items">
            <table className="sf-table">
              <thead>
                <tr>
                  <th>Product</th>
                  <th>Price</th>
                  <th>Qty</th>
                  <th>Subtotal</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {cart.map((item) => (
                  <tr key={item.product.id}>
                    <td>
                      <div className="sf-cart-product">
                        <ProductImage product={item.product} className="sf-cart-product-image" />
                        <span><Link href={`/products/${item.product.id}`} style={{ fontWeight: 600 }}>{item.product.name}</Link>
                          <small className="sf-muted">{item.product.sku}</small></span>
                      </div>
                    </td>
                    <td>{formatMoney(item.product.unitPrice, item.product.currency)}</td>
                    <td>
                      <input
                        type="number"
                        className="sf-input"
                        style={{ width: 72 }}
                        min={1}
                        max={item.product.availableQuantity}
                        value={item.quantity}
                        onChange={(e) =>
                          updateCartQty(item.product.id, Number(e.target.value) || 1)
                        }
                      />
                    </td>
                    <td>
                      <strong>
                        {formatMoney(item.product.unitPrice * item.quantity, item.product.currency)}
                      </strong>
                    </td>
                    <td>
                      <button
                        type="button"
                        className="sf-btn sf-btn-danger"
                        onClick={() => removeFromCart(item.product.id)}
                      >
                        Remove
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>

          <form onSubmit={placeOrder} className="sf-card sf-order-summary">
            <h2 style={{ margin: "0 0 14px", fontSize: "1.15rem" }}>Order &amp; Delivery</h2>

            {!authenticated ? (
              <div className="sf-alert">
                Sign in to place an order.{" "}
                <a href="/api/auth/login?returnTo=/cart" style={{ fontWeight: 700 }}>
                  Sign in now
                </a>
              </div>
            ) : !customer ? (
              <div className="sf-alert">
                You need a Customer Profile before checkout.{" "}
                <Link href="/profile" style={{ fontWeight: 700 }}>
                  Create Profile →
                </Link>
              </div>
            ) : (
              <div className="sf-alert sf-alert-success">
                Ordering as <strong>{customer.givenName} {customer.familyName}</strong> ({customer.username})
              </div>
            )}

            <div className="sf-field">
              <label htmlFor="street">Street Address</label>
              <input
                id="street"
                className="sf-input"
                required
                value={street}
                onChange={(e) => setStreet(e.target.value)}
              />
            </div>
            <div className="sf-field">
              <label htmlFor="city">City</label>
              <input
                id="city"
                className="sf-input"
                required
                value={city}
                onChange={(e) => setCity(e.target.value)}
              />
            </div>
            <div className="sf-field">
              <label htmlFor="postal">Postal Code</label>
              <input
                id="postal"
                className="sf-input"
                required
                value={postalCode}
                onChange={(e) => setPostalCode(e.target.value)}
              />
            </div>

            <div className="sf-summary-row"><span>Items ({cart.reduce((count, item) => count + item.quantity, 0)})</span><span>{formatMoney(estimatedTotal, currency)}</span></div>
            <div className="sf-summary-total"><span>Estimated total</span><strong>{formatMoney(estimatedTotal, currency)}</strong></div>
            <p className="sf-order-note">We check prices and stock when you place your order.</p>

            <button
              type="submit"
              className="sf-btn sf-btn-primary"
              style={{ width: "100%" }}
              disabled={submitting}
            >
              {submitting ? "Creating Order..." : "Place Order & Proceed to Checkout"}
            </button>
          </form>
        </div>
      )}
    </StoreShell>
  );
}
