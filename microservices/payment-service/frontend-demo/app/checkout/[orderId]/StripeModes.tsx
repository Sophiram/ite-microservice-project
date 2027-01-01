"use client";
import {useMemo,useState} from "react";
import {loadStripe} from "@stripe/stripe-js/pure";
import {EmbeddedCheckout,EmbeddedCheckoutProvider,Elements as IntentProvider,PaymentElement as IntentElement,useStripe,useElements} from "@stripe/react-stripe-js";
import {CheckoutElementsProvider, CheckoutFormProvider, CheckoutForm, PaymentElement, useCheckoutElements, useCheckoutForm} from "@stripe/react-stripe-js/checkout";

export type Session = {ui_mode:string; client_secret:string; publishable_key:string};
type Finish = {done:()=>void};
const appearance = {variables:{colorPrimary:"#2056c7",colorText:"#102344",borderRadius:"12px"}};

function IntentForm({done,email}:Finish & {email:string}) {
  const stripe = useStripe();
  const elements = useElements();
  const [busy,setBusy] = useState(false);
  const [ready,setReady] = useState(false);
  const [error,setError] = useState("");
  return <form className="pay:grid pay:gap-4" onSubmit={async event=>{
    event.preventDefault();
    if(!stripe || !elements || busy || !ready) return;
    setBusy(true);
    setError("");
    try {
      const result = await stripe.confirmPayment({
        elements,
        confirmParams:{return_url:window.location.origin+window.location.pathname+"?returned=1"},
        redirect:"if_required"
      });
      if(result.error) setError(result.error.message || "Payment failed. Check your details.");
      else done();
    } catch {
      setError("Connection interrupted. Check payment status before retrying.");
    } finally {setBusy(false);}
  }}>
    {!ready && !error && <p role="status">Loading payment methods...</p>}
    <IntentElement options={{layout:"accordion",defaultValues:{billingDetails:{email}}}}
      onReady={()=>setReady(true)}
      onLoadError={()=>setError("Stripe could not load. Reload to resume your payment.")}/>
    {error && <p role="alert" className="pay:text-red-700">{error}</p>}
    <button className="sf-btn sf-btn-primary" disabled={!stripe || !ready || busy}>
      {busy?"Confirming...":"Confirm test payment"}
    </button>
  </form>;
}

function Form({done}:Finish) {
  const state = useCheckoutForm();
  const [error,setError] = useState("");
  if(state.type==="loading") return <p>Loading Stripe form...</p>;
  if(state.type==="error") return <p role="alert">{state.error.message}</p>;
  return <><CheckoutForm onConfirm={async formConfirmEvent=>{
    try {
      const result = await state.checkout.confirm({formConfirmEvent});
      if(result.type==="error") setError(result.error.message); else done();
    } catch {setError("Check your payment status before trying again.");}
  }}/><p role="alert">{error}</p></>;
}

function Elements({done,email}:Finish & {email:string}) {
  const state = useCheckoutElements();
  const [busy,setBusy] = useState(false);
  const [error,setError] = useState("");
  const [address,setAddress] = useState(email);
  if(state.type==="loading") return <p>Loading payment methods...</p>;
  if(state.type==="error") return <p role="alert">{state.error.message}</p>;
  return <form onSubmit={async event=>{
    event.preventDefault();
    if(busy) return;
    setBusy(true);
    try {
      const result = await state.checkout.confirm({email:address});
      if(result.type==="error") setError(result.error.message); else done();
    } catch {setError("Check your payment status before trying again.");}
    finally {setBusy(false);}
  }}>
    <label>Email<input type="email" autoComplete="email" required value={address}
      style={{display:"block",width:"100%",padding:12,border:"1px solid #cbd5e1",borderRadius:10,marginBlock:12}}
      onChange={e=>setAddress(e.target.value)}/></label>
    <PaymentElement options={{layout:"accordion"}}/>
    <p role="alert">{error}</p>
    <button disabled={busy} className="sf-btn sf-btn-primary">{busy?"Confirming...":"Confirm test payment"}</button>
  </form>;
}

export function StripeModes({session,email,done}:Finish & {session:Session; email:string}) {
  const [failed,setFailed] = useState(false);
  const stripe = useMemo(()=>loadStripe(session.publishable_key).catch(()=>{setFailed(true);return null;}),[session.publishable_key]);
  const clientSecret = session.client_secret;
  if(failed) return <p role="alert">Stripe.js failed to load. Check browser permissions and network.</p>;
  if(session.ui_mode==="elements" && clientSecret.startsWith("pi_"))
    return <IntentProvider key={clientSecret} stripe={stripe} options={{clientSecret,appearance}}>
      <IntentForm email={email} done={done}/>
    </IntentProvider>;
  if(session.ui_mode==="embedded_page") return <EmbeddedCheckoutProvider stripe={stripe} options={{clientSecret,onComplete:done}}>
    <EmbeddedCheckout/>
  </EmbeddedCheckoutProvider>;
  if(session.ui_mode==="form") return <CheckoutFormProvider stripe={stripe} options={{clientSecret,appearance}}>
    <Form done={done}/>
  </CheckoutFormProvider>;
  return <CheckoutElementsProvider stripe={stripe} options={{clientSecret,elementsOptions:{appearance}}}>
    <Elements email={email} done={done}/>
  </CheckoutElementsProvider>;
}
