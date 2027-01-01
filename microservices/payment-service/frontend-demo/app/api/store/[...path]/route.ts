import { NextRequest, NextResponse } from "next/server";
import { GATEWAY_URL, IAM_ISSUER, getActiveSession } from "@/lib/iam-auth";

const PRODUCT_SERVICE_URL = (process.env.PRODUCT_SERVICE_URL || "http://localhost:9093").replace(/\/$/, "");
const ORDER_SERVICE_URL = (process.env.ORDER_SERVICE_URL || "http://localhost:9092").replace(/\/$/, "");
const PAYMENT_API_URL = (process.env.PAYMENT_API_URL || "http://127.0.0.1:8000").replace(/\/$/, "");

const UUID_RE = "[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}";

function resolveTarget(
  method: string,
  path: string
): { url: string; requireAuth: boolean } | null {
  // Public product catalog endpoints
  if (method === "GET" && path === "products") {
    return { url: `${PRODUCT_SERVICE_URL}/api/products`, requireAuth: false };
  }
  if (method === "GET" && new RegExp(`^products/${UUID_RE}$`, "i").test(path)) {
    return { url: `${PRODUCT_SERVICE_URL}/api/${path}`, requireAuth: false };
  }

  // Customer endpoints
  if ((method === "GET" && path === "customers/me") || (method === "POST" && path === "customers")) {
    return { url: `${GATEWAY_URL}/customer-service/api/${path}`, requireAuth: true };
  }
  if (method === "PUT" && new RegExp(`^customers/${UUID_RE}$`, "i").test(path)) {
    return { url: `${GATEWAY_URL}/customer-service/api/${path}`, requireAuth: true };
  }

  // Order endpoints (routed via API Gateway unless DIRECT_ORDER_API=1)
  const orderBase =
    process.env.DIRECT_ORDER_API === "1"
      ? `${ORDER_SERVICE_URL}/api`
      : `${GATEWAY_URL}/order-service/api`;
  if (
    (method === "GET" && path === "orders") ||
    (method === "POST" && path === "orders") ||
    (method === "GET" && new RegExp(`^orders/${UUID_RE}(/details)?$`, "i").test(path))
  ) {
    return { url: `${orderBase}/${path}`, requireAuth: true };
  }

  // FastAPI Payment endpoints (Section C)
  if (
    (method === "POST" && path === "payments") ||
    (method === "GET" && new RegExp(`^payments/orders/${UUID_RE}$`, "i").test(path)) ||
    (method === "GET" && new RegExp(`^payments/${UUID_RE}(/qr)?$`, "i").test(path)) ||
    (method === "POST" && new RegExp(`^payments/${UUID_RE}/verify$`, "i").test(path))
  ) {
    return { url: `${PAYMENT_API_URL}/api/${path}`, requireAuth: true };
  }

  // IAM Account management endpoints
  if (
    (method === "GET" && path === "iam/me") ||
    (method === "PATCH" && path === "iam/me") ||
    (method === "PUT" && path === "iam/me/password") ||
    (method === "GET" && path === "iam/me/user-sessions") ||
    (method === "DELETE" && path === "iam/me/user-sessions") ||
    (method === "DELETE" && /^iam\/me\/user-sessions\/[^/]+$/.test(path)) ||
    (method === "GET" && path === "iam/me/login-history") ||
    (method === "GET" && path === "iam/me/connected-apps") ||
    (method === "DELETE" && /^iam\/me\/connected-apps\/[^/]+$/.test(path))
  ) {
    const iamPath = path.replace(/^iam\//, "");
    return { url: `${IAM_ISSUER}/api/${iamPath}`, requireAuth: true };
  }

  return null;
}

async function handle(request: NextRequest, context: { params: Promise<{ path: string[] }> }) {
  const { path: segments } = await context.params;
  const relPath = segments.join("/");
  const target = resolveTarget(request.method, relPath);
  if (!target) {
    return NextResponse.json({ message: "Unsupported store route" }, { status: 404 });
  }

  const headers: Record<string, string> = { Accept: "application/json" };
  // Anonymous browsing uses Product's existing public catalogue. Authenticated
  // requests use the Gateway and must pass its bearer filter.
  if (!target.requireAuth && relPath.startsWith("products")) {
    const session = await getActiveSession();
    if (session) {
      target.url = GATEWAY_URL + "/product-service/api/" + relPath;
      headers.Authorization = "Bearer " + session.accessToken;
    }
  }
  if (target.requireAuth) {
    const session = await getActiveSession();
    if (!session) {
      return NextResponse.json({ message: "Authentication required" }, { status: 401 });
    }
    headers["Authorization"] = `Bearer ${session.accessToken}`;
  }

  let body: string | undefined;
  if (request.method === "POST" || request.method === "PUT" || request.method === "PATCH") {
    body = await request.text();
    headers["Content-Type"] = request.headers.get("content-type") || "application/json";
  }

  const query = request.nextUrl.search;
  try {
    const upstream = await fetch(`${target.url}${query}`, {
      method: request.method,
      headers,
      body,
      cache: "no-store",
      redirect: "manual",
    });

    if (upstream.status >= 300 && upstream.status < 400) {
      return NextResponse.json({ message: "Upstream authentication required" }, { status: 401 });
    }

    const contentType = upstream.headers.get("content-type") || "application/json";
    const buf = await upstream.arrayBuffer();
    return new NextResponse(buf, {
      status: upstream.status,
      headers: {
        "Content-Type": contentType,
        "Cache-Control": "no-store",
      },
    });
  } catch {
    return NextResponse.json(
      { message: "Upstream microservice is unreachable" },
      { status: 503 }
    );
  }
}

export const GET = handle;
export const POST = handle;
export const PUT = handle;
export const PATCH = handle;
export const DELETE = handle;
