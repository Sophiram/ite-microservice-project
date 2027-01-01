import Link from "next/link";
export function Skeleton({ label }: { label: string }) {
  return <div className="shop-loading" role="status"><span className="sf-sr-only">{label}</span>
    {[1,2,3].map(n => <div key={n} className="sf-skeleton" />)}
  </div>;
}
export function EmptyShelf({ message }: { message: string }) {
  return <section className="sf-card empty-shelf"><p>{message}</p>
    <Link className="sf-btn sf-btn-primary" href="/products">Browse products</Link>
  </section>;
}
