"use client";

import React, { useEffect, useState } from "react";
import Link from "next/link";
import { usePathname, useRouter } from "next/navigation";
import { useStore } from "./StoreContext";

export function StoreShell({ children }: { children: React.ReactNode }) {
  const pathname = usePathname();
  const router = useRouter();
  const { authenticated, authLoading, user, cart, wishlist } = useStore();
  const [authError, setAuthError] = useState("");
  const [searchQuery, setSearchQuery] = useState("");
  const [menuOpen, setMenuOpen] = useState(false);

  useEffect(() => {
    const error = new URLSearchParams(window.location.search).get("authError");
    if (!error) return;
    setAuthError("Sign-in could not be completed. Please try again.");
    const url = new URL(window.location.href);
    url.searchParams.delete("authError");
    window.history.replaceState(window.history.state, "", url);
  }, []);

  const cartCount = cart.reduce((sum, item) => sum + item.quantity, 0);

  const onSearch = (e: React.FormEvent) => {
    e.preventDefault();
    const q = searchQuery.trim();
    router.push(q ? `/search?q=${encodeURIComponent(q)}` : "/products");
  };

  const navLinks = [
    { href: "/", label: "Home" },
    { href: "/products", label: "Products" },
    { href: "/categories", label: "Categories" },
    { href: "/orders", label: "Orders" },

  ];

  return (
    <div className="sf-root">
      <a href="#content" className="skip-shop">Skip to content</a>
      {authError && (
        <div className="sf-main" role="alert">
          <div className="sf-alert sf-alert-error" style={{ display: "flex", justifyContent: "space-between", gap: 12, alignItems: "center" }}>
            <span>{authError}</span>
            <button type="button" className="sf-btn" onClick={() => setAuthError("")} aria-label="Dismiss sign-in error">
              Dismiss
            </button>
          </div>
        </div>
      )}
      <header className="sf-header">
        <div className="sf-header-inner">
          <Link href="/" className="sf-brand">
            <span className="sf-brand-mark" aria-hidden="true">i</span>
            <span>ISTAD Market</span>
          </Link>

          <button
            type="button"
            className="sf-menu-toggle"
            aria-expanded={menuOpen}
            aria-controls="store-navigation"
            onClick={() => setMenuOpen((open) => !open)}
          >
            <span className="sf-menu-icon" aria-hidden="true">{menuOpen ? "×" : "☰"}</span>
            <span className="sf-sr-only">{menuOpen ? "Close menu" : "Open menu"}</span>
          </button>

          <nav id="store-navigation" className={`sf-nav ${menuOpen ? "is-open" : ""}`} aria-label="Main navigation">
            {navLinks.map((link) => {
              const active = link.href === "/" ? pathname === "/" : pathname.startsWith(link.href);
              return (
                <Link
                  key={link.href}
                  href={link.href}
                  className={`sf-nav-link ${active ? "sf-nav-link-active" : ""}`}
                  aria-current={active ? "page" : undefined}
                  onClick={() => setMenuOpen(false)}
                >
                  {link.label}
                </Link>
              );
            })}
          </nav>

          <form onSubmit={onSearch} className="sf-search">
            <input
              type="search"
              placeholder="Search products"
              value={searchQuery}
              onChange={(e) => setSearchQuery(e.target.value)}
              aria-label="Search products"
            />
            <button type="submit">Search</button>
          </form>

          <div className="sf-actions">
            <Link href="/wishlist" className="sf-pill">
              <svg aria-hidden="true" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinejoin="round"><path d="M12 21 3 12A5.5 5.5 0 0 1 12 5a5.5 5.5 0 0 1 9 7Z"/></svg><span className="sf-sr-only">Wishlist</span><b>{wishlist.length}</b>
            </Link>
            <Link href="/cart" className="sf-pill sf-pill-primary">
              <svg aria-hidden="true" width="22" height="22" viewBox="0 0 24 24" fill="none" stroke="currentColor" strokeWidth="1.7" strokeLinejoin="round"><path d="M4 7h16l1 14H3L4 7ZM8 9V6a4 4 0 1 1 8 0v3"/></svg><span className="sf-sr-only">Cart</span><b>{cartCount}</b>
            </Link>
            {authLoading ? (
              <span className="sf-muted">Loading...</span>
            ) : authenticated && user ? (
              <details className="shop-account" onKeyDown={e => { if (e.key === "Escape") e.currentTarget.open = false; }}
                onBlur={e => { if (!e.currentTarget.contains(e.relatedTarget)) e.currentTarget.open = false; }}>
                <summary>Account <span aria-hidden="true">&#8964;</span></summary>
                <div><strong>{user.username}</strong>
                  <Link href="/profile">My profile</Link><Link href="/orders">Order history</Link>
                  <Link href="/settings">Settings</Link><a href="/api/auth/logout">Sign out</a>
                </div>
              </details>
            ) : (
              <a
                href={`/api/auth/login?returnTo=${encodeURIComponent(pathname || "/")}`}
                className="sf-btn sf-btn-primary"
              >
                Sign in
              </a>
            )}
          </div>
        </div>
      </header>

      <main id="content" className="sf-main">{children}</main>

      <footer className="sf-footer">
        <div className="sf-footer-inner">
          <div>
            <Link href="/" className="sf-footer-brand"><span className="sf-brand-mark" aria-hidden="true">i</span> ISTAD Market</Link>
            <p className="sf-muted">Considered essentials for work and home.</p>

          </div>
          <div className="sf-footer-links">
            <Link href="/products">Catalog</Link>
            <Link href="/categories">Categories</Link>
            <Link href="/orders">Order History</Link>
            <Link href="/profile">Profile</Link>
            <Link href="/settings">Account Settings</Link>
            <Link href="/wishlist">Wishlist</Link>
          </div>
        </div>
      </footer>
    </div>
  );
}
