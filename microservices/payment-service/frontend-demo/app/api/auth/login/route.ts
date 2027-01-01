import { randomBytes } from "node:crypto";
import { NextRequest, NextResponse } from "next/server";
import {
  APP_BASE_URL,
  IAM_CLIENT_ID,
  IAM_ISSUER,
  IAM_SCOPES,
  PKCE_COOKIE,
  encodePkceCookie,
  generatePkcePair,
  sanitizeReturnTo,
} from "@/lib/iam-auth";

export async function GET(request: NextRequest) {
  if (request.headers.get("host") !== new URL(APP_BASE_URL).host) {
    const canonical = new URL("/api/auth/login", APP_BASE_URL);
    canonical.search = request.nextUrl.search;
    return NextResponse.redirect(canonical);
  }
  const { verifier, challenge, state } = generatePkcePair();
  const returnTo = sanitizeReturnTo(request.nextUrl.searchParams.get("returnTo"));
  const origin = APP_BASE_URL;
  const nonce = randomBytes(24).toString('base64url');
  const redirectUri = `${origin}/api/auth/callback`;

  const authorizeUrl = new URL(`${IAM_ISSUER}/oauth2/authorize`);
  authorizeUrl.searchParams.set("response_type", "code");
  authorizeUrl.searchParams.set("client_id", IAM_CLIENT_ID);
  authorizeUrl.searchParams.set("redirect_uri", redirectUri);
  authorizeUrl.searchParams.set("scope", IAM_SCOPES);
  authorizeUrl.searchParams.set("state", state);
  authorizeUrl.searchParams.set("nonce", nonce);
  authorizeUrl.searchParams.set("code_challenge", challenge);
  authorizeUrl.searchParams.set("code_challenge_method", "S256");

  const response = NextResponse.redirect(authorizeUrl.toString());
  response.cookies.set(
    PKCE_COOKIE,
    encodePkceCookie({ state, verifier, nonce, returnTo, expiresAt: Date.now() + 600_000 }),
    {
      httpOnly: true,
      secure: origin.startsWith("https://"),
      sameSite: "lax",
      path: "/",
      maxAge: 600,
    }
  );
  return response;
}
