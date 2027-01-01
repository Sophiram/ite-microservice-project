"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { StoreShell } from "./StoreShell";
import { ProductCard } from "./ProductCard";
import { useStore } from "./StoreContext";
import { deriveCategory, type Product } from "@/lib/store-types";


export function HomeStorefront() {
  const { authenticated, user, customer } = useStore();
  const [arrivals, setArrivals] = useState<Product[]>([]);
  const [products, setProducts] = useState<Product[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const res = await fetch("/api/store/products", { cache: "no-store" });
        if (!res.ok) {
          throw new Error(`Product Service returned ${res.status}`);
        }
        const data = (await res.json()) as Product[];
        if (!active || !Array.isArray(data)) return;
        setProducts(data);
        try {
          const key = "market.seen.v1";
          const previous = JSON.parse(localStorage.getItem(key) || "null");
          if (Array.isArray(previous)) {
            const seen = new Set(previous);
            setArrivals(data.filter(p => !seen.has(p.id)).slice(0, 4));
          }
          localStorage.setItem(key, JSON.stringify(data.map(p => p.id)));
        } catch { /* Browsing still works without storage. */ }
      } catch (err) {
        if (active) setError(err instanceof Error ? err.message : "Failed to load products");
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const categories = Array.from(new Set(products.map(deriveCategory)));

  return (
    <StoreShell>
      <section className="sf-hero">
        <div className="sf-hero-copy">
          <span className="sf-eyebrow">The workspace collection</span>
          <h1>Make room for<br /><span>better ideas.</span></h1>
          <p>Discover desk lighting, stationery and everyday tools for a more focused workspace.</p>
          <div className="sf-hero-actions">
            <Link href="/products" className="sf-btn sf-btn-primary">Shop products <span aria-hidden="true">→</span></Link>
            <Link href="/categories" className="sf-hero-secondary">Browse categories</Link>
          </div>
        </div>
        <div className="sf-hero-art">
          <img src="/catalog/6.jpg" alt="A bright workspace" fetchPriority="high" />
        </div>
      </section>

      {authenticated && user && !customer && (
        <div className="sf-alert">
          Signed in as <strong>{user.username}</strong>. Complete your{" "}
          <Link href="/profile" style={{ fontWeight: 700 }}>
            Customer Profile
          </Link>{" "}
          before placing orders.
        </div>
      )}

      {categories.length > 0 && (
        <section className="sf-home-section">
          <div className="sf-section-heading">
            <div><span className="sf-eyebrow">Find your kind of useful</span><h2>Shop by category</h2></div>
            <Link href="/categories" className="sf-text-link">All categories <span aria-hidden="true">→</span></Link>
          </div>
          <div className="sf-category-grid">
            {categories.slice(0, 4).map((cat, index) => (
              <Link key={cat} href={`/categories?category=${encodeURIComponent(cat)}`} className={`sf-category-tile sf-category-${index + 1}`}>
                <span className="sf-category-index">0{index + 1}</span><strong>{cat}</strong><span>Explore collection →</span>
              </Link>
            ))}
          </div>
        </section>
      )}

      <section className="sf-home-section">
        <div className="sf-section-heading">
          <div><span className="sf-eyebrow">Our selection</span><h2>Featured products</h2></div>
          <Link href="/products" className="sf-text-link">View all products <span aria-hidden="true">→</span></Link>
        </div>

        {loading ? (
          <div className="sf-grid">{[0, 1, 2, 3].map((item) => <div className="sf-skeleton" key={item} />)}</div>
        ) : error ? (
          <div className="sf-alert sf-alert-error">
            We could not load the collection. <button className="sf-btn" onClick={() => location.reload()}>Try again</button>
          </div>
        ) : products.length === 0 ? (
          <div className="sf-card">
            <p className="sf-muted" style={{ margin: 0 }}>
              Our shelves are empty right now. Please check back soon.
            </p>
          </div>
        ) : (
          <div className="sf-grid">
            {products.slice(0, 8).map((product) => (
              <ProductCard key={product.id} product={product} />
            ))}
          </div>
        )}
      </section>
      {arrivals.length > 0 && <section className="sf-section">
        <span className="sf-eyebrow">New to this browser since your last visit</span>
        <h2>New arrivals</h2><div className="sf-grid">{arrivals.map(p => <ProductCard key={p.id} product={p}/>)}</div>
      </section>}
      <section className="sf-home-cta">
        <div><span className="sf-eyebrow">A better desk starts here</span><h2>Small upgrades.<br />Clearer thinking.</h2></div>
        <Link href="/products" className="sf-btn sf-btn-primary">Discover the collection <span aria-hidden="true">→</span></Link>
      </section>
    </StoreShell>
  );
}
