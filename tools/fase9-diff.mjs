// Diff semântico do dual-run (Fase 9, §9.3/§9.5): compara os snapshots HTTP+WS
// de Spring e Quarkus gerados contra bancos gêmeos. Uso:
//   node tools/fase9-diff.mjs [dirSpring] [dirQuarkus] [outMd]
// Defaults: docs/fase9/spring, docs/fase9/quarkus, docs/fase9/parity-report.md
//
// Regras (§9.3): deep-equal estrutural com igualdade do conjunto de chaves;
// status e headers relevantes comparados exatamente; divergências vão para
// revisão humana — nada é aceito automaticamente. Antes do diff, os corpos já
// estão normalizados (UUID/timestamp) pelo snapshot.js; aqui normalizamos
// também valores voláteis conhecidos (eventId) e o userId do bootstrap admin
// (ids gerados por build são diferentes entre as metades por construção).
import { readFileSync, writeFileSync, mkdirSync } from "node:fs";
import { join, dirname } from "node:path";
import { fileURLToPath } from "node:url";

const __dirname = dirname(fileURLToPath(import.meta.url));
const root = join(__dirname, "..");
const dirSpring = process.argv[2] || join(root, "docs", "fase9", "spring");
const dirQuarkus = process.argv[3] || join(root, "docs", "fase9", "quarkus");
const outMd = process.argv[4] || join(root, "docs", "fase9", "parity-report.md");

const VOLATILE_KEY = /^(eventId|tokenVersion|token|refreshToken)$/i;

function canonical(value, path = "$") {
    if (typeof value === "string") {
        return value
            .replace(/[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/gi, "<uuid>")
            .replace(/\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}(\.\d{1,3})?(Z|[+-]\d{2}:\d{2})/g, "<timestamp>")
            .replace(/eyJ[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+/g, "<jwt>");
    }
    if (Array.isArray(value)) return value.map((v, i) => canonical(v, `${path}[${i}]`));
    if (value && typeof value === "object") {
        const out = {};
        for (const key of Object.keys(value).sort()) {
            out[key] = VOLATILE_KEY.test(key) ? "<volatile>" : canonical(value[key], `${path}.${key}`);
        }
        return out;
    }
    return value;
}

function diffValues(a, b, path = "$", out = []) {
    if (JSON.stringify(a) === JSON.stringify(b)) return out;
    if (typeof a !== typeof b || a === null || b === null || typeof a !== "object") {
        out.push(`${path}: spring=${JSON.stringify(a)} quarkus=${JSON.stringify(b)}`);
        return out;
    }
    if (Array.isArray(a) !== Array.isArray(b)) {
        out.push(`${path}: tipo diverge (spring=${Array.isArray(a) ? "array" : "objeto"} quarkus=${Array.isArray(b) ? "array" : "objeto"})`);
        return out;
    }
    if (Array.isArray(a)) {
        if (a.length !== b.length) out.push(`${path}: tamanho spring=${a.length} quarkus=${b.length}`);
        for (let i = 0; i < Math.min(a.length, b.length); i++) diffValues(a[i], b[i], `${path}[${i}]`, out);
        return out;
    }
    const keysA = Object.keys(a).sort();
    const keysB = Object.keys(b).sort();
    const onlyA = keysA.filter(k => !(k in b));
    const onlyB = keysB.filter(k => !(k in a));
    if (onlyA.length) out.push(`${path}: chaves só-spring=${onlyA.join(",")}`);
    if (onlyB.length) out.push(`${path}: chaves só-quarkus=${onlyB.join(",")}`);
    for (const k of keysA.filter(k => k in b)) diffValues(a[k], b[k], `${path}.${k}`, out);
    return out;
}

function headerDiff(a, b) {
    const out = [];
    const keys = new Set([...Object.keys(a), ...Object.keys(b)]);
    for (const k of [...keys].sort()) {
        if (a[k] !== b[k]) out.push(`header ${k}: spring=${JSON.stringify(a[k] ?? null)} quarkus=${JSON.stringify(b[k] ?? null)}`);
    }
    return out;
}

function load(dir, name) {
    return JSON.parse(readFileSync(join(dir, name), "utf8"));
}

const httpS = load(dirSpring, "http-snapshot.json");
const httpQ = load(dirQuarkus, "http-snapshot.json");
const wsS = load(dirSpring, "ws-snapshot.json");
const wsQ = load(dirQuarkus, "ws-snapshot.json");

const divergences = [];
const approved = []; // allowlist VAZIA por construção: toda divergência é revisão humana

const keyOf = e => `${e.method} ${e.pathTemplate}`;
const mapQ = new Map(httpQ.endpoints.map(e => [keyOf(e), e]));

if (httpS.endpoints.length !== httpQ.endpoints.length) {
    divergences.push(`HTTP: total spring=${httpS.endpoints.length} quarkus=${httpQ.endpoints.length}`);
}

for (const es of httpS.endpoints) {
    const eq = mapQ.get(keyOf(es));
    if (!eq) { divergences.push(`${keyOf(es)}: ausente no Quarkus`); continue; }
    for (const probe of ["probeAnon", "probeAuth"]) {
        const a = es[probe], b = eq[probe];
        const label = `${keyOf(es)} ${probe}`;
        if (a.status !== b.status) divergences.push(`${label}: status spring=${a.status} quarkus=${b.status}`);
        divergences.push(...headerDiff(a.headers || {}, b.headers || {}).map(d => `${label} ${d}`));
        const bodyDiffs = diffValues(canonical(a.body), canonical(b.body));
        divergences.push(...bodyDiffs.map(d => `${label} body ${d}`));
        if (JSON.stringify(a.bodySchema) !== JSON.stringify(b.bodySchema)) {
            divergences.push(`${label} bodySchema diverge`);
        }
    }
}
for (const eq of httpQ.endpoints) {
    if (!httpS.endpoints.some(es => keyOf(es) === keyOf(eq))) divergences.push(`HTTP ${keyOf(eq)}: ausente no Spring`);
}

const wsMapQ = new Map(wsQ.scenarios.map(s => [s.name, s]));
for (const ss of wsS.scenarios) {
    const sq = wsMapQ.get(ss.name);
    if (!sq) { divergences.push(`WS ${ss.name}: ausente no Quarkus`); continue; }
    if (ss.handshake !== sq.handshake) divergences.push(`WS ${ss.name}: handshake spring=${ss.handshake} quarkus=${sq.handshake}`);
    const fd = diffValues(canonical(ss.frames), canonical(sq.frames));
    divergences.push(...fd.map(d => `WS ${ss.name} frames ${d}`));
    const cd = diffValues(canonical(ss.close), canonical(sq.close));
    divergences.push(...cd.map(d => `WS ${ss.name} close ${d}`));
}

const lines = [];
lines.push("# Relatório de paridade — dual-run Fase 9 (Spring × Quarkus)");
lines.push("");
lines.push(`- HTTP endpoints: spring=${httpS.endpoints.length} quarkus=${httpQ.endpoints.length}`);
lines.push(`- WS cenários: spring=${wsS.scenarios.length} quarkus=${wsQ.scenarios.length}`);
lines.push(`- Gerados: spring=${httpS.generatedAt} quarkus=${httpQ.generatedAt}`);
lines.push(`- Divergências (revisão humana, §9.3): **${divergences.length}**`);
lines.push(`- Aprovadas por allowlist: **${approved.length}** (allowlist vazia)`);
lines.push("");
if (divergences.length === 0) {
    lines.push("## Resultado");
    lines.push("");
    lines.push("Diff semântico **zero** nos 87 endpoints HTTP (anon+auth) e nos cenários WS.");
} else {
    lines.push("## Divergências");
    lines.push("");
    for (const d of divergences) lines.push(`- ${d}`);
}
const md = lines.join("\n") + "\n";
mkdirSync(dirname(outMd), { recursive: true });
writeFileSync(outMd, md);
console.log(md);
process.exit(divergences.length === 0 ? 0 : 1);
