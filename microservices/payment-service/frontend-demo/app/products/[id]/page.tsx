"use client";
import { Skeleton } from "@/components/Feedback";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { useParams } from "next/navigation";
import { StoreShell } from "@/components/StoreShell";
import { useStore } from "@/components/StoreContext";
import { deriveCategory, formatMoney, type Product } from "@/lib/store-types";
import { ProductCard } from "@/components/ProductCard";
import { ProductImage } from "@/components/ProductImage";

export default function ProductDetailsPage() {
  const params = useParams<{ id: string }>();
  const { addToCart, toggleWishlist, isWishlisted } = useStore();
  const [product, setProduct] = useState<Product | null>(null);
  const [photo, setPhoto] = useState(0);
  const [related, setRelated] = useState<Product[]>([]);
  useEffect(() => {
    setPhoto(0);
    setRelated([]);
    const abort = new AbortController();
    const ids = product?.recommendedProductIds ?? [];
    if (ids.length) {
      void Promise.all(ids.slice(0, 6).map(async id => {
        const res = await fetch("/api/store/products/" + encodeURIComponent(id), {signal:abort.signal});
        const item: Product | null = res.ok ? await res.json() : null;
        return item?.id === id && item.status === "ACTIVE" ? item : null;
      })).then(items => {
        if (!abort.signal.aborted) setRelated(items.filter((item): item is Product => !!item));
      }).catch(() => {});
    }
    return () => abort.abort();
  }, [product]);
  const [quantity, setQuantity] = useState(1);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [addedNotice, setAddedNotice] = useState(false);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const res = await fetch(`/api/store/products/${params.id}`, { cache: "no-store" });
        if (!res.ok) throw new Error(res.status === 404 ? "Product not found" : `Error ${res.status}`);
        const data = (await res.json()) as Product;
        if (active) setProduct(data);
      } catch (err) {
        if (active) setError(err instanceof Error ? err.message : "Failed to load product");
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, [params.id]);

  const inStock = product ? product.availableQuantity > 0 && product.status === "ACTIVE" : false;

  return (
    <StoreShell>
      <div style={{ marginBottom: 16 }}>
        <Link href="/products" className="sf-muted">
          ← Back to Products
        </Link>
      </div>

      {loading ? (
        <Skeleton label="Loading product details..." />
      ) : error || !product ? (
        <div className="sf-alert sf-alert-error">{error || "Product not found"}</div>
      ) : (
        <div className="sf-product-detail">
          <div>
            <div className="sf-product-detail-image">
              <ProductImage key={product.id + photo} product={{...product, gallery:product.gallery?.slice(photo)}} />
            </div>
            {(product.gallery?.length ?? 0) > 1 && <div role="group" aria-label="Product photos" style={{display:"flex",gap:8,flexWrap:"wrap"}}>
              {product.gallery?.map((src,i) => <button type="button" key={src} aria-pressed={i === photo}
                className={i === photo ? "sf-btn sf-btn-primary" : "sf-btn"} onClick={() => setPhoto(i)}>Photo {i+1}</button>)}
            </div>}
          </div>
          <section className="sf-product-detail-content">
            <div className="sf-detail-badges">
              <span className="sf-badge">{deriveCategory(product)}</span>
              <span className={`sf-badge ${inStock ? "sf-badge-success" : "sf-badge-danger"}`}>
                {inStock ? `${product.availableQuantity} available` : "Sold out"}
              </span>
            </div>
            <span className="sf-eyebrow">Considered essentials · {product.sku}</span>
            <h1>{product.name}</h1>
            <p className="sf-product-long-description">
              {product.description || "No description provided."}
            </p>
            <div className="sf-detail-price">{formatMoney(product.unitPrice, product.currency)} <small>per item</small></div>
            <div className="sf-detail-stock"><span className={`sf-stock-dot ${inStock ? "is-available" : ""}`} />{inStock ? `In stock · ${product.availableQuantity} available` : "Currently out of stock"}</div>
            <div className="sf-detail-buy">
              <div className="sf-field">
                <label htmlFor="qty-input">Quantity</label>
              <input
                id="qty-input"
                type="number"
                className="sf-input"
                min={1}
                max={Math.max(1, product.availableQuantity)}
                value={quantity}
                disabled={!inStock}
                onChange={(e) => setQuantity(Math.max(1, Number(e.target.value) || 1))}
              />
              </div>
              <button
                type="button"
                className="sf-btn sf-btn-primary"
                disabled={!inStock}
                onClick={() => {
                  addToCart(product, quantity);
                  setAddedNotice(true);
                }}
              >
                {inStock ? "Add to cart" : "Out of stock"}
              </button>
              <button
                type="button"
                className="sf-btn"
                onClick={() => toggleWishlist(product)}
                aria-pressed={isWishlisted(product.id)}
              >
                {isWishlisted(product.id) ? "♥ Saved" : "♡ Save"}
              </button>
            </div>
            {addedNotice && (
              <div className="sf-alert sf-alert-success">
                Added to cart. <Link href="/cart" style={{ fontWeight: 700 }}>Go to Cart →</Link>
              </div>
            )}

          </section>
        </div>
      )}
      {related.length > 0 && <section><h2>Related products</h2>
        <div className="sf-grid">{related.map(item => <ProductCard key={item.id} product={item} />)}</div></section>}
    </StoreShell>
  );
}
