// Snapshot semântico HTTP + WS (Fase 0 — docs/QUARKUS_MIGRATION_PLAN.md §9.2;
// reutilizado no dual-run da Fase 9, §9.5, contra bancos gêmeos).
// Uso: API local de pé (profile test) + MailHog;  node tools/snapshot.js
// Saída: docs/baseline/snapshots/{http,ws}-snapshot.{json,md}
// Fase 9 (env vars, todas opcionais):
//   SNAPSHOT_OUT_DIR   diretório de saída (default docs/baseline/snapshots)
//   SNAPSHOT_VARIANT   rótulo spring|quarkus gravado no metadado
//   SNAPSHOT_FIXED_USER=1  e-mail fixo do usuário snapshot (sem stamp temporal)
//                      para que as duas metades do dual-run partam do mesmo dado

import { readFileSync, readdirSync, mkdirSync, writeFileSync, existsSync } from "node:fs";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";
import WebSocket from "ws";
import { endpoint, websocket } from "./core/config.js";
import { http } from "./core/http.js";
import { AuthFlow } from "./flows/auth.flow.js";
import { User } from "./models/User.js";
import { Admin } from "./models/Admin.js";

const __dirname = dirname(fileURLToPath(import.meta.url));
const root = join(__dirname, "..");
const outDir = process.env.SNAPSHOT_OUT_DIR
    ? join(root, process.env.SNAPSHOT_OUT_DIR)
    : join(root, "docs", "baseline", "snapshots");
const variant = process.env.SNAPSHOT_VARIANT || null;
// Controllers vivem em api/ desde a Fase 2 (extração do lal-core); fallback à raiz (Fase 0).
const controllersDir = existsSync(join(root, "api", "src", "main", "java"))
    ? join(root, "api", "src", "main", "java")
    : join(root, "src", "main", "java");

const VOLATILE_HEADERS = new Set(["date", "connection", "keep-alive", "transfer-encoding", "content-length"]);
const RELEVANT_HEADERS = ["content-type", "www-authenticate", "allow", "retry-after", "location"];

const UUID_RE = /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/gi;
const ISO_RE = /\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,3})?(Z|[+-]\d{2}:\d{2})/g;

function normalize(value) {
    if (typeof value === "string") {
        return value.replace(UUID_RE, "<uuid>").replace(ISO_RE, "<timestamp>");
    }
    if (Array.isArray(value)) return value.map(normalize);
    if (value && typeof value === "object") {
        const out = {};
        for (const key of Object.keys(value).sort()) out[key] = normalize(value[key]);
        return out;
    }
    return value;
}

function bodySchema(value, depth = 0) {
    if (value === null) return "null";
    if (Array.isArray(value)) {
        if (value.length === 0) return [];
        return [bodySchema(value[0], depth + 1)];
    }
    if (typeof value === "object") {
        if (depth > 6) return "...";
        const out = {};
        for (const key of Object.keys(value).sort()) out[key] = bodySchema(value[key], depth + 1);
        return out;
    }
    return typeof value;
}

function collectControllers(dir, files = []) {
    for (const entry of readdirSync(dir, { withFileTypes: true })) {
        const full = join(dir, entry.name);
        if (entry.isDirectory()) collectControllers(full, files);
        else if (entry.name.endsWith("Controller.java")) files.push(full);
    }
    return files;
}

function annotationPaths(args) {
    const matches = [...args.matchAll(/"([^"]*)"/g)].map(m => m[1]);
    return matches.length ? matches : [""];
}

function extractEndpoints() {
    const controllers = collectControllers(controllersDir).sort();
    const endpoints = [];

    for (const file of controllers) {
        const source = readFileSync(file, "utf8");
        const className = file.split(/[\\/]/).pop().replace(".java", "");
        const classMarker = source.indexOf("class " + className);

        const annotations = [...source.matchAll(/@(Get|Post|Put|Patch|Delete|Request)Mapping(\s*\(([\s\S]*?)\))?/g)];

        let basePath = "";
        const methods = [];

        for (const annotation of annotations) {
            const [, verb, , rawArgs] = annotation;
            const args = rawArgs ?? "";
            const isBeforeClass = classMarker === -1 || annotation.index < classMarker;
            const paths = annotationPaths(args);

            if (verb === "Request" && isBeforeClass) {
                basePath = paths[0];
                continue;
            }

            let method = verb;
            if (verb === "Request") {
                const m = args.match(/RequestMethod\.(\w+)/);
                method = m ? m[1] : "GET";
            }

            for (const p of paths) methods.push({ method, path: p });
        }

        // Fallback: @RequestMapping sem parênteses
        if (!basePath) {
            const bare = source.match(/@RequestMapping(?:\(path\s*=\s*)?"([^"]+)"/);
            if (bare) basePath = bare[1];
        }

        for (const { method, path } of methods) {
            let full = (basePath + "/" + path).replace(/\/{2,}/g, "/").replace(/\/$/, "") || "/";
            if (!full.startsWith("/")) full = "/" + full;
            endpoints.push({ method: method.toUpperCase(), path: full, controller: className });
        }
    }

    return endpoints;
}

function fillPath(path, user) {
    return path.replace(/\{([^}]+)\}/g, (_, name) => {
        const n = name.toLowerCase();
        if (n === "id" || n.endsWith("id")) return "1";
        if (n.includes("admin")) return "admin@localhost.com";
        if (n.includes("user") || n.includes("nickname")) return user.nickname;
        if (n.includes("code")) return "SNAP";
        if (n.includes("token")) return "snap-token";
        return "1";
    });
}

async function probe(method, path, body, token) {
    const headers = { "Content-Type": "application/json" };
    if (token) headers.Authorization = `Bearer ${token}`;

    const response = await fetch(`${endpoint}${path}`, {
        method,
        headers,
        body: body ? JSON.stringify(body) : undefined
    });

    const text = await response.text();
    let parsed = null;
    if (text) {
        try { parsed = JSON.parse(text); } catch { parsed = text; }
    }

    const relevant = {};
    for (const name of RELEVANT_HEADERS) {
        const value = response.headers.get(name);
        if (value) relevant[name] = value;
    }
    for (const [name, value] of response.headers) {
        if (!VOLATILE_HEADERS.has(name) && !RELEVANT_HEADERS.includes(name)) relevant[name] = value;
    }

    return {
        status: response.status,
        headers: relevant,
        body: normalize(parsed),
        bodySchema: bodySchema(parsed)
    };
}

function writeMarkdown(result) {
    const lines = [];
    lines.push(`# Snapshot HTTP semântico — ${result.variant || "baseline Spring (Fase 0)"}`);
    lines.push("");
    lines.push(`Gerado por \`tools/snapshot.js\` em ${result.generatedAt} — API ${endpoint} (profile test).`);
    lines.push("");
    lines.push("Cada endpoint é sondado duas vezes: **anon** (sem `Authorization`) e **auth** (Bearer do usuário snapshot; endpoints `/admin` usam o super-admin).");
    lines.push("Corpos são normalizados (UUID → `<uuid>`, timestamps → `<timestamp>`) e ordenados por chave; `bodySchema` resume a estrutura.");
    lines.push("");

    const byFeature = new Map();
    for (const e of result.endpoints) {
        const feature = e.path.split("/")[1] || "root";
        if (!byFeature.has(feature)) byFeature.set(feature, []);
        byFeature.get(feature).push(e);
    }

    for (const [feature, list] of [...byFeature.entries()].sort()) {
        lines.push(`## /${feature}`);
        lines.push("");
        lines.push("| Método | Path | anon | auth | Content-Type (auth) |");
        lines.push("|---|---|---|---|---|");
        for (const e of list.sort((a, b) => a.path.localeCompare(b.path) || a.method.localeCompare(b.method))) {
            const ct = e.probeAuth?.headers?.["content-type"] ?? "—";
            lines.push(`| ${e.method} | \`${e.path}\` | ${e.probeAnon?.status ?? "—"} | ${e.probeAuth?.status ?? "—"} | \`${ct}\` |`);
        }
        lines.push("");
    }

    lines.push(`Total: **${result.endpoints.length} endpoints**.`);
    return lines.join("\n");
}

async function wsScenario(name, url, { sendAfterOpen } = {}) {
    const record = { name, url: url.replace(/token=[^&]*/, "token=<token>"), handshake: null, frames: [], close: null, error: null };

    await new Promise(resolve => {
        const ws = new WebSocket(url);
        const timer = setTimeout(() => {
            record.error = "timeout";
            try { ws.terminate(); } catch {}
            resolve();
        }, 4000);

        ws.on("open", () => {
            record.handshake = 101;
            if (sendAfterOpen) setTimeout(() => { try { ws.send(JSON.stringify(sendAfterOpen)); } catch {} }, 150);
            setTimeout(() => {
                clearTimeout(timer);
                try { ws.close(); } catch {}
                resolve();
            }, 2000);
        });

        ws.on("message", data => {
            let msg;
            try { msg = JSON.parse(data.toString()); } catch { msg = String(data).slice(0, 200); }
            if (record.frames.length < 20) record.frames.push(normalize(msg));
        });

        ws.on("unexpected-response", (req, res) => {
            record.handshake = res.statusCode;
            clearTimeout(timer);
            resolve();
        });

        ws.on("error", err => {
            if (record.handshake === null) record.error = String(err.message).slice(0, 200);
            clearTimeout(timer);
            resolve();
        });

        ws.on("close", (code, reason) => {
            record.close = { code, reason: String(reason || "").slice(0, 100) };
        });
    });

    return record;
}

function writeWsMarkdown(result) {
    const lines = [];
    lines.push(`# Snapshot WS — ${result.variant || "baseline Spring (Fase 0)"}`);
    lines.push("");
    lines.push(`Gerado por \`tools/snapshot.js\` em ${result.generatedAt}.`);
    lines.push("");
    for (const s of result.scenarios) {
        lines.push(`## ${s.name}`);
        lines.push("");
        lines.push(`- URL: \`${s.url}\``);
        lines.push(`- Handshake: ${s.handshake ?? "falhou"}${s.error ? ` (erro: ${s.error})` : ""}`);
        if (s.close) lines.push(`- Close: code=${s.close.code} reason=\`${s.close.reason}\``);
        lines.push(`- Frames recebidos: ${s.frames.length}`);
        for (const f of s.frames) {
            lines.push(`  - \`${JSON.stringify(f)}\``);
        }
        lines.push("");
    }
    return lines.join("\n");
}

const endpoints = extractEndpoints();

if (endpoints.length === 0) {
    console.error("Nenhum endpoint extraído dos controllers.");
    process.exit(1);
}

console.log(`Endpoints extraídos: ${endpoints.length}`);

const byController = new Map(endpoints.map(e => [e.controller, e]));
const emptyControllers = collectControllers(controllersDir)
    .map(f => f.split(/[\\/]/).pop().replace(".java", ""))
    .filter(name => !byController.has(name));
if (emptyControllers.length) console.log(`Controllers sem endpoint extraído: ${emptyControllers.join(", ")}`);

const stamp = Date.now();
const fixedEmail = process.env.SNAPSHOT_FIXED_USER === "1";
const user = new User("snapshooter", fixedEmail ? "snapshooter-fase9@email.com" : `snapshooter-${stamp}@email.com`, "12345678");

try {
    await AuthFlow.register(user);
} catch (e) {
    const msg = String(e.message).toLowerCase();
    if (!(msg.includes("already") || msg.includes("em uso") || msg.includes("duplicate"))) throw e;
}
await AuthFlow.login(user);

const superAdmin = new Admin("admin@localhost.com", "lalAdmin2026");
await AuthFlow.adminAuth(superAdmin);

const writeVerbs = new Set(["POST", "PUT", "PATCH"]);
const results = [];

for (const endpointDef of endpoints.sort((a, b) =>
    a.controller.localeCompare(b.controller) || a.method.localeCompare(b.method) || a.path.localeCompare(b.path))) {
    const path = fillPath(endpointDef.path, user);
    const body = writeVerbs.has(endpointDef.method) ? {} : undefined;
    const isAdmin = endpointDef.path.startsWith("/admin");

    const probeAnon = await probe(endpointDef.method, path, body, undefined);
    const probeAuth = await probe(endpointDef.method, path, body, isAdmin ? superAdmin.token : user.token);

    results.push({ ...endpointDef, pathTemplate: endpointDef.path, path, probeAnon, probeAuth });
    process.stdout.write(".");
}

console.log("");

const httpResult = {
    generatedAt: new Date().toISOString(),
    api: endpoint,
    variant,
    total: results.length,
    endpoints: results
};

const wsResult = {
    generatedAt: new Date().toISOString(),
    api: endpoint,
    variant,
    scenarios: []
};

wsResult.scenarios.push(await wsScenario("game — handshake sem token", `${endpoint.replace(/^http/, "ws")}/ws/game`));
wsResult.scenarios.push(await wsScenario("game — handshake token inválido", `${websocket}invalid-token`));
wsResult.scenarios.push(await wsScenario(
    "game — sessão válida + tipo desconhecido",
    `${websocket}${user.token}`,
    { sendAfterOpen: { type: "__snapshot_unknown__" } }
));
wsResult.scenarios.push(await wsScenario("admin — handshake sem token", `${endpoint.replace(/^http/, "ws")}/ws/admin`));
wsResult.scenarios.push(await wsScenario(
    "admin — sessão válida + tipo desconhecido",
    `${endpoint.replace(/^http/, "ws")}/ws/admin?token=${superAdmin.token}`,
    { sendAfterOpen: { type: "__snapshot_unknown__" } }
));

mkdirSync(outDir, { recursive: true });
writeFileSync(join(outDir, "http-snapshot.json"), JSON.stringify(httpResult, null, 2));
writeFileSync(join(outDir, "http-snapshot.md"), writeMarkdown(httpResult));
writeFileSync(join(outDir, "ws-snapshot.json"), JSON.stringify(wsResult, null, 2));
writeFileSync(join(outDir, "ws-snapshot.md"), writeWsMarkdown(wsResult));

console.log(`Snapshot gravado em ${outDir} (${results.length} endpoints HTTP, ${wsResult.scenarios.length} cenários WS).`);
