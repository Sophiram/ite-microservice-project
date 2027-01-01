"use client";
import "./utilities.css";
import type { Session } from "./StripeModes";
import dynamic from "next/dynamic";
const StripeModes = dynamic(() => import("./StripeModes").then((m) => m.StripeModes), {
  ssr: false,
  loading: () => <p role="status">Loading Stripe...</p>,
});
import Link from "next/link";
import { useStore } from "@/components/StoreContext";
import { formatMoney, type OrderDetail } from "@/lib/store-types";
import styles from "./checkout.module.css";
import { useCallback, useEffect, useState } from "react";
import { useSearchParams } from "next/navigation";

interface BakongAttempt {
  id: string;
  order_id: string;
  provider: "BAKONG";
  amount_minor: number;
  currency: string;
  status: string;
  provider_reference?: string | null;
  expires_at?: string | null;
  qr_url?: string | null;
}

export default function StripeCheckout({
  orderId,
  stripeEnabled,
}: {
  orderId: string;
  stripeEnabled: boolean;
}) {
  const { customer, authenticated, authLoading } = useStore();
  const [order, setOrder] = useState<OrderDetail>();
  const [failed, setFailed] = useState(false);
  const [action, setAction] = useState("");
  const path = "/orders/" + encodeURIComponent(orderId);

  const loadOrder = useCallback(async () => {
    const res = await fetch("/api/store" + path + "/details", { cache: "no-store" });
    if (!res.ok) throw new Error();
    const data: OrderDetail = await res.json();
    if (data.orderId !== orderId || !Array.isArray(data.items)) throw new Error();
    setOrder(data);
  }, [orderId, path]);

  useEffect(() => {
    if (!authenticated) return;
    let active = true;
    loadOrder().catch(() => {
      if (active) setFailed(true);
    });
    return () => {
      active = false;
    };
  }, [authenticated, loadOrder]);

  const [provider, setProvider] = useState<"BAKONG" | "STRIPE">("BAKONG");
  const [mode, setMode] = useState("elements");
  const [session, setSession] = useState<Session>();
  const [bakongAttempt, setBakongAttempt] = useState<BakongAttempt | null>(null);
  const [countdown, setCountdown] = useState(0);
  const returned = useSearchParams().has("returned");
  const [names,setNames] = useState<Record<string,string>>({});
  const [watchStripe,setWatchStripe] = useState(false);
  useEffect(()=>{
    if (!returned) return;
    setProvider("STRIPE");
    // Remove Stripe redirect parameters, including the intent secret.
    window.history.replaceState(null,"",window.location.pathname+"?returned=1");
  },[returned]);
  const productIds = JSON.stringify(order?.items.map(item=>item.productId) ?? []);
  useEffect(()=>{
    const controller = new AbortController();
    const ids:string[] = JSON.parse(productIds);
    for(const id of new Set(ids)){
      fetch("/api/store/products/"+encodeURIComponent(id),{signal:controller.signal})
        .then(async r=>r.ok ? r.json() : null)
        .then(product=>{
          if(product?.id===id && product.name) setNames(old=>({...old,[id]:product.name}));
        }).catch(()=>{ /* Keep the order reference visible if an item was removed. */ });
    }
    return ()=>controller.abort();
  },[productIds]);
  const [busy, setBusy] = useState(false);
  const [paid, setPaid] = useState(false);
  const [delayed, setDelayed] = useState(false);
  const [historyReady, setHistoryReady] = useState(false);

  useEffect(() => {
    if (!authenticated) return;
    const controller = new AbortController();
    async function restoreReceipt() {
      const res = await fetch("/api/store/payments/orders/" + encodeURIComponent(orderId), {
        cache:"no-store", signal:AbortSignal.any([controller.signal,AbortSignal.timeout(15000)])
      });
      if (!res.ok) throw new Error();
      const rows: {order_id:string; status:string; provider:"BAKONG"|"STRIPE"}[] = await res.json();
      const receipt = rows.find(row => row.order_id === orderId && row.status === "PAID");
      if (controller.signal.aborted) return;
      const active = rows.find(row=>row.status==="PENDING" || row.status==="FAILED");
      if(active?.provider==="STRIPE") {
        setProvider("STRIPE");
        if(active.status==="FAILED") setMessage("The last payment failed. Review your details and retry.");
      }
      if (receipt) {
        setProvider(receipt.provider);
        setPaid(true);
      }
      setHistoryReady(true);
    }
    restoreReceipt().catch(() => { if (!controller.signal.aborted) setFailed(true); });
    return () => controller.abort();
  }, [authenticated,orderId]);
  const [message, setMessage] = useState("");
  const [autoCheckedReturn, setAutoCheckedReturn] = useState(false);

  useEffect(() => {
    if (!bakongAttempt || bakongAttempt.status !== "PENDING" || !bakongAttempt.expires_at) {
      setCountdown(0);
      return;
    }
    const tick = () => {
      const diff = Math.max(
        0,
        Math.floor((new Date(bakongAttempt.expires_at!).getTime() - Date.now()) / 1000)
      );
      setCountdown(diff);
      if (diff === 0) {
        setBakongAttempt((prev) => (prev ? { ...prev, status: "EXPIRED" } : prev));
      }
    };
    tick();
    const id = setInterval(tick, 1000);
    return () => clearInterval(id);
  }, [bakongAttempt]);

  const verifyBakong = useCallback(
    async (silent = false) => {
      if (!silent) {
        setBusy(true);
        setAction("Checking Bakong KHQR payment...");
      }
      try {
        const res = await fetch(
          `/api/store/payments/${encodeURIComponent(orderId)}/verify?provider=BAKONG`,
          { method: "POST", cache: "no-store" }
        );
        if (!res.ok) throw new Error();
        const data = (await res.json()) as BakongAttempt;
        setBakongAttempt(data);
        if (data.status === "PAID") {
          setPaid(true);
          setMessage("Bakong KHQR payment confirmed. Order status is syncing to PAID.");
          await loadOrder().catch(() => {});
        } else if (data.status === "EXPIRED") {
          setMessage("KHQR expired. Generate a new QR code to retry.");
        }
      } catch {
        if (!silent) setMessage("Unable to verify Bakong. Check again before paying.");
      } finally {
        if (!silent) setBusy(false);
      }
    },
    [orderId, loadOrder]
  );

  useEffect(() => {
    if (provider !== "BAKONG" || !bakongAttempt || bakongAttempt.status !== "PENDING" || paid) {
      return;
    }
    const timer = setInterval(() => {
      void verifyBakong(true);
    }, 4000);
    return () => clearInterval(timer);
  }, [provider, bakongAttempt, paid, verifyBakong]);

  useEffect(() => {
    if (!paid || order?.orderStatus !== "PENDING") return;
    let active = true;
    const refresh = async () => {
      try {
        await loadOrder();
      } catch {
        if (active) setMessage("Payment confirmed, but the order status could not be refreshed yet.");
      }
    };
    let checks = 0;
    const timer = setInterval(() => {
      if (++checks >= 15) {
        clearInterval(timer);
        setDelayed(true);
      }
      if (active) void refresh();
    }, 2000);
    return () => {
      active = false;
      clearInterval(timer);
    };
  }, [paid, order?.orderStatus, loadOrder]);

  async function startBakong() {
    setBusy(true);
    setAction("Generating Bakong KHQR...");
    setMessage("");
    try {
      const res = await fetch("/api/store/payments", {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ order_id: orderId, provider: "BAKONG" }),
      });
      const data = await res.json().catch(() => ({}));
      if (!res.ok) {
        setMessage(data.detail || `Bakong checkout failed (HTTP ${res.status}).`);
        return;
      }
      setBakongAttempt(data as BakongAttempt);
      if (data.status === "PAID") {
        setPaid(true);
        setMessage("Bakong KHQR payment already confirmed.");
      }
    } catch {
      setMessage("Unable to connect to Payment Service for Bakong KHQR.");
    } finally {
      setBusy(false);
    }
  }

  async function checkout(verify: boolean) {
    setAction(verify ? "Checking payment..." : "Opening Stripe...");
    setBusy(true);
    setMessage("");
    try {
      const res = await fetch(
        verify
          ? `/api/store/payments/${encodeURIComponent(orderId)}/verify?provider=STRIPE`
          : "/api/store/payments",
        {
          method: "POST",
          signal: AbortSignal.timeout(20000),
          headers: { "Content-Type": "application/json" },
          body: verify
            ? undefined
            : JSON.stringify({ order_id: orderId, provider: "STRIPE", ui_mode: mode }),
        }
      );
      if (res.status === 401) {
        setMessage("Sign in to continue.");
        return;
      }
      if (res.status === 404 && verify) {
        setMessage("No checkout session found for this order.");
        return;
      }
      const data = await res.json().catch(() => ({}));
      if (data.detail?.code === "active_checkout") {
        setMode(data.detail.mode);
        setMessage(
          "An existing Stripe session is open. Continue with " +
            data.detail.mode +
            " or use another pending order."
        );
        return;
      }
      if (res.status === 409) {
        setMessage(typeof data.detail==="string" ? data.detail : "Review your order before continuing.");
        await loadOrder().catch(()=>{});
        return;
      }
      if (res.status === 503) {
        setMessage("Payment service unavailable. Please try again later.");
        return;
      }
      if (res.status === 422) {
        setMessage(
          data.detail === "Amount below Stripe minimum"
            ? "Order amount is below the Stripe minimum."
            : "Stripe checkout parameters were rejected."
        );
        return;
      }
      if (res.status === 502) {
        setMessage(
          data.detail === "Stripe authentication failed"
            ? "Stripe rejected the sandbox credentials."
            : "The payment service could not complete the Stripe request."
        );
        return;
      }
      if (!res.ok) {
        setMessage("Checkout request failed (HTTP " + res.status + "). Please check your order.");
        return;
      }
      if (
        !verify &&
        data.sandbox === true &&
        data.client_secret &&
        data.publishable_key?.startsWith("pk_test_")
      ) {
        setSession(data);
        return;
      }
      if (!res.ok || data.sandbox !== true) throw new Error();
      setWatchStripe(data.status==="PENDING");
      if (["FAILED","CANCELLED","EXPIRED"].includes(data.status)) setSession(undefined);
      if (data.status === "PAID") {
        setPaid(true);
        setMessage("Stripe confirmed this test payment and queued Order Service update.");
        await loadOrder().catch(() => {});
      } else if (
        !verify &&
        data.checkout_url &&
        new URL(data.checkout_url).origin === "https://checkout.stripe.com"
      ) {
        window.location.assign(data.checkout_url);
      } else {
        setMessage(
          data.status === "FAILED" ? "Payment failed. Check your details and try again." :
          data.status === "CANCELLED" ? "Payment cancelled. Start again." :
          data.status === "EXPIRED" ? "Checkout expired. Start again." : "Test payment pending."
        );
      }
    } catch (err) {
      setMessage(
        err instanceof Error && err.name === "TimeoutError"
          ? "The request timed out. Check payment status before trying again."
          : "Checkout connection interrupted. Check payment status before retrying."
      );
    } finally {
      setBusy(false);
    }
  }

  useEffect(() => {
    if (returned && order && order.orderStatus === "PENDING" && !autoCheckedReturn && !paid) {
      setAutoCheckedReturn(true);
      void checkout(true);
    }
  });

  useEffect(()=>{
    if(!watchStripe || paid) return;
    let stopped=false;
    let tries=0;
    const timer=setInterval(async()=>{
      if(++tries>20){clearInterval(timer);return;}
      try {
        const r=await fetch("/api/store/payments/orders/"+encodeURIComponent(orderId),{cache:"no-store"});
        if(!r.ok) return;
        const rows:{status:string;provider:string}[]=await r.json();
        if(stopped) return;
        const current=rows.find(row=>row.provider==="STRIPE");
        if(current?.status==="PAID"){
          setPaid(true);
          setMessage("Stripe test payment confirmed.");
          await loadOrder();
        } else if(current && ["FAILED","CANCELLED","EXPIRED"].includes(current.status)){
          setWatchStripe(false);
          setSession(undefined);
          setMessage("Payment did not complete. Please try again.");
        }
      } catch { /* Manual status check remains available. */ }
    },3000);
    return ()=>{stopped=true;clearInterval(timer);};
  },[watchStripe,paid,orderId,loadOrder]);

  if (authLoading) return <p role="status">Loading checkout...</p>;
  if (!authenticated) {
    return (
      <Link href={`/api/auth/login?returnTo=/checkout/${encodeURIComponent(orderId)}`}>
        Sign in to check out
      </Link>
    );
  }
  if (failed) {
    return (
      <p role="alert">
        Order unavailable. <Link href="/orders">Back to orders</Link>
      </p>
    );
  }
  if (!order || !historyReady) return <p role="status">Loading your order...</p>;

  const pending = order.orderStatus === "PENDING";
  const mm = String(Math.floor(countdown / 60)).padStart(2, "0");
  const ss = String(countdown % 60).padStart(2, "0");

  return (
    <>
      <Link href={path}>&larr; View order</Link>
      <h1>Checkout</h1>
      <div className={styles.grid}>
        <section className={styles.panel}>
          {paid || !pending ? <h2>Payment status</h2> : <>
          <h2>Choose how to pay</h2>

          <button
            type="button"
            className={styles.choice+" pay:w-full pay:text-left pay:cursor-pointer"}
            aria-pressed={provider === "BAKONG"}
            data-selected={provider === "BAKONG" && pending}
            onClick={() => {
              setProvider("BAKONG");
              setMessage("");
            }}
            disabled={!pending || busy}
          >
            <div>
              <strong>Bakong KHQR</strong>
              <small>Scan dynamic KHQR with a banking app</small>
            </div>
            <span>KHQR</span>
          </button>

          <button
            type="button"
            className={styles.choice+" pay:w-full pay:text-left pay:cursor-pointer"}
            aria-pressed={provider === "STRIPE"}
            data-selected={provider === "STRIPE" && pending}
            onClick={() => {
              setProvider("STRIPE");
              setMessage("");
            }}
            disabled={!pending || busy}
          >
            <div>
              <strong>Stripe</strong>
              <small>Elements, Form, Embedded, or Hosted Checkout</small>
            </div>
            <span>{stripeEnabled ? "Sandbox" : "Unavailable"}</span>
          </button>

          </>}
          {!pending || paid ? (
            <div style={{ marginTop: 16 }}>
              <p>
                {paid
                  ? order.orderStatus === "PAID"
                    ? "Payment completed! View your order result or order history."
                    : delayed
                      ? "Payment confirmed. Order update delayed. Do not pay again. Check Order History later."
                      : "Payment confirmed. Updating your order. Do not pay again."
                  : `Order status is ${order.orderStatus}.`}
              </p>
              <div className={styles.actions}>
                <Link href={`/orders/${encodeURIComponent(orderId)}/result`} className="sf-btn sf-btn-primary">
                  View Order Result
                </Link>
                <Link href="/orders" className="sf-btn">
                  Order History
                </Link>
              </div>
            </div>
          ) : provider === "BAKONG" ? (
            <div style={{ marginTop: 16 }}>
              {!bakongAttempt || bakongAttempt.status !== "PENDING" ? (
                <div className={styles.actions}>
                  <button
                    type="button"
                    className="sf-btn sf-btn-primary"
                    disabled={busy}
                    onClick={startBakong}
                  >
                    {bakongAttempt?.status === "EXPIRED"
                      ? "Generate New Bakong QR"
                      : "Generate Bakong KHQR"}
                  </button>
                </div>
              ) : (
                <div style={{ textAlign: "center", padding: 16, border: "1px dashed #cbd5e1", borderRadius: 12 }}>
                  <div style={{ marginBottom: 8 }}>
                    <strong>Amount: {formatMoney(bakongAttempt.amount_minor / 100, bakongAttempt.currency)}</strong>
                    {" · "}
                    <span className="sf-badge sf-badge-warning">Expires in {mm}:{ss}</span>
                  </div>
                  <img
                    src={`/api/store/payments/${bakongAttempt.id}/qr`}
                    alt="Bakong KHQR"
                    width={240}
                    height={240}
                    style={{ borderRadius: 10 }}
                  />
                  <div className={styles.actions} style={{ justifyContent: "center" }}>
                    <button
                      type="button"
                      className="sf-btn sf-btn-primary"
                      disabled={busy}
                      onClick={() => verifyBakong(false)}
                    >
                      Check Bakong Payment
                    </button>

                  </div>
                </div>
              )}
              <div role="status" style={{ marginTop: 12 }}>
                {busy ? action : message}
              </div>
            </div>
          ) : !stripeEnabled ? (
            <p role="status">Stripe sandbox is unavailable for this order.</p>
          ) : (
            <>
              <label>
                Stripe checkout
                <select
                  value={mode}
                  onChange={(e) => {
                    setMode(e.target.value);
                    setMessage("");
                  }}
                  disabled={busy || !!session || paid}
                  style={{
                    display: "block",
                    width: "100%",
                    padding: 12,
                    marginBlock: 12,
                    borderRadius: 10,
                    border: "1px solid #cbd5e1",
                  }}
                >
                  <option value="elements">Elements - Pay here</option>
                  <option value="form">Form - Stripe checkout form</option>
                  <option value="embedded_page">Embedded - Full Stripe checkout</option>
                  <option value="hosted_page">Hosted - Go to Stripe</option>
                </select>
              </label>
              <p>Stripe Sandbox &middot; Test details only</p>
              {session && !paid && (
                <StripeModes
                  session={session}
                  email={customer?.email || ""}
                  done={() => void checkout(true)}
                />
              )}
              {returned && !paid && <p>Check payment status to confirm the result.</p>}
              <div role="status">{busy ? action : message}</div>
              {!paid && (
                <div className={styles.actions}>
                  {!session && (
                    <button
                      className="sf-btn sf-btn-primary"
                      disabled={busy}
                      onClick={() => checkout(false)}
                    >
                      {mode === "hosted_page" ? "Continue to Stripe" : "Load payment methods"}
                    </button>
                  )}
                  <button className="sf-btn" disabled={busy} onClick={() => checkout(true)}>
                    Check payment status
                  </button>
                </div>
              )}
            </>
          )}
        </section>

        <aside className={styles.panel}>
          <h2>Order summary</h2>
          <small>Order #{order.orderId}</small>
          <p>{customer && [customer.givenName, customer.familyName].join(" ")}</p>
          {paid && <p role="status" className="sf-badge sf-badge-success">
            {provider === "STRIPE" ? "Stripe Sandbox" : "Bakong KHQR"} - PAID
          </p>}
          <div>Order status <span className="sf-badge">{order.orderStatus}</span></div>
          {order.items.map((item, i) => (
            <div className={styles.line} key={i}>
              <span>
                <strong className="pay:block pay:mb-1 pay:break-words">
                  {names[item.productId] || "Item "+(i+1)+" / "+item.productId.slice(0,8)}
                </strong>
                {item.quantity} &times; {formatMoney(item.price, order.currency)}
              </span>
              <strong>{formatMoney(item.subTotal, order.currency)}</strong>
            </div>
          ))}
          <div className={styles.line}>
            <strong>Total</strong>
            <strong>{formatMoney(order.totalAmount, order.currency)}</strong>
          </div>
        </aside>
      </div>
    </>
  );
}
