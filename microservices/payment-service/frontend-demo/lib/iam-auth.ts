import {
  createHash,
  createPublicKey,
  createVerify,
  randomBytes,
  type JsonWebKey,
} from "node:crypto";
import { cookies } from "next/headers";

export const IAM_ISSUER = (process.env.IAM_ISSUER_URI || "http://localhost:9000").replace(/\/$/, "");
export const IAM_CLIENT_ID = process.env.IAM_CLIENT_ID || "ecommerce-storefront";
export const IAM_SCOPES = process.env.IAM_SCOPES || "openid profile customer.read orders.read";
export const APP_BASE_URL = (process.env.STOREFRONT_ORIGIN || process.env.NEXT_PUBLIC_APP_URL || "http://localhost:3000").replace(/\/$/, "");

export const GATEWAY_URL = (process.env.GATEWAY_URL || "http://localhost:9999").replace(/\/$/, "");
export const CUSTOMER_API = GATEWAY_URL + "/customer-service/api/customers";
export const SESSION_COOKIE = "istad_sid";
export const PKCE_COOKIE = "istad_pkce";

export interface SessionUser {
  sub: string;
  username: string;
  email?: string;
  name?: string;
  roles: string[];
  scopes: string[];
}

export interface StoredSession {
  id: string;
  accessToken: string;
  refreshToken?: string;
  idToken?: string;
  expiresAt: number;
  user: SessionUser;
}

interface PkceState {
  state: string;
  verifier: string;
  nonce: string;
  returnTo: string;
  expiresAt: number;
}

interface JwkKey extends JsonWebKey {
  kid?: string;
  kty: string;
  n?: string;
  e?: string;
  alg?: string;
  use?: string;
}

const globalStore = globalThis as unknown as {
  __istadFlows?: Map<string, PkceState>;
  __istadSessions?: Map<string, StoredSession>;
  __istadJwks?: { keys: JwkKey[]; fetchedAt: number };
};

function sessionMap(): Map<string, StoredSession> {
  if (!globalStore.__istadSessions) {
    globalStore.__istadSessions = new Map();
  }
  return globalStore.__istadSessions;
}

export function generatePkcePair(): { verifier: string; challenge: string; state: string } {
  const verifier = randomBytes(48).toString("base64url");
  const challenge = createHash("sha256").update(verifier).digest("base64url");
  const state = randomBytes(24).toString("base64url");
  return { verifier, challenge, state };
}

export function sanitizeReturnTo(raw: string | null | undefined): string {
  if (!raw || !raw.startsWith("/") || raw.startsWith("//") || raw.includes("\\") || /[\x00-\x1f]/.test(raw)) {
    return "/";
  }
  return raw;
}

// The browser carries an opaque, single-use handle. The verifier never leaves the server.
export function encodePkceCookie(data: PkceState): string {
  const flows = globalStore.__istadFlows ??= new Map<string, PkceState>();
  for (const [key, flow] of flows) if (flow.expiresAt <= Date.now()) flows.delete(key);
  const handle = randomBytes(32).toString("base64url");
  flows.set(handle, data);
  return handle;
}

export function decodePkceCookie(handle: string | undefined): PkceState | null {
  if (!handle) return null;
  const flow = globalStore.__istadFlows?.get(handle);
  globalStore.__istadFlows?.delete(handle);
  return flow && flow.expiresAt > Date.now() ? flow : null;
}

export function exchangeToken(body: URLSearchParams) {
  return fetch(IAM_ISSUER + "/oauth2/token", {
    method: "POST",
    headers: { Accept: "application/json", "Content-Type": "application/x-www-form-urlencoded" },
    redirect: "manual",
    body,
    cache: "no-store",
    signal: AbortSignal.timeout(12000),
  });
}

async function fetchJwks(force = false): Promise<JwkKey[]> {
  const cached = globalStore.__istadJwks;
  if (!force && cached && Date.now() - cached.fetchedAt < 300_000) {
    return cached.keys;
  }
  const res = await fetch(`${IAM_ISSUER}/oauth2/jwks`, { cache: "no-store", redirect: "error" });
  if (!res.ok) {
    throw new Error(`Failed to load IAM JWKS (${res.status})`);
  }
  const data = (await res.json()) as { keys?: JwkKey[] };
  const keys = Array.isArray(data.keys) ? data.keys : [];
  globalStore.__istadJwks = { keys, fetchedAt: Date.now() };
  return keys;
}

export async function verifyIamJwt(token: string): Promise<Record<string, unknown>> {
  const parts = token.split(".");
  if (parts.length !== 3) {
    throw new Error("Malformed JWT");
  }
  const [headerB64, payloadB64, sigB64] = parts;
  const header = JSON.parse(Buffer.from(headerB64, "base64url").toString("utf8")) as {
    alg?: string;
    kid?: string;
  };
  if (header.alg !== "RS256") {
    throw new Error(`Unsupported JWT alg: ${header.alg}`);
  }

  let keys = await fetchJwks(false);
  let jwk = keys.find((k) => (!header.kid || k.kid === header.kid) && k.kty === "RSA");
  if (!jwk) {
    keys = await fetchJwks(true);
    jwk = keys.find((k) => (!header.kid || k.kid === header.kid) && k.kty === "RSA");
  }
  if (!jwk) {
    throw new Error("Matching IAM JWK not found");
  }

  const publicKey = createPublicKey({ key: jwk as unknown as JsonWebKey, format: "jwk" });
  const verifier = createVerify("RSA-SHA256");
  verifier.update(`${headerB64}.${payloadB64}`);
  verifier.end();
  const signature = Buffer.from(sigB64, "base64url");
  if (!verifier.verify(publicKey, signature)) {
    throw new Error("Invalid IAM JWT signature");
  }

  const claims = JSON.parse(Buffer.from(payloadB64, "base64url").toString("utf8")) as Record<string, unknown>;
  const nowSec = Math.floor(Date.now() / 1000);
  if (typeof claims.exp !== "number" || claims.exp <= nowSec) {
    throw new Error("IAM token expired");
  }
  const iss = typeof claims.iss === "string" ? claims.iss.replace(/\/$/, "") : "";
  if (iss !== IAM_ISSUER) {
    throw new Error(`Unexpected JWT issuer: ${iss}`);
  }
  if (typeof claims.sub !== "string" || !claims.sub) {
    throw new Error("Missing JWT subject");
  }
  if (typeof claims.nbf === "number" && claims.nbf > nowSec + 30) throw new Error("JWT not active");
  return claims;
}

export function extractSessionUser(
  accessClaims: Record<string, unknown>,
  idClaims?: Record<string, unknown>
): SessionUser {
  const rawScopes = accessClaims.scope ?? accessClaims.scp;
  const scopes = Array.isArray(rawScopes)
    ? rawScopes.map(String)
    : typeof rawScopes === "string"
      ? rawScopes.split(/\s+/).filter(Boolean)
      : [];
  const roles = Array.isArray(accessClaims.roles) ? accessClaims.roles.map(String) : [];
  const username =
    String(
      idClaims?.preferred_username ??
        accessClaims.preferred_username ??
        idClaims?.username ??
        accessClaims.sub ??
        ""
    );
  const email =
    typeof (idClaims?.email ?? accessClaims.email) === "string"
      ? String(idClaims?.email ?? accessClaims.email)
      : undefined;
  const name =
    typeof (idClaims?.name ?? accessClaims.name) === "string"
      ? String(idClaims?.name ?? accessClaims.name)
      : undefined;

  return {
    sub: String(accessClaims.sub),
    username,
    email,
    name,
    roles,
    scopes,
  };
}

export function createSession(data: Omit<StoredSession, "id">): StoredSession {
  const id = randomBytes(24).toString("base64url");
  const session: StoredSession = { id, ...data };
  sessionMap().set(id, session);
  return session;
}

export function deleteSession(id: string | undefined): void {
  if (id) {
    sessionMap().delete(id);
  }
}

export async function getActiveSession(): Promise<StoredSession | null> {
  const jar = await cookies();
  const sid = jar.get(SESSION_COOKIE)?.value;
  if (!sid) return null;
  const session = sessionMap().get(sid);
  if (!session) return null;

  if (Date.now() < session.expiresAt - 15_000) {
    return session;
  }

  if (!session.refreshToken) {
    sessionMap().delete(sid);
    return null;
  }

  try {
    const body = new URLSearchParams({
      grant_type: "refresh_token",
      client_id: IAM_CLIENT_ID,
      refresh_token: session.refreshToken,
    });
    const res = await exchangeToken(body);
    if (!res.ok) {
      sessionMap().delete(sid);
      return null;
    }
    const tokens = (await res.json()) as {
      access_token: string;
      refresh_token?: string;
      id_token?: string;
      expires_in?: number;
    };
    const accessClaims = await verifyIamJwt(tokens.access_token);
    const idClaims = tokens.id_token ? await verifyIamJwt(tokens.id_token) : undefined;
    if (accessClaims.sub !== session.user.sub || (idClaims && idClaims.sub !== accessClaims.sub)) {
      throw new Error("IAM session subject changed");
    }
    session.accessToken = tokens.access_token;
    session.refreshToken = tokens.refresh_token || session.refreshToken;
    session.idToken = tokens.id_token || session.idToken;
    session.expiresAt = Date.now() + (tokens.expires_in ?? 900) * 1000;
    session.user = extractSessionUser(accessClaims, idClaims);
    sessionMap().set(sid, session);
    return session;
  } catch {
    sessionMap().delete(sid);
    return null;
  }
}
