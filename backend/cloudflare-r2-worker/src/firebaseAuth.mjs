const GOOGLE_JWK_URL =
  "https://www.googleapis.com/service_accounts/v1/jwk/securetoken@system.gserviceaccount.com";

let cachedJwks = null;
let cachedJwksExpiresAt = 0;

function base64UrlToUint8Array(input) {
  const padded = input.replace(/-/g, "+").replace(/_/g, "/") + "=".repeat((4 - (input.length % 4)) % 4);
  const binary = atob(padded);
  const bytes = new Uint8Array(binary.length);
  for (let i = 0; i < binary.length; i++) {
    bytes[i] = binary.charCodeAt(i);
  }
  return bytes;
}

function decodeJwtPart(segment) {
  const bytes = base64UrlToUint8Array(segment);
  return JSON.parse(new TextDecoder().decode(bytes));
}

async function getGoogleJwks(fetcher = fetch) {
  const now = Date.now();
  if (cachedJwks && now < cachedJwksExpiresAt) {
    return cachedJwks;
  }
  const resp = await fetcher(GOOGLE_JWK_URL, { cf: { cacheTtl: 3600, cacheEverything: true } });
  if (!resp.ok) {
    throw new Error(`Failed to fetch Firebase JWK certs (${resp.status})`);
  }
  const cacheControl = resp.headers.get("cache-control") || "";
  const maxAgeMatch = cacheControl.match(/max-age=(\d+)/i);
  const ttlMs = maxAgeMatch ? Math.max(60, parseInt(maxAgeMatch[1], 10)) * 1000 : 3600 * 1000;
  const body = await resp.json();
  cachedJwks = body.keys || [];
  cachedJwksExpiresAt = now + ttlMs;
  return cachedJwks;
}

/**
 * Verifies a Firebase Authentication ID Token (JWT) on the Edge.
 * Rejects unauthenticated, expired, spoofed-audience, or invalid-signature callers.
 */
export async function verifyFirebaseIdToken(authHeader, firebaseProjectId, options = {}) {
  if (!authHeader || typeof authHeader !== "string" || !authHeader.startsWith("Bearer ")) {
    throw new HttpAuthError(401, "Missing Bearer Firebase ID token");
  }
  if (!firebaseProjectId) {
    throw new HttpAuthError(500, "FIREBASE_PROJECT_ID is not configured");
  }

  const token = authHeader.slice(7).trim();
  const parts = token.split(".");
  if (parts.length !== 3) {
    throw new HttpAuthError(401, "Malformed Firebase ID token");
  }

  let header;
  let payload;
  try {
    header = decodeJwtPart(parts[0]);
    payload = decodeJwtPart(parts[1]);
  } catch {
    throw new HttpAuthError(401, "Unreadable Firebase ID token");
  }

  if (header.alg !== "RS256" || !header.kid) {
    throw new HttpAuthError(401, "Unsupported token algorithm or missing key id");
  }

  const nowSec = Math.floor((options.nowMs ?? Date.now()) / 1000);
  const expectedIssuer = `https://securetoken.google.com/${firebaseProjectId}`;
  if (payload.aud !== firebaseProjectId) {
    throw new HttpAuthError(401, "Token audience mismatch");
  }
  if (payload.iss !== expectedIssuer) {
    throw new HttpAuthError(401, "Token issuer mismatch");
  }
  if (typeof payload.sub !== "string" || payload.sub.length === 0 || payload.sub.length > 128) {
    throw new HttpAuthError(401, "Invalid token subject");
  }
  if (typeof payload.exp !== "number" || payload.exp <= nowSec) {
    throw new HttpAuthError(401, "Firebase ID token expired");
  }
  if (typeof payload.iat !== "number" || payload.iat > nowSec + 300) {
    throw new HttpAuthError(401, "Firebase ID token issued in the future");
  }

  if (typeof options.verifySignatureOverride === "function") {
    const valid = await options.verifySignatureOverride(header, payload, token);
    if (!valid) {
      throw new HttpAuthError(401, "Invalid Firebase token signature");
    }
  } else {
    const jwks = await getGoogleJwks(options.fetcher || fetch);
    const jwk = jwks.find((k) => k.kid === header.kid);
    if (!jwk) {
      // Invalidate cache once and retry in case Google rotated keys
      cachedJwks = null;
      cachedJwksExpiresAt = 0;
      const refreshed = await getGoogleJwks(options.fetcher || fetch);
      const retryJwk = refreshed.find((k) => k.kid === header.kid);
      if (!retryJwk) {
        throw new HttpAuthError(401, "Signing key not found for Firebase token");
      }
      await verifyRs256Signature(retryJwk, `${parts[0]}.${parts[1]}`, parts[2]);
    } else {
      await verifyRs256Signature(jwk, `${parts[0]}.${parts[1]}`, parts[2]);
    }
  }

  return {
    uid: payload.sub,
    email: typeof payload.email === "string" ? payload.email : "",
    emailVerified: Boolean(payload.email_verified),
  };
}

async function verifyRs256Signature(jwk, signingInput, signatureB64Url) {
  const key = await crypto.subtle.importKey(
    "jwk",
    jwk,
    { name: "RSASSA-PKCS1-v1_5", hash: "SHA-256" },
    false,
    ["verify"]
  );
  const sigBytes = base64UrlToUint8Array(signatureB64Url);
  const dataBytes = new TextEncoder().encode(signingInput);
  const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, sigBytes, dataBytes);
  if (!ok) {
    throw new HttpAuthError(401, "Invalid Firebase token signature");
  }
}

export class HttpAuthError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}
