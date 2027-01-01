"use client";

import { useState } from "react";
import type { Product } from "@/lib/store-types";

const photos: { match: RegExp; src: string }[] = [
  { match: /lamp|light/i, src: "/catalog/0.jpg" },
  { match: /notebook|journal|paper|book/i, src: "/catalog/1.jpg" },
  { match: /headphone|audio|speaker/i, src: "/catalog/2.jpg" },
  { match: /plant|flower|garden/i, src: "/catalog/3.jpg" },
  { match: /keyboard|mouse|computer|laptop|tech/i, src: "/catalog/4.jpg" },
  { match: /mug|cup|coffee/i, src: "/catalog/5.jpg" },
];

export function productImageUrl(product: Pick<Product, "name" | "sku" | "gallery">): string {
  const cover = product.gallery?.[0];
  if (cover && /^\/catalog\/[\w-]+\.(jpg|png|webp|avif)$/.test(cover)) return cover;
  const identity = `${product.name} ${product.sku}`;
  return photos.find(({ match }) => match.test(identity))?.src
    ?? "/catalog/6.jpg";
}

export function ProductImage({
  product,
  className = "",
}: {
  product: Pick<Product, "name" | "sku" | "gallery">;
  className?: string;
}) {
  const [failed, setFailed] = useState(false);
  const [loaded, setLoaded] = useState(false);

  return (
    <div className={`sf-product-media ${className}`}>
      {(!loaded || failed) && (
        <div
          className="sf-product-fallback"
          aria-hidden={!failed || undefined}
          aria-label={failed ? `Image unavailable for ${product.name}` : undefined}
        >
          <span>{product.name.slice(0, 1).toUpperCase()}</span>
          <small>{product.sku}</small>
        </div>
      )}
      {!failed && (
        <img
          className={loaded ? "is-loaded" : ""}
          src={productImageUrl(product)}
          alt={product.name}
          loading="lazy" decoding="async"
          onLoad={() => setLoaded(true)}
          onError={() => setFailed(true)}
        />
      )}
    </div>
  );
}
