// Benchmark Fase 10 (Quarkus Migration Plan §10) — A (Spring) vs B (Quarkus JVM)
// Execucao: node tools/benchmark/bench-phase10.mjs [variant]
// variant = spring | quarkus | both (default: both)
// Requisitos: containers na rede lal-bench, Postgres em lal-postgres-test (55432),
// bancos lal_bench_spring/lal_bench_quarkus com o mesmo schema dump.
// Medidas: startup ate health UP (10x, mediana), memoria ociosa (cgroup current
// + RSS/PSS via /proc do container), mix HTTP de leitura (latencia P50/95/99,
// throughput, erros), autenticacao sustentada (login+refresh), WS 100 conexoes
// (memoria por conexao), mix sustentado curto. Ver docs/benchmark/FASE-10-REPORT.md.

import { spawnSync } from "node:child_process";
import { mkdirSync, writeFileSync, existsSync } from "node:fs";
import { performance } from "node:perf_hooks";
import { createHmac } from "node:crypto";

const ROOT = process.cwd();
const OUT = `${ROOT}\\docs\\benchmark`;
mkdirSync(OUT, { recursive: true });
const variantArg = process.argv[2] || "both";
const KEEP = variantArg === "both" ? null : variantArg;

const SEC = "u9V7Kf6rM9zQ8Yx2pL5cD0sA7nE4bH1jQw3tR6yU8iM=";
function b64u(b) { return Buffer.from(b).toString("base64url"); }
function mint(sub, isAdmin, expSec) {
  const now = Math.floor(Date.now() / 1000);
  const h = b64u(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const p = b64u(JSON.stringify({ sub, isAdmin, tokenVersion: "11111111-1111-1111-1111-111111111111", iat: now, exp: now + expSec }));
  const sig = createHmac("sha256", Buffer.from(SEC, "base64")).update(`${h}.${p}`).digest();
  return `${h}.${p}.${b64u(sig)}`;
}

function docker(args, opts = {}) {
  const r = spawnSync("docker", args, { encoding: "utf8", timeout: opts.timeout || 120000, ...opts });
  return { code: r.status, out: (r.stdout || "") + (r.stderr || "") };
}

const LIMITS = ["--memory=1g", "--cpus=2", "--network=lal-bench", "--name"];
const VARIANTS = {
  spring: {
    image: "lal-bench-spring:phase10", container: "lal-bench-api-spring", db: "lal_bench_spring", port: "18080:8080",
    env: [
      "-e", "SPRING_PROFILES_ACTIVE=test",
      "-e", "DB_URL=jdbc:postgresql://lal-postgres-test:5432/lal_bench_spring",
      "-e", "DB_USER=lal_user", "-e", "DB_PASSWORD=lal_pass",
      "-e", "JWT_SECRET=" + SEC, "-e", "JWT_EXPIRATION=99999999999",
      "-e", "REFRESH_EXPIRATION=7776000000", "-e", "REFRESH_RECOVERY_WINDOW=300000",
      "-e", "RATE_LIMIT_ENABLED=false", "-e", "ADMIN_BOOTSTRAP_PASSWORD=lalAdmin2026",
      "-e", "SPRING_MAIL_HOST=labor", "-e", "SPRING_MAIL_PORT=1025",
    ],
    args: [
      "--spring.datasource.url=jdbc:postgresql://lal-postgres-test:5432/lal_bench_spring",
      "--spring.datasource.username=lal_user", "--spring.datasource.password=lal_pass",
      "--spring.datasource.driver-class-name=org.postgresql.Driver",
      "--spring.jpa.database-platform=org.hibernate.dialect.PostgreSQLDialect",
      "--spring.jpa.hibernate.ddl-auto=validate", "--spring.sql.init.mode=never",
    ],
  },
  quarkus: {
    image: "lal-bench-quarkus:phase10", container: "lal-bench-api-quarkus", db: "lal_bench_quarkus", port: "18081:8080",
    env: [
      "-e", "QUARKUS_PROFILE=test",
      "-e", "QUARKUS_DATASOURCE_JDBC_URL=jdbc:postgresql://lal-postgres-test:5432/lal_bench_quarkus",
      "-e", "QUARKUS_DATASOURCE_USERNAME=lal_user", "-e", "QUARKUS_DATASOURCE_PASSWORD=lal_pass",
      "-e", "QUARKUS_DATASOURCE_DEVSERVICES_ENABLED=false",
    ],
    args: [],
  },
};

function resetMemoryPeak(container) {
  // cgroup v2: escrever em memory.peak reseta o pico (requer root no container)
  docker(["exec", "-u", "root", container, "sh", "-c", "echo 0 > /sys/fs/cgroup/memory.peak 2>/dev/null || true"]);
}

function cgroupMemory(container) {
  const r = docker(["exec", container, "sh", "-c",
    "cat /sys/fs/cgroup/memory.current 2>/dev/null; cat /sys/fs/cgroup/memory.peak 2>/dev/null; cat /proc/meminfo 2>/dev/null | grep MemAvailable"]);
  const nums = (r.out.match(/\d+/g) || []).map(Number);
  return { current: nums[0] ?? null, peak: nums[1] ?? null };
}

function procMemory(container) {
  const r = docker(["exec", "-u", "root", container, "sh", "-c",
    "pid=$(cat /proc/1/cmdline | tr '\\0' ' ' | grep -o 'java' | head -1); " +
    "pids=$(pgrep java | head -5); rss=0; pss=0; " +
    "for p in $pids; do r=$(grep VmRSS /proc/$p/status 2>/dev/null | awk '{print $2}'); s=$(grep -E '^Pss:' /proc/$p/smaps_rollup 2>/dev/null | awk '{print $2}'); rss=$((rss+${r:-0})); pss=$((pss+${s:-0})); done; echo RSS_KB=$rss PSS_KB=$pss"]);
  const rss = Number((r.out.match(/RSS_KB=(\d+)/) || [])[1] || 0);
  const pss = Number((r.out.match(/PSS_KB=(\d+)/) || [])[1] || 0);
  return { rssKb: rss, pssKb: pss };
}

async function waitHealth(port, timeoutMs) {
  const t0 = performance.now();
  while (performance.now() - t0 < timeoutMs) {
    try {
      const r = await fetch(`http://localhost:${port}/actuator/health`, { signal: AbortSignal.timeout(2000) });
      if (r.ok) return performance.now() - t0;
    } catch {}
    await new Promise((res) => setTimeout(res, 250));
  }
  return null;
}

function percentiles(samples) {
  const s = [...samples].sort((a, b) => a - b);
  const at = (p) => s[Math.min(s.length - 1, Math.floor((p / 100) * s.length))] ?? null;
  return { n: s.length, p50: at(50), p95: at(95), p99: at(99), max: s[s.length - 1] ?? null, mean: s.reduce((a, b) => a + b, 0) / (s.length || 1) };
}

async function httpMix(base, token, adminToken) {
  const reqs = [
    ["GET", "/user/me", token],
    ["GET", "/game/public?page=0&size=20", token],
    ["GET", "/admin/audit?page=0&size=20", adminToken],
    ["GET", "/shop/offers?page=0&size=20", token],
    ["GET", "/user/transactions?page=0&size=20", token],
  ];
  const samples = []; let errors = 0;
  // warm-up (excluido da medicao, §10.5)
  for (let i = 0; i < 10; i++) {
    const [m, p, t] = reqs[i % reqs.length];
    try { await fetch(base + p, { method: m, headers: { Authorization: `Bearer ${t}` }, signal: AbortSignal.timeout(5000) }); } catch {}
  }
  const t0 = performance.now();
  const N = 600;
  for (let i = 0; i < N; i++) {
    const [m, p, t] = reqs[i % reqs.length];
    const s = performance.now();
    try {
      const r = await fetch(base + p, { method: m, headers: { Authorization: `Bearer ${t}` }, signal: AbortSignal.timeout(5000) });
      samples.push(performance.now() - s);
      if (r.status >= 500) errors++;
      await r.text().catch(() => "");
    } catch { errors++; }
  }
  const wall = (performance.now() - t0) / 1000;
  return { ...percentiles(samples), errors, throughputPerSec: N / wall, wallSec: wall };
}

async function authSustained(base) {
  const samples = []; let errors = 0;
  const t0 = performance.now();
  for (let i = 0; i < 40; i++) {
    const s = performance.now();
    try {
      const r = await fetch(base + "/admin/auth", {
        method: "POST", headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email: "admin@localhost.com", password: "lalAdmin2026" }),
        signal: AbortSignal.timeout(5000),
      });
      samples.push(performance.now() - s);
      if (!r.ok) errors++;
      await r.text().catch(() => "");
    } catch { errors++; }
  }
  const wall = (performance.now() - t0) / 1000;
  return { ...percentiles(samples), errors, perSec: 40 / wall };
}

async function wsMemory(base, token, container) {
  const before = procMemory(container);
  const conns = [];
  const url = `ws://localhost:${base.split(":").pop()}/ws/game?token=${token}`;
  for (let i = 0; i < 100; i++) {
    try {
      const ws = new WebSocket(url);
      await new Promise((res, rej) => { ws.onopen = res; ws.onerror = rej; setTimeout(rej, 5000); });
      conns.push(ws);
    } catch { break; }
  }
  await new Promise((r) => setTimeout(r, 2000));
  const during = procMemory(container);
  const perConnKb = conns.length ? (during.pssKb - before.pssKb) / conns.length : null;
  for (const ws of conns) { try { ws.close(); } catch {} }
  return { connections: conns.length, pssBeforeKb: before.pssKb, pssDuringKb: during.pssKb, perConnectionKb: perConnKb };
}

async function runVariant(key) {
  const cfg = VARIANTS[key];
  const port = key === "spring" ? 18080 : 18081;
  const base = `http://localhost:${port}`;
  const result = { variant: key, image: cfg.image, limits: "1g/2cpu", measuredAt: new Date().toISOString() };

  docker(["rm", "-f", cfg.container]);
  // startup: 10 execucoes, mediana ate health UP (§10.3)
  const startups = [];
  for (let i = 0; i < 10; i++) {
    docker(["rm", "-f", cfg.container]);
    const run = docker(["run", "-d", ...cfg.env, "-p", cfg.port, ...LIMITS, cfg.container, cfg.image, ...cfg.args], { timeout: 60000 });
    if (run.code !== 0) { result.startupError = run.out.slice(-2000); return result; }
    const ms = await waitHealth(port, 120000);
    if (ms != null) startups.push(Math.round(ms));
    else { result.startupError = "health nao subiu em 120s"; return result; }
  }
  startups.sort((a, b) => a - b);
  result.startupMs = { runs: startups, median: startups[5] };

  // idle: 3 amostras apos 20s (reduzido vs 15 min do plano; documentado)
  await new Promise((r) => setTimeout(r, 20000));
  resetMemoryPeak(cfg.container);
  const idleSamples = [];
  for (let i = 0; i < 3; i++) {
    idleSamples.push({ ...cgroupMemory(cfg.container), ...procMemory(cfg.container) });
    await new Promise((r) => setTimeout(r, 3000));
  }
  result.idle = idleSamples;

  // tokens (admin bootstrap id 11111111…)
  const adminToken = mint("11111111-1111-1111-1111-111111111111", true, 3600);
  let userToken = adminToken;
  try {
    const r = await fetch(base + "/user/auth", {
      method: "POST", headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ email: `bench-${key}@email.com`, password: "12345678", nickname: `Bench${key}` }),
      signal: AbortSignal.timeout(5000),
    });
    const j = await r.json().catch(() => null);
    if (j?.data?.token) userToken = j.data.token;
  } catch {}

  result.httpMix = await httpMix(base, userToken, adminToken);
  result.auth = await authSustained(base);
  result.ws = await wsMemory(base, userToken, cfg.container);
  result.memoryAfter = { ...cgroupMemory(cfg.container), ...procMemory(cfg.container) };

  // mix sustentado curto (60s) — substitui os 30 min do §10.4.7 nesta maquina;
  // a carga longa fica para a Fase 13 (decisao do usuario).
  const sustained = { samples: [], errors: 0 };
  const deadline = Date.now() + 60000;
  let i = 0;
  while (Date.now() < deadline) {
    const paths = ["/user/me", "/game/public?page=0&size=20", "/shop/offers?page=0&size=20"];
    const p = paths[i++ % paths.length];
    const s = performance.now();
    try {
      const r = await fetch(base + p, { headers: { Authorization: `Bearer ${userToken}` }, signal: AbortSignal.timeout(5000) });
      sustained.samples.push(performance.now() - s);
      if (r.status >= 500) sustained.errors++;
      await r.text().catch(() => "");
    } catch { sustained.errors++; }
  }
  sustained.stats = percentiles(sustained.samples);
  sustained.throughputPerSec = sustained.samples.length / 60;
  result.sustained60s = sustained;
  result.memoryFinal = { ...cgroupMemory(cfg.container), ...procMemory(cfg.container) };

  docker(["rm", "-f", cfg.container]);
  return result;
}

const results = {};
for (const key of Object.keys(VARIANTS)) {
  if (KEEP && KEEP !== key) continue;
  console.log(`\n=== BENCH ${key} ===`);
  results[key] = await runVariant(key);
  console.log(JSON.stringify(results[key].startupMs), JSON.stringify(results[key].httpMix), JSON.stringify(results[key].auth));
}
const file = `${OUT}\\raw-phase10-${variantArg}.json`;
writeFileSync(file, JSON.stringify(results, null, 2));
console.log("\nRAW:", file);
