import { NextResponse } from "next/server";
import { CUSTOMER_API, getActiveSession } from "@/lib/iam-auth";

export async function GET() {
  const session = await getActiveSession();
  if (!session) {
    return NextResponse.json({ authenticated: false, user: null, customer: null });
  }

  let customer: Record<string, unknown> | null = null;
  try {
    const res = await fetch(`${CUSTOMER_API}/me`, {
      headers: { Authorization: `Bearer ${session.accessToken}` },
      cache: "no-store",
      redirect: "manual",
    });
    if (res.ok) {
      customer = (await res.json()) as Record<string, unknown>;
    }
  } catch {
    customer = null;
  }

  return NextResponse.json({
    authenticated: true,
    user: session.user,
    customer,
  });
}
