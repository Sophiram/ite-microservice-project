import { NextRequest, NextResponse } from "next/server";
import {
  APP_BASE_URL,
  IAM_CLIENT_ID,
  exchangeToken,
  deleteSession,
  PKCE_COOKIE,
  SESSION_COOKIE,
  createSession,
  decodePkceCookie,
  extractSessionUser,
  verifyIamJwt,
} from "@/lib/iam-auth";

function authErrorRedirect(origin: string, message: string): NextResponse {
  const url = new URL("/", origin);
  url.searchParams.set("authError", message);
  const response = NextResponse.redirect(url);
  response.cookies.delete(PKCE_COOKIE);
  response.headers.set("Cache-Control", "no-store");
  return response;
}

export async function GET(request: NextRequest) {
  const origin = APP_BASE_URL;
  const code = request.nextUrl.searchParams.get("code");
  const state = request.nextUrl.searchParams.get("state");
  const pkce = decodePkceCookie(request.cookies.get(PKCE_COOKIE)?.value);
  if (!state || !pkce || pkce.state !== state) {
    return authErrorRedirect(origin, "invalid_oauth_state");
  }
  if (!code || request.nextUrl.searchParams.has("error")) {
    return authErrorRedirect(origin, "iam_authorization_denied");
  }
  const redirectUri = `${origin}/api/auth/callback`;

  const body = new URLSearchParams({
    grant_type: "authorization_code",
    client_id: IAM_CLIENT_ID,
    code,
    redirect_uri: redirectUri,
    code_verifier: pkce.verifier,
  });

  let tokenRes: Response;
  try {
    tokenRes = await exchangeToken(body);
  } catch {
    return authErrorRedirect(origin, "iam_token_endpoint_unavailable");
  }
  if (tokenRes.status >= 300 && tokenRes.status < 400) {
    return authErrorRedirect(origin, "iam_token_redirect");
  }
  if (!tokenRes.ok) {
    return authErrorRedirect(origin, `token_exchange_failed_${tokenRes.status}`);
  }

  const contentType = tokenRes.headers.get("content-type") || "";
  if (!contentType.toLowerCase().includes("application/json")) {
    console.error(`IAM token endpoint returned non-JSON content (${tokenRes.status}, ${contentType || "no content type"})`);
    return authErrorRedirect(origin, "iam_invalid_token_response");
  }

  let tokens: {
    access_token?: string;
    refresh_token?: string;
    id_token?: string;
    expires_in?: number;
  };
  try {
    tokens = (await tokenRes.json()) as typeof tokens;
  } catch {
    return authErrorRedirect(origin, "iam_invalid_token_response");
  }
  if (!tokens || typeof tokens.access_token !== "string" || !tokens.access_token) {
    console.error("IAM token response is missing an access token");
    return authErrorRedirect(origin, "iam_invalid_token_response");
  }

  try {
    const accessClaims = await verifyIamJwt(tokens.access_token);
    if (!tokens.id_token) throw new Error("Missing ID token");
    const idClaims = await verifyIamJwt(tokens.id_token);
    const audiences = Array.isArray(idClaims.aud) ? idClaims.aud : [idClaims.aud];
    if (!audiences.includes(IAM_CLIENT_ID) ||
        ((audiences.length > 1 || idClaims.azp !== undefined) && idClaims.azp !== IAM_CLIENT_ID) ||
        idClaims.nonce !== pkce.nonce || idClaims.sub !== accessClaims.sub) {
      throw new Error("OIDC binding failed");
    }
    const user = extractSessionUser(accessClaims, idClaims);
    deleteSession(request.cookies.get(SESSION_COOKIE)?.value);
    const session = createSession({
      accessToken: tokens.access_token,
      refreshToken: tokens.refresh_token,
      idToken: tokens.id_token,
      expiresAt: Date.now() + (tokens.expires_in ?? 900) * 1000,
      user,
    });

    const response = NextResponse.redirect(`${origin}${pkce.returnTo}`);
    response.headers.set("Cache-Control", "no-store");
    response.cookies.delete(PKCE_COOKIE);
    response.cookies.set(SESSION_COOKIE, session.id, {
      httpOnly: true,
      secure: origin.startsWith("https://"),
      sameSite: "lax",
      path: "/",
      maxAge: 60 * 60 * 8,
    });
    return response;
  } catch {
    return authErrorRedirect(origin, "iam_token_validation_failed");
  }
}
