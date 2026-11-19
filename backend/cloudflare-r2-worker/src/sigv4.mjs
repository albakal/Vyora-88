const encoder = new TextEncoder();

function toHex(buffer) {
  return Array.from(new Uint8Array(buffer))
    .map((b) => b.toString(16).padStart(2, "0"))
    .join("");
}

async function sha256Hex(message) {
  const bytes = typeof message === "string" ? encoder.encode(message) : message;
  const digest = await crypto.subtle.digest("SHA-256", bytes);
  return toHex(digest);
}

async function hmacSha256Raw(keyBytes, message) {
  const cryptoKey = await crypto.subtle.importKey(
    "raw",
    typeof keyBytes === "string" ? encoder.encode(keyBytes) : keyBytes,
    { name: "HMAC", hash: "SHA-256" },
    false,
    ["sign"]
  );
  return new Uint8Array(await crypto.subtle.sign("HMAC", cryptoKey, encoder.encode(message)));
}

function encodeRfc3986(str) {
  return encodeURIComponent(str).replace(
    /[!'()*]/g,
    (c) => `%${c.charCodeAt(0).toString(16).toUpperCase()}`
  );
}

function encodePathSegments(path) {
  return path
    .split("/")
    .filter((seg) => seg.length > 0)
    .map((seg) => encodeRfc3986(seg))
    .join("/");
}

/**
 * Resolves S3-compatible provider settings from Worker env/secrets.
 * Prioritizes Backblaze B2 Free Tier (B2_*) while remaining compatible with any S3 endpoint (including R2).
 */
export function resolveS3Config(env = {}) {
  const bucketName = (env.B2_BUCKET || env.S3_BUCKET || env.R2_BUCKET || "vyora-media").trim();

  const rawEndpoint = (env.B2_S3_ENDPOINT || env.S3_ENDPOINT || "").trim();
  let endpointHost = "";
  let endpointBasePath = "";
  if (rawEndpoint) {
    const normalized = /^https?:\/\//i.test(rawEndpoint) ? rawEndpoint : `https://${rawEndpoint}`;
    try {
      const parsedUrl = new URL(normalized);
      endpointHost = parsedUrl.host;
      endpointBasePath = parsedUrl.pathname.replace(/\/+$/, "");
    } catch {
      endpointHost = rawEndpoint.replace(/^https?:\/\//i, "").replace(/\/+$/, "");
    }
  }

  let region = (env.B2_REGION || env.S3_REGION || "").trim();

  if (!endpointHost && region) {
    endpointHost = `s3.${region}.backblazeb2.com`;
  }
  if (!endpointHost && env.R2_ACCOUNT_ID) {
    endpointHost = `${env.R2_ACCOUNT_ID.trim()}.r2.cloudflarestorage.com`;
    region = region || "auto";
  }
  if (!endpointHost && !env.MEDIA_BUCKET) {
    region = region || "eu-central-003";
    endpointHost = `s3.${region}.backblazeb2.com`;
  }

  if (!region && endpointHost) {
    const b2Match = endpointHost.match(/^s3\.([a-z0-9-]+)\.backblazeb2\.com$/i);
    if (b2Match) {
      region = b2Match[1];
    } else if (endpointHost.includes("r2.cloudflarestorage.com")) {
      region = "auto";
    } else {
      region = "us-east-1";
    }
  }

  const accessKeyId = (env.B2_KEY_ID || env.S3_ACCESS_KEY_ID || env.R2_ACCESS_KEY_ID || "").trim();
  const secretAccessKey = (
    env.B2_APPLICATION_KEY ||
    env.S3_SECRET_ACCESS_KEY ||
    env.R2_SECRET_ACCESS_KEY ||
    ""
  ).trim();

  const provider = endpointHost.includes("backblazeb2.com")
    ? "backblaze-b2-s3"
    : endpointHost.includes("r2.cloudflarestorage.com")
      ? "cloudflare-r2"
      : "s3-compatible";

  return {
    provider,
    bucketName,
    endpointHost,
    endpointBasePath,
    region: region || "eu-central-003",
    accessKeyId,
    secretAccessKey,
  };
}

/**
 * Generates an AWS Signature Version 4 Presigned URL (PUT, GET, or HEAD)
 * for Backblaze B2 S3-Compatible API or any S3-compatible object store.
 */
export async function createS3PresignedUrl({
  method = "PUT",
  endpointHost,
  endpointBasePath = "",
  region = "us-west-004",
  accessKeyId,
  secretAccessKey,
  bucketName,
  objectKey,
  expiresInSec = 300,
  now = new Date(),
}) {
  if (!endpointHost || !accessKeyId || !secretAccessKey || !bucketName || !objectKey) {
    throw new Error("Missing required S3 SigV4 parameters (check Worker Secrets and B2_S3_ENDPOINT)");
  }

  const upperMethod = method.toUpperCase();
  const clampedTtl = Math.max(30, Math.min(3600, Math.floor(expiresInSec)));
  const iso = now.toISOString().replace(/[:-]|\.\d{3}/g, "");
  const amzDate = iso;
  const dateStamp = iso.slice(0, 8);
  const service = "s3";

  const cleanBasePath = endpointBasePath ? `/${endpointBasePath.replace(/^\/+|\/+$/g, "")}` : "";
  const canonicalUri = `${cleanBasePath}/${encodeRfc3986(bucketName)}/${encodePathSegments(objectKey)}`;
  const credentialScope = `${dateStamp}/${region}/${service}/aws4_request`;

  const queryParams = [
    ["X-Amz-Algorithm", "AWS4-HMAC-SHA256"],
    ["X-Amz-Credential", `${accessKeyId}/${credentialScope}`],
    ["X-Amz-Date", amzDate],
    ["X-Amz-Expires", String(clampedTtl)],
    ["X-Amz-SignedHeaders", "host"],
  ].sort(([a], [b]) => (a < b ? -1 : a > b ? 1 : 0));

  const canonicalQuery = queryParams
    .map(([k, v]) => `${encodeRfc3986(k)}=${encodeRfc3986(v)}`)
    .join("&");

  const canonicalHeaders = `host:${endpointHost}\n`;
  const canonicalRequest = [
    upperMethod,
    canonicalUri,
    canonicalQuery,
    canonicalHeaders,
    "host",
    "UNSIGNED-PAYLOAD",
  ].join("\n");

  const canonicalRequestHash = await sha256Hex(canonicalRequest);
  const stringToSign = [
    "AWS4-HMAC-SHA256",
    amzDate,
    credentialScope,
    canonicalRequestHash,
  ].join("\n");

  const kDate = await hmacSha256Raw(`AWS4${secretAccessKey}`, dateStamp);
  const kRegion = await hmacSha256Raw(kDate, region);
  const kService = await hmacSha256Raw(kRegion, service);
  const kSigning = await hmacSha256Raw(kService, "aws4_request");
  const signatureBytes = await hmacSha256Raw(kSigning, stringToSign);
  const signatureHex = toHex(signatureBytes);

  return `https://${endpointHost}${canonicalUri}?${canonicalQuery}&X-Amz-Signature=${signatureHex}`;
}

export async function createR2PresignedPutUrl({
  accountId,
  accessKeyId,
  secretAccessKey,
  bucketName,
  objectKey,
  expiresInSec = 300,
  now = new Date(),
}) {
  return createS3PresignedUrl({
    method: "PUT",
    endpointHost: `${accountId}.r2.cloudflarestorage.com`,
    region: "auto",
    accessKeyId,
    secretAccessKey,
    bucketName,
    objectKey,
    expiresInSec,
    now,
  });
}
