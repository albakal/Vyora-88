#!/usr/bin/env node
import fs from "node:fs";
import path from "node:path";
import readline from "node:readline";
import { fileURLToPath } from "node:url";

const CLOUDFLARE_API_BASE = "https://api.cloudflare.com/client/v4";
const KNOWN_SECRET_NAMES = [
  "B2_KEY_ID",
  "B2_APPLICATION_KEY",
  "VYORA_BACKUP_API_KEY",
  "ALERT_WEBHOOK_URL",
  "GOOGLE_SERVICE_ACCOUNT_JSON",
  "PAYMOB_SECRET_KEY",
  "PAYMOB_HMAC_SECRET",
  "STRIPE_SECRET_KEY",
  "STRIPE_WEBHOOK_SECRET",
  "KASHIER_MERCHANT_ID",
  "KASHIER_SECRET_KEY",
  "WHATSAPP_SUPPORT_NUMBER",
  "ANDROID_SHA256_CERT_FINGERPRINTS",
];

function stripTomlInlineComment(raw) {
  let inSingle = false;
  let inDouble = false;
  let escaped = false;
  for (let i = 0; i < raw.length; i++) {
    const ch = raw[i];
    if (escaped) {
      escaped = false;
      continue;
    }
    if (ch === "\\" && inDouble) {
      escaped = true;
      continue;
    }
    if (ch === '"' && !inSingle) {
      inDouble = !inDouble;
      continue;
    }
    if (ch === "'" && !inDouble) {
      inSingle = !inSingle;
      continue;
    }
    if (ch === "#" && !inSingle && !inDouble) {
      return raw.slice(0, i).trim();
    }
  }
  return raw.trim();
}

function unquoteTomlValue(raw) {
  const cleaned = stripTomlInlineComment(raw);
  if (
    (cleaned.startsWith('"') && cleaned.endsWith('"')) ||
    (cleaned.startsWith("'") && cleaned.endsWith("'"))
  ) {
    return cleaned.slice(1, -1);
  }
  return cleaned;
}

export function parseWranglerToml(tomlText = "") {
  const result = {
    name: "vyora-b2-signer",
    compatibilityDate: "2025-02-01",
    vars: {},
    kvNamespaces: [],
  };

  let section = "root";
  let activeKv = null;

  for (const rawLine of String(tomlText || "").split(/\r?\n/)) {
    const trimmed = rawLine.trim();
    if (!trimmed || trimmed.startsWith("#")) continue;

    const line = stripTomlInlineComment(trimmed);
    if (!line) continue;

    if (line === "[[kv_namespaces]]") {
      if (activeKv && activeKv.binding && activeKv.id) {
        result.kvNamespaces.push(activeKv);
      }
      activeKv = {};
      section = "kv_namespaces";
      continue;
    }

    if (line.startsWith("[") && line.endsWith("]")) {
      if (activeKv && activeKv.binding && activeKv.id) {
        result.kvNamespaces.push(activeKv);
      }
      activeKv = null;
      section = line.slice(1, -1).trim();
      continue;
    }

    const eqIdx = line.indexOf("=");
    if (eqIdx <= 0) continue;
    const key = line.slice(0, eqIdx).trim();
    const val = unquoteTomlValue(line.slice(eqIdx + 1));

    if (section === "root") {
      if (key === "name" && val) result.name = val;
      if (key === "compatibility_date" && val) result.compatibilityDate = val;
    } else if (section === "vars") {
      result.vars[key] = val;
    } else if (section === "kv_namespaces" && activeKv) {
      activeKv[key] = val;
    }
  }

  if (activeKv && activeKv.binding && activeKv.id && !activeKv.id.includes("REPLACE_WITH_")) {
    result.kvNamespaces.push(activeKv);
  }
  result.kvNamespaces = result.kvNamespaces.filter(
    (kv) => kv.binding && kv.id && !kv.id.includes("REPLACE_WITH_")
  );

  return result;
}

export function parseCliArgs(argv = []) {
  const opts = {
    token: "",
    accountId: "",
    workerName: "",
    kvId: "",
    forceTomlVars: false,
    ensureKv: false,
    syncSecrets: false,
    dryRun: false,
    skipVerify: false,
    help: false,
  };

  for (let i = 0; i < argv.length; i++) {
    const arg = String(argv[i] || "");
    if (arg === "--help" || arg === "-h") opts.help = true;
    else if (arg === "--force-toml") opts.forceTomlVars = true;
    else if (arg === "--ensure-kv") opts.ensureKv = true;
    else if (arg === "--sync-secrets") opts.syncSecrets = true;
    else if (arg === "--dry-run") opts.dryRun = true;
    else if (arg === "--skip-verify") opts.skipVerify = true;
    else if (arg.startsWith("--token=")) opts.token = arg.slice(8).trim();
    else if (arg === "--token" && argv[i + 1]) opts.token = String(argv[++i]).trim();
    else if (arg.startsWith("--account=")) opts.accountId = arg.slice(10).trim();
    else if (arg === "--account" && argv[i + 1]) opts.accountId = String(argv[++i]).trim();
    else if (arg.startsWith("--name=")) opts.workerName = arg.slice(7).trim();
    else if (arg === "--name" && argv[i + 1]) opts.workerName = String(argv[++i]).trim();
    else if (arg.startsWith("--kv-id=")) opts.kvId = arg.slice(8).trim();
    else if (arg === "--kv-id" && argv[i + 1]) opts.kvId = String(argv[++i]).trim();
  }

  return opts;
}

export function readWorkerModules(workerDir) {
  const srcDir = path.join(workerDir, "src");
  const files = fs
    .readdirSync(srcDir)
    .filter((f) => f.endsWith(".mjs"))
    .sort((a, b) => {
      if (a === "index.mjs") return -1;
      if (b === "index.mjs") return 1;
      return a.localeCompare(b);
    });

  if (!files.includes("index.mjs")) {
    throw new Error(`Missing main module src/index.mjs in ${workerDir}`);
  }

  return files.map((filename) => ({
    filename,
    content: fs.readFileSync(path.join(srcDir, filename), "utf8"),
  }));
}

export function buildWorkerUploadPayload({
  modules,
  tomlConfig,
  existingSettings = null,
  kvIdOverride = "",
  forceTomlVars = false,
}) {
  const plainTextMap = { ...(tomlConfig?.vars || {}) };
  const existingBindings = Array.isArray(existingSettings?.bindings)
    ? existingSettings.bindings
    : [];

  for (const b of existingBindings) {
    if (b && b.type === "plain_text" && typeof b.name === "string") {
      if (!forceTomlVars && typeof b.text === "string" && b.text.length > 0) {
        plainTextMap[b.name] = b.text;
      } else if (!(b.name in plainTextMap)) {
        plainTextMap[b.name] = String(b.text || "");
      }
    }
  }

  const bindings = Object.entries(plainTextMap).map(([name, text]) => ({
    type: "plain_text",
    name,
    text: String(text ?? ""),
  }));

  const explicitKvId =
    String(kvIdOverride || "").trim() ||
    tomlConfig?.kvNamespaces?.find((k) => k.binding === "USAGE_KV")?.id ||
    "";

  const keepBindings = [
    "secret_text",
    "r2_bucket",
    "durable_object_namespace",
    "d1",
    "service",
  ];

  if (explicitKvId) {
    bindings.push({
      type: "kv_namespace",
      name: "USAGE_KV",
      namespace_id: explicitKvId,
    });
  } else {
    keepBindings.push("kv_namespace");
  }

  const metadata = {
    main_module: "index.mjs",
    compatibility_date:
      tomlConfig?.compatibilityDate ||
      existingSettings?.compatibility_date ||
      "2025-02-01",
    keep_bindings: keepBindings,
    bindings,
  };

  const form = new FormData();
  form.append(
    "metadata",
    new Blob([JSON.stringify(metadata)], { type: "application/json" }),
    "metadata.json"
  );

  for (const mod of modules) {
    form.append(
      mod.filename,
      new Blob([mod.content], { type: "application/javascript+module" }),
      mod.filename
    );
  }

  return { metadata, form, plainTextMap };
}

async function cfApiRequest({
  token,
  apiPath,
  method = "GET",
  body = undefined,
  headers = {},
  fetcher = fetch,
  allowNotFound = false,
}) {
  const resp = await fetcher(`${CLOUDFLARE_API_BASE}${apiPath}`, {
    method,
    headers: {
      Authorization: `Bearer ${token}`,
      ...headers,
    },
    body,
  });

  if (allowNotFound && resp.status === 404) {
    return null;
  }

  const text = await resp.text();
  let json = null;
  try {
    json = text ? JSON.parse(text) : {};
  } catch {
    throw new Error(`Cloudflare API ${method} ${apiPath} returned HTTP ${resp.status}: ${text.slice(0, 250)}`);
  }

  if (!resp.ok || json?.success === false) {
    const errDetails = Array.isArray(json?.errors)
      ? json.errors.map((e) => `[${e.code || resp.status}] ${e.message}`).join("; ")
      : text.slice(0, 250);
    throw new Error(`Cloudflare API ${method} ${apiPath} failed (HTTP ${resp.status}): ${errDetails}`);
  }

  return json?.result;
}

async function createPromptHelper() {
  if (!process.stdin.isTTY) return null;
  const rl = readline.createInterface({
    input: process.stdin,
    output: process.stdout,
  });
  return {
    ask(question) {
      return new Promise((resolve) => rl.question(question, (ans) => resolve(ans.trim())));
    },
    close() {
      rl.close();
    },
  };
}

export async function runDirectDeploy({
  env = process.env,
  argv = process.argv.slice(2),
  workerDir = path.dirname(fileURLToPath(import.meta.url)),
  fetcher = fetch,
  promptFn = null,
  log = console.log,
} = {}) {
  const opts = parseCliArgs(argv);
  if (opts.help) {
    log(
      [
        "VYORA Direct Cloudflare Worker Deployer (Zero-Wrangler / Termux Compatible)",
        "",
        "Usage:",
        "  CLOUDFLARE_API_TOKEN=xxx node deploy-direct.mjs [options]",
        "",
        "Options:",
        "  --token=<token>     Cloudflare API Token (Edit Cloudflare Workers permission)",
        "  --account=<id>      Cloudflare Account ID (auto-detected if omitted)",
        "  --name=<script>     Worker name (defaults to existing Worker or wrangler.toml name)",
        "  --kv-id=<id>        Bind an existing USAGE_KV namespace ID",
        "  --ensure-kv         Auto-create USAGE_KV namespace if none is bound",
        "  --force-toml        Overwrite existing dashboard [vars] with wrangler.toml values",
        "  --sync-secrets      Push matching secret env vars (B2_KEY_ID, etc.) to Worker",
        "  --skip-verify       Skip live HTTPS /health & /channels verification checks",
        "  --dry-run           Validate & build upload payload without calling Cloudflare API",
      ].join("\n")
    );
    return { ok: true, help: true };
  }

  const tomlPath = path.join(workerDir, "wrangler.toml");
  const tomlText = fs.existsSync(tomlPath) ? fs.readFileSync(tomlPath, "utf8") : "";
  const tomlConfig = parseWranglerToml(tomlText);
  const modules = readWorkerModules(workerDir);

  if (opts.dryRun) {
    const payload = buildWorkerUploadPayload({
      modules,
      tomlConfig,
      kvIdOverride: opts.kvId || env.CLOUDFLARE_KV_NAMESPACE_ID || "",
      forceTomlVars: opts.forceTomlVars,
    });
    log(`[dry-run] Ready to deploy ${modules.length} ES modules to Worker "${opts.workerName || tomlConfig.name}"`);
    return {
      ok: true,
      dryRun: true,
      moduleCount: modules.length,
      metadata: payload.metadata,
    };
  }

  let interactivePrompt = null;
  const ask =
    promptFn ||
    (async (q) => {
      if (!interactivePrompt) {
        interactivePrompt = await createPromptHelper();
      }
      return interactivePrompt ? interactivePrompt.ask(q) : "";
    });

  try {
    let token = opts.token || env.CLOUDFLARE_API_TOKEN || env.CF_API_TOKEN || "";
    if (!token) {
      token = await ask("Enter Cloudflare API Token (Workers Edit): ");
    }
    if (!token) {
      throw new Error(
        "Missing CLOUDFLARE_API_TOKEN. Set CLOUDFLARE_API_TOKEN=... or pass --token=..."
      );
    }

    let accountId = opts.accountId || env.CLOUDFLARE_ACCOUNT_ID || env.CF_ACCOUNT_ID || "";
    if (!accountId) {
      let accounts = await cfApiRequest({
        token,
        apiPath: "/accounts?per_page=20",
        fetcher,
        allowNotFound: true,
      }).catch(() => []);
      if (!Array.isArray(accounts) || accounts.length === 0) {
        const memberships = await cfApiRequest({
          token,
          apiPath: "/memberships?per_page=20",
          fetcher,
          allowNotFound: true,
        }).catch(() => []);
        if (Array.isArray(memberships)) {
          accounts = memberships.map((m) => m?.account).filter((a) => a && a.id);
        }
      }
      if (Array.isArray(accounts) && accounts.length === 1) {
        accountId = accounts[0].id;
        log(`Auto-detected Cloudflare account: ${accounts[0].name} (${accountId})`);
      } else if (Array.isArray(accounts) && accounts.length > 1) {
        accounts.forEach((acc, idx) => log(`  [${idx + 1}] ${acc.name} (${acc.id})`));
        const pick = await ask("Select account number or paste Account ID: ");
        const idx = Number(pick) - 1;
        accountId = accounts[idx]?.id || pick;
      }
    }
    if (!accountId) {
      accountId = await ask("Enter Cloudflare Account ID (from dashboard URL): ");
    }
    if (!accountId) {
      throw new Error("Missing CLOUDFLARE_ACCOUNT_ID.");
    }

    let scriptName = opts.workerName || env.CLOUDFLARE_WORKER_NAME || "";
    if (!scriptName) {
      let scripts;
      try {
        scripts =
          (await cfApiRequest({
            token,
            apiPath: `/accounts/${accountId}/workers/scripts`,
            fetcher,
            allowNotFound: true,
          })) || [];
      } catch (err) {
        const msg = String(err?.message || err);
        if (msg.includes("[10000]") || msg.includes("[9109]") || msg.includes("401") || msg.includes("403")) {
          throw new Error(
            `Cloudflare token lacks Workers Scripts permission for account ${accountId}. Create a token using the "Edit Cloudflare Workers" template (Account -> Workers Scripts: Edit).`
          );
        }
        throw err;
      }
      const names = Array.isArray(scripts) ? scripts.map((s) => s.id).filter(Boolean) : [];
      if (names.includes(tomlConfig.name)) {
        scriptName = tomlConfig.name;
      } else if (names.length === 1) {
        scriptName = names[0];
        log(`Detected existing Worker script "${scriptName}" — updating it directly.`);
      } else if (names.length > 1 && process.stdin.isTTY) {
        names.forEach((n, idx) => log(`  [${idx + 1}] ${n}`));
        const chosen = await ask(
          `Choose Worker to update [${tomlConfig.name}]: `
        );
        const idx = Number(chosen) - 1;
        scriptName = names[idx] || chosen || tomlConfig.name;
      } else {
        scriptName = tomlConfig.name || "vyora-b2-signer";
      }
    }

    const existingSettings = await cfApiRequest({
      token,
      apiPath: `/accounts/${accountId}/workers/scripts/${encodeURIComponent(scriptName)}/settings`,
      fetcher,
      allowNotFound: true,
    });

    let kvIdOverride = opts.kvId || env.CLOUDFLARE_KV_NAMESPACE_ID || "";
    const hasExistingKv =
      Array.isArray(existingSettings?.bindings) &&
      existingSettings.bindings.some((b) => b?.type === "kv_namespace" && b?.name === "USAGE_KV");

    if (!kvIdOverride && !hasExistingKv && opts.ensureKv) {
      const namespaces =
        (await cfApiRequest({
          token,
          apiPath: `/accounts/${accountId}/storage/kv/namespaces?per_page=100`,
          fetcher,
          allowNotFound: true,
        })) || [];
      const existingNs = Array.isArray(namespaces)
        ? namespaces.find((ns) => ns.title === "vyora-usage-kv" || ns.title === "USAGE_KV")
        : null;
      if (existingNs?.id) {
        kvIdOverride = existingNs.id;
        log(`Found existing KV namespace "${existingNs.title}" (${kvIdOverride})`);
      } else {
        const createdNs = await cfApiRequest({
          token,
          apiPath: `/accounts/${accountId}/storage/kv/namespaces`,
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({ title: "vyora-usage-kv" }),
          fetcher,
        });
        kvIdOverride = createdNs?.id || "";
        if (kvIdOverride) {
          log(`Created KV namespace "vyora-usage-kv" (${kvIdOverride})`);
        }
      }
    }

    const { form } = buildWorkerUploadPayload({
      modules,
      tomlConfig,
      existingSettings,
      kvIdOverride,
      forceTomlVars: opts.forceTomlVars,
    });

    log(`Uploading ${modules.length} modules to Cloudflare Worker "${scriptName}"...`);
    await cfApiRequest({
      token,
      apiPath: `/accounts/${accountId}/workers/scripts/${encodeURIComponent(scriptName)}`,
      method: "PUT",
      body: form,
      fetcher,
    });

    if (opts.syncSecrets || env.DEPLOY_SYNC_SECRETS === "true") {
      for (const secretName of KNOWN_SECRET_NAMES) {
        const secretVal = String(env[secretName] || "").trim();
        if (!secretVal) continue;
        await cfApiRequest({
          token,
          apiPath: `/accounts/${accountId}/workers/scripts/${encodeURIComponent(scriptName)}/secrets`,
          method: "PUT",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            name: secretName,
            text: secretVal,
            type: "secret_text",
          }),
          fetcher,
        });
        log(`Updated Worker secret: ${secretName}`);
      }
    }

    // Ensure workers.dev subdomain is enabled for this script
    await cfApiRequest({
      token,
      apiPath: `/accounts/${accountId}/workers/scripts/${encodeURIComponent(scriptName)}/subdomain`,
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ enabled: true }),
      fetcher,
    }).catch(() => {});

    const subInfo = await cfApiRequest({
      token,
      apiPath: `/accounts/${accountId}/workers/subdomain`,
      fetcher,
      allowNotFound: true,
    });
    const subdomain = subInfo?.subdomain || "";
    const liveUrl = subdomain ? `https://${scriptName}.${subdomain}.workers.dev` : "";

    if (liveUrl) {
      log(`Deployed successfully to: ${liveUrl}`);
    } else {
      log(`Deployed Worker "${scriptName}" successfully.`);
    }

    let verified = false;
    if (liveUrl && !opts.skipVerify) {
      const [healthRes, assetRes, channelsRes] = await Promise.all([
        fetcher(`${liveUrl}/health`),
        fetcher(`${liveUrl}/.well-known/assetlinks.json`),
        fetcher(`${liveUrl}/channels`),
      ]);
      const healthOk = healthRes.status === 200;
      const assetOk = assetRes.status === 200;
      const channelsBody = await channelsRes.text();
      const channelsOk =
        channelsRes.status === 200 &&
        !channelsBody.includes("Missing Bearer Firebase ID token");
      verified = healthOk && assetOk && channelsOk;
      log(
        `Live Verification -> /health:${healthRes.status}, assetlinks.json:${assetRes.status}, /channels:${channelsRes.status}`
      );
    }

    return {
      ok: true,
      accountId,
      scriptName,
      liveUrl,
      verified,
      moduleCount: modules.length,
    };
  } finally {
    if (interactivePrompt) {
      interactivePrompt.close();
    }
  }
}

const isEntrypoint =
  process.argv[1] && path.resolve(process.argv[1]) === path.resolve(fileURLToPath(import.meta.url));

if (isEntrypoint) {
  runDirectDeploy().catch((err) => {
    console.error(`Deploy failed: ${err?.message || err}`);
    process.exitCode = 1;
  });
}
