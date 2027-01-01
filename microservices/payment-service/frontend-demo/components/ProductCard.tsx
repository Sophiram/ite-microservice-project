"use client";

import React from "react";
import Link from "next/link";
import { deriveCategory, formatMoney, type Product } from "@/lib/store-types";
import { useStore } from "./StoreContext";
import { ProductImage } from "./ProductImage";

export function ProductCard({ product }: { product: Product }) {
  const { addToCart, toggleWishlist, isWishlisted } = useStore();
  const inStock = product.availableQuantity > 0 && product.status === "ACTIVE";
  const wishlisted = isWishlisted(product.id);

  return (
    <article className="sf-product-card">
      <div className="sf-product-photo-wrap">
        <ProductImage product={product} />
        <span className="sf-badge sf-product-category">{deriveCategory(product)}</span>
        <button
          type="button"
          className={`sf-wishlist-toggle ${wishlisted ? "is-saved" : ""}`}
          onClick={() => toggleWishlist(product)}
          aria-label={wishlisted ? `Remove ${product.name} from wishlist` : `Add ${product.name} to wishlist`}
          aria-pressed={wishlisted}
        >
          {wishlisted ? "♥" : "♡"}
        </button>
      </div>
      <div className="sf-product-info">
        <div className="sf-product-heading">
          <h3>
            <Link href={`/products/${product.id}`}>{product.name}</Link>
          </h3>
          <strong>{formatMoney(product.unitPrice, product.currency)}</strong>
        </div>
        <p className="sf-product-description">{product.description || `SKU: ${product.sku}`}</p>
        <div className="sf-product-meta">
          <span className={`sf-stock-dot ${inStock ? "is-available" : ""}`} />
          <span>{inStock ? `${product.availableQuantity} available` : "Currently unavailable"}</span>
          <span className="sf-product-sku">{product.sku}</span>
        </div>
      </div>
      <div className="sf-product-actions">
        <button
          type="button"
          className="sf-btn sf-btn-primary"
          disabled={!inStock}
          onClick={() => addToCart(product, 1)}
        >
          {inStock ? "Add to Cart" : "Unavailable"}
        </button>
        <Link href={`/products/${product.id}`} className="sf-btn sf-product-view">View</Link>
      </div>
    </article>
  );
}
