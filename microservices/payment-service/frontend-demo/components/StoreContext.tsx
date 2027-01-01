"use client";

import React, { createContext, useCallback, useContext, useEffect, useState } from "react";
import type { CartItem, CustomerProfile, Product, SessionUser } from "@/lib/store-types";

interface StoreContextValue {
  authenticated: boolean;
  authLoading: boolean;
  user: SessionUser | null;
  customer: CustomerProfile | null;
  cart: CartItem[];
  wishlist: Product[];
  refreshSession: () => Promise<void>;
  addToCart: (product: Product, quantity?: number) => void;
  updateCartQty: (productId: string, quantity: number) => void;
  removeFromCart: (productId: string) => void;
  clearCart: () => void;
  toggleWishlist: (product: Product) => void;
  isWishlisted: (productId: string) => boolean;
}

const StoreContext = createContext<StoreContextValue | null>(null);

const CART_KEY = "istad_store_cart_v1";
const WISHLIST_KEY = "istad_store_wishlist_v1";

export function StoreProvider({ children }: { children: React.ReactNode }) {
  const [notice, notify] = useState<{text: string} | null>(null);
  useEffect(() => {
    if (!notice) return;
    const timer = setTimeout(() => notify(null), 2400);
    return () => clearTimeout(timer);
  }, [notice]);
  const [authenticated, setAuthenticated] = useState(false);
  const [authLoading, setAuthLoading] = useState(true);
  const [user, setUser] = useState<SessionUser | null>(null);
  const [customer, setCustomer] = useState<CustomerProfile | null>(null);
  const [cart, setCart] = useState<CartItem[]>([]);
  const [wishlist, setWishlist] = useState<Product[]>([]);
  const [hydrated, setHydrated] = useState(false);

  const refreshSession = useCallback(async () => {
    setAuthLoading(true);
    try {
      const res = await fetch("/api/auth/session", { cache: "no-store" });
      if (res.ok) {
        const data = await res.json();
        setAuthenticated(Boolean(data.authenticated));
        setUser(data.user ?? null);
        setCustomer(data.customer ?? null);
      } else {
        setAuthenticated(false);
        setUser(null);
        setCustomer(null);
      }
    } catch {
      setAuthenticated(false);
      setUser(null);
      setCustomer(null);
    } finally {
      setAuthLoading(false);
    }
  }, []);

  useEffect(() => {
    try {
      const savedCart = localStorage.getItem(CART_KEY);
      if (savedCart) setCart(JSON.parse(savedCart));
      const savedWishlist = localStorage.getItem(WISHLIST_KEY);
      if (savedWishlist) setWishlist(JSON.parse(savedWishlist));
    } catch {
      // ignore invalid storage
    }
    setHydrated(true);
    void refreshSession();
  }, [refreshSession]);

  useEffect(() => {
    if (!hydrated) return;
    try {
      localStorage.setItem(CART_KEY, JSON.stringify(cart));
    } catch {
      // ignore quota errors
    }
  }, [cart, hydrated]);

  useEffect(() => {
    if (!hydrated) return;
    try {
      localStorage.setItem(WISHLIST_KEY, JSON.stringify(wishlist));
    } catch {
      // ignore quota errors
    }
  }, [wishlist, hydrated]);

  const addToCart = useCallback((product: Product, quantity = 1) => {
    notify({text: "Cart updated"});
    if (quantity <= 0 || product.availableQuantity <= 0) return;
    setCart((prev) => {
      const existing = prev.find((item) => item.product.id === product.id);
      if (existing) {
        const nextQty = Math.min(product.availableQuantity, existing.quantity + quantity);
        return prev.map((item) =>
          item.product.id === product.id ? { product, quantity: nextQty } : item
        );
      }
      return [...prev, { product, quantity: Math.min(product.availableQuantity, quantity) }];
    });
  }, []);

  const updateCartQty = useCallback((productId: string, quantity: number) => {
    if (quantity <= 0) {
      setCart((prev) => prev.filter((item) => item.product.id !== productId));
      return;
    }
    setCart((prev) =>
      prev.map((item) =>
        item.product.id === productId
          ? { ...item, quantity: Math.min(item.product.availableQuantity, quantity) }
          : item
      )
    );
  }, []);

  const removeFromCart = useCallback((productId: string) => {
    notify({text: "Item removed"});
    setCart((prev) => prev.filter((item) => item.product.id !== productId));
  }, []);

  const clearCart = useCallback(() => {
    setCart([]);
  }, []);

  const toggleWishlist = useCallback((product: Product) => {
    notify({text: "Wishlist updated"});
    setWishlist((prev) => {
      const exists = prev.some((p) => p.id === product.id);
      return exists ? prev.filter((p) => p.id !== product.id) : [...prev, product];
    });
  }, []);

  const isWishlisted = useCallback(
    (productId: string) => wishlist.some((p) => p.id === productId),
    [wishlist]
  );

  return (
    <StoreContext.Provider
      value={{
        authenticated,
        authLoading,
        user,
        customer,
        cart,
        wishlist,
        refreshSession,
        addToCart,
        updateCartQty,
        removeFromCart,
        clearCart,
        toggleWishlist,
        isWishlisted,
      }}
    >
      {children}
      <div role="status" className="shop-notice">{notice?.text}</div>
    </StoreContext.Provider>
  );
}

export function useStore() {
  const ctx = useContext(StoreContext);
  if (!ctx) throw new Error("useStore must be used within StoreProvider");
  return ctx;
}
