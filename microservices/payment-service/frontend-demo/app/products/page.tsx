"use client";
import { Skeleton } from "@/components/Feedback";

import React, { useEffect, useMemo, useState } from "react";
import { StoreShell } from "@/components/StoreShell";
import { ProductCard } from "@/components/ProductCard";
import { deriveCategory, type Product } from "@/lib/store-types";

export default function ProductsPage() {
  const [products, setProducts] = useState<Product[]>([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);
  const [selectedCategory, setSelectedCategory] = useState("ALL");
  const [limit, setLimit] = useState(12);
  const [sortBy, setSortBy] = useState<"name" | "price-asc" | "price-desc">("name");
  const [inStockOnly, setInStockOnly] = useState(false);
  useEffect(() => setLimit(12), [selectedCategory, inStockOnly]);

  useEffect(() => {
    let active = true;
    (async () => {
      try {
        const res = await fetch("/api/store/products", { cache: "no-store" });
        if (!res.ok) throw new Error("Unable to load items. Please try again.");
        const data = (await res.json()) as Product[];
        if (active) setProducts(Array.isArray(data) ? data : []);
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

  const categories = useMemo(
    () => ["ALL", ...Array.from(new Set(products.map(deriveCategory)))],
    [products]
  );

  const visible = useMemo(() => {
    const filtered = products.filter((p) => {
      if (selectedCategory !== "ALL" && deriveCategory(p) !== selectedCategory) return false;
      if (inStockOnly && (p.availableQuantity <= 0 || p.status !== "ACTIVE")) return false;
      return true;
    });
    return [...filtered].sort((a, b) => {
      if (sortBy === "price-asc") return a.unitPrice - b.unitPrice;
      if (sortBy === "price-desc") return b.unitPrice - a.unitPrice;
      return a.name.localeCompare(b.name);
    });
  }, [products, selectedCategory, inStockOnly, sortBy]);

  return (
    <StoreShell>
      <div style={{ display: "flex", justifyContent: "space-between", alignItems: "center", flexWrap: "wrap", gap: 12, marginBottom: 20 }}>
        <div>
          <h1 style={{ margin: 0 }}>Products</h1>
          <p className="sf-muted" style={{ margin: "4px 0 0" }}>
            Find everyday essentials by category, availability or price.
          </p>
        </div>

        <div style={{ display: "flex", gap: 10, flexWrap: "wrap", alignItems: "center" }}>
          <select
            className="sf-select"
            style={{ width: "auto" }}
            value={selectedCategory}
            onChange={(e) => setSelectedCategory(e.target.value)}
            aria-label="Filter by category"
          >
            {categories.map((cat) => (
              <option key={cat} value={cat}>
                {cat === "ALL" ? "All Categories" : cat}
              </option>
            ))}
          </select>

          <select
            className="sf-select"
            style={{ width: "auto" }}
            value={sortBy}
            onChange={(e) => setSortBy(e.target.value as "name" | "price-asc" | "price-desc")}
            aria-label="Sort products"
          >
            <option value="name">Sort: Name</option>
            <option value="price-asc">Price: Low to High</option>
            <option value="price-desc">Price: High to Low</option>
          </select>

          <label style={{ display: "inline-flex", alignItems: "center", gap: 6, fontSize: "0.88rem" }}>
            <input
              type="checkbox"
              checked={inStockOnly}
              onChange={(e) => setInStockOnly(e.target.checked)}
            />
            In stock only
          </label>
        </div>
      </div>

      {loading ? (
        <Skeleton label="Loading products..." />
      ) : error ? (
        <div className="sf-alert sf-alert-error">{error}</div>
      ) : visible.length === 0 ? (
        <div className="sf-card">
          <p className="sf-muted" style={{ margin: 0 }}>No products match the selected filters.</p>
        </div>
      ) : (
        <div className="sf-grid">
          {visible.slice(0, limit).map((product) => (
            <ProductCard key={product.id} product={product} />
          ))}
        </div>
      )}
      {visible.length > limit && <button className="sf-btn shop-more" onClick={() => setLimit(n => n + 12)}>Show more ({visible.length - limit} remaining)</button>}
    </StoreShell>
  );
}
