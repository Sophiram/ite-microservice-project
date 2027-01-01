"use client";

import { EmptyShelf } from "@/components/Feedback";
import React from "react";
import Link from "next/link";
import { StoreShell } from "@/components/StoreShell";
import { useStore } from "@/components/StoreContext";
import { formatMoney } from "@/lib/store-types";
import { ProductImage } from "@/components/ProductImage";

export default function WishlistPage() {
  const { wishlist, toggleWishlist, addToCart } = useStore();

  return (
    <StoreShell>
      <h1 style={{ margin: "0 0 6px" }}>Wishlist</h1>
      <p className="sf-muted" style={{ margin: "0 0 20px" }}>
        Saved products ready to move into your cart.
      </p>

      {wishlist.length === 0 ? (
        <EmptyShelf message="Your wishlist is empty." />
      ) : (
        <div className="sf-grid">
          {wishlist.map((product) => (
            <article key={product.id} className="sf-product-card">
              <Link href={`/products/${product.id}`} className="sf-product-photo-wrap"><ProductImage product={product} /></Link>
              <div className="sf-product-info">
              <h3 style={{ margin: 0 }}>
                <Link href={`/products/${product.id}`} style={{ color: "inherit", textDecoration: "none" }}>
                  {product.name}
                </Link>
              </h3>
              <p className="sf-muted" style={{ margin: 0 }}>{product.description || product.sku}</p>
              <strong>{formatMoney(product.unitPrice, product.currency)}</strong>
              </div>
              <div style={{ display: "flex", gap: 8 }}>
                <button
                  type="button"
                  className="sf-btn sf-btn-primary"
                  style={{ flex: 1 }}
                  disabled={product.availableQuantity <= 0}
                  onClick={() => {
                    addToCart(product, 1);
                    toggleWishlist(product);
                  }}
                >
                  Move to Cart
                </button>
                <button
                  type="button"
                  className="sf-btn sf-btn-danger"
                  onClick={() => toggleWishlist(product)}
                >
                  Remove
                </button>
              </div>
            </article>
          ))}
        </div>
      )}
    </StoreShell>
  );
}
