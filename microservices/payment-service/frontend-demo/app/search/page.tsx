"use client";

import React, { Suspense, useEffect, useMemo, useState } from "react";
import { useSearchParams } from "next/navigation";
import { StoreShell } from "@/components/StoreShell";
import { ProductCard } from "@/components/ProductCard";
import type { Product } from "@/lib/store-types";

function SearchContent() {
  const searchParams = useSearchParams();
  const query = (searchParams.get("q") || "").trim();
  const [products, setProducts] = useState<Product[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const res = await fetch("/api/store/products", { cache: "no-store" });
        if (!res.ok) throw new Error("Unable to load items. Please try again.");
        const data = (await res.json()) as Product[];
        if (active) setProducts(Array.isArray(data) ? data : []);
      } catch (err) {
        if (active) setError(err instanceof Error ? err.message : "Failed to search products");
      } finally {
        if (active) setLoading(false);
      }
    })();
    return () => {
      active = false;
    };
  }, []);

  const matches = useMemo(() => {
    if (!query) return products;
    const needle = query.toLowerCase();
    return products.filter(
      (p) =>
        p.name.toLowerCase().includes(needle) ||
        (p.description || "").toLowerCase().includes(needle) ||
        (p.sku || "").toLowerCase().includes(needle)
    );
  }, [products, query]);

  return (
    <StoreShell>
      <h1 style={{ margin: "0 0 6px" }}>Search Results</h1>
      <p className="sf-muted" style={{ margin: "0 0 20px" }}>
        {query ? `Showing ${matches.length} result(s) for "${query}"` : `Showing all ${matches.length} products`}
      </p>

      {loading ? (
        <p className="sf-muted">Searching catalog...</p>
      ) : error ? (
        <div className="sf-alert sf-alert-error">{error}</div>
      ) : matches.length === 0 ? (
        <div className="sf-card">
          <p className="sf-muted" style={{ margin: 0 }}>
            No products matched &ldquo;{query}&rdquo;. Try another keyword or SKU.
          </p>
        </div>
      ) : (
        <div className="sf-grid">
          {matches.map((product) => (
            <ProductCard key={product.id} product={product} />
          ))}
        </div>
      )}
    </StoreShell>
  );
}

export default function SearchPage() {
  return (
    <Suspense fallback={<StoreShell><p className="sf-muted">Searching...</p></StoreShell>}>
      <SearchContent />
    </Suspense>
  );
}
