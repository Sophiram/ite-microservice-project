import StripeCheckout from "./StripeCheckout";
import { StoreShell } from "@/components/StoreShell";

export const dynamic = "force-dynamic";

export default async function Checkout({ params }: { params: Promise<{ orderId: string }> }) {
  const { orderId } = await params;
  return (
    <StoreShell>
      <StripeCheckout
        key={orderId}
        orderId={orderId}
        stripeEnabled={process.env.STRIPE_STORE_SANDBOX === "1"}
      />
    </StoreShell>
  );
}
