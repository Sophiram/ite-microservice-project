import { NextRequest, NextResponse } from "next/server";
import { APP_BASE_URL, IAM_ISSUER, SESSION_COOKIE, deleteSession, getActiveSession } from "@/lib/iam-auth";

export async function POST(request: NextRequest) {
  const session = await getActiveSession();
  const sid = request.cookies.get(SESSION_COOKIE)?.value;
  deleteSession(sid);

  const origin = APP_BASE_URL;
  const logoutUrl = new URL(`${IAM_ISSUER}/connect/logout`);
  logoutUrl.searchParams.set("post_logout_redirect_uri", `${origin}/`);
  if (session?.idToken) {
    logoutUrl.searchParams.set("id_token_hint", session.idToken);
  }

  const response = NextResponse.json({ loggedOut: true, logoutUrl: logoutUrl.toString() });
  response.cookies.delete(SESSION_COOKIE);
  return response;
}

export async function GET(request: NextRequest) {
  const session = await getActiveSession();
  const sid = request.cookies.get(SESSION_COOKIE)?.value;
  deleteSession(sid);

  const origin = APP_BASE_URL;
  const logoutUrl = new URL(`${IAM_ISSUER}/connect/logout`);
  logoutUrl.searchParams.set("post_logout_redirect_uri", `${origin}/`);
  if (session?.idToken) {
    logoutUrl.searchParams.set("id_token_hint", session.idToken);
  }

  const response = NextResponse.redirect(logoutUrl.toString());
  response.cookies.delete(SESSION_COOKIE);
  return response;
}
