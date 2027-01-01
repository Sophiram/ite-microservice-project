import { NextResponse } from "next/server";

export async function GET(req: Request) {
  const session = new URL(req.url).searchParams.get("session_id") || "";
  if (!/^cs_test_[A-Za-z0-9_]+$/.test(session)) {
    return NextResponse.json({detail: "Invalid classroom session identifier"}, {status: 400});
  }
  const key = process.env.INTERNAL_API_KEY;
  if (!key) return NextResponse.json({detail: "Demo proxy is not configured"}, {status: 503});
  try {
    const res = await fetch(
      (process.env.PAYMENT_API_URL || "http://127.0.0.1:8000") + "/api/v1/stripe/checkout-session/" + encodeURIComponent(session),
      {headers: {"X-Internal-API-Key": key}, cache: "no-store"}
    );
    return NextResponse.json(await res.json(), {status: res.status});
  } catch {
    return NextResponse.json({detail: "Local payment service unavailable"}, {status: 502});
  }
}
