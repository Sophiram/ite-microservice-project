"use client";
import { Skeleton } from "@/components/Feedback";

import React, { Suspense, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "next/navigation";
import { StoreShell } from "@/components/StoreShell";
import { ProductCard } from "@/components/ProductCard";
import { deriveCategory, type Product } from "@/lib/store-types";

function CategoriesContent() {
  const searchParams = useSearchParams();
  const initialCat = searchParams.get("category") || "ALL";
  const [selected, setSelected] = useState(initialCat);
  const [products, setProducts] = useState<Product[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    setSelected(searchParams.get("category") || "ALL");
  }, [searchParams]);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const res = await fetch("/api/store/products", { cache: "no-store" });
        if (!res.ok) throw new Error("Unable to load items. Please try again.");
        const data = (await res.json()) as Product[];
        if (active) setProducts(Array.isArray(data) ? data : []);
      } catch (err) {
        if (active) setError(err instanceof Error ? err.message : "Failed to load categories");
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const grouped = useMemo(() => {
    const map = new Map<string, Product[]>();
    for (const p of products) {
      const cat = deriveCategory(p);
      map.set(cat, [...(map.get(cat) || []), p]);
    }
    return map;
  }, [products]);

  const categories = Array.from(grouped.keys());
  const visible = selected === "ALL" ? products : grouped.get(selected) || [];

  return (
    <StoreShell>
      <h1 style={{ margin: "0 0 6px" }}>Categories</h1>
      <p className="sf-muted" style={{ margin: "0 0 18px" }}>
        Explore our collection by category.
      </p>

      <div style={{ display: "flex", gap: 8, flexWrap: "wrap", marginBottom: 20 }}>
        <button
          type="button"
          className={`sf-pill ${selected === "ALL" ? "sf-pill-primary" : ""}`}
          onClick={() => setSelected("ALL")}
          style={{ cursor: "pointer" }}
        >
          All ({products.length})
        </button>
        {categories.map((cat) => (
          <button
            key={cat}
            type="button"
            className={`sf-pill ${selected === cat ? "sf-pill-primary" : ""}`}
            onClick={() => setSelected(cat)}
            style={{ cursor: "pointer" }}
          >
            {cat} ({grouped.get(cat)?.length ?? 0})
          </button>
        ))}
      </div>

      {loading ? (
        <Skeleton label="Loading categories..." />
      ) : error ? (
        <div className="sf-alert sf-alert-error">{error}</div>
      ) : visible.length === 0 ? (
        <div className="sf-card">
          <p className="sf-muted" style={{ margin: 0 }}>No products in this category.</p>
        </div>
      ) : (
        <div className="sf-grid">
          {visible.map((product) => (
            <ProductCard key={product.id} product={product} />
          ))}
        </div>
      )}
    </StoreShell>
  );
}

export default function CategoriesPage() {
  return (
    <Suspense fallback={<StoreShell><p className="sf-muted">Loading...</p></StoreShell>}>
      <CategoriesContent />
    </Suspense>
  );
}
