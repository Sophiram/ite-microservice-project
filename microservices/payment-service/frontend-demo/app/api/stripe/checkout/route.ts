import { NextResponse } from "next/server";
const modes = new Set(["hosted_page", "embedded_page", "form", "elements"]);

export async function POST(req: Request) {
  const body = await req.json().catch(() => null);
  if (!body || body.order_id !== "TEST-001" || !modes.has(body.ui_mode)) {
    return NextResponse.json({detail: "Invalid classroom checkout request"}, {status: 400});
  }
  const key = process.env.INTERNAL_API_KEY;
  if (!key) return NextResponse.json({detail: "Demo proxy is not configured"}, {status: 503});
  try {
    const res = await fetch(
      (process.env.PAYMENT_API_URL || "http://127.0.0.1:8000") + "/api/v1/stripe/checkout-session",
      {method: "POST", headers: {"Content-Type": "application/json", "X-Internal-API-Key": key},
        body: JSON.stringify({order_id: body.order_id, ui_mode: body.ui_mode}), cache: "no-store"}
    );
    return NextResponse.json(await res.json(), {status: res.status});
  } catch {
    return NextResponse.json({detail: "Local payment service is unavailable"}, {status: 502});
  }
}
