// Benchmark Fase 6 - cache Redis: Quarkus JVM com cache LIGADO vs DESLIGADO
// (@SystemDefault CACHE_ENABLED) sob polling concorrente simulando clientes.
// Uso: node tools/benchmark/bench-cache.mjs [off|on|both] [users]
//   users: usuarios virtuais (default 100; aceite 1000 via argumento).
// Requisitos: Docker sob no ar; rede lal-bench; imagens postgres:16 e
// redis:7-alpine; imagem da app lal-bench-quarkus:cache (Dockerfile fase11).
// Medidas: p50/p95/p99 por endpoint, throughput, erros, SQLs executados no
// Postgres (pg_stat_statements delta), hit-rate estimado (queries evitadas),
// memoria do Redis (INFO memory). Saida: docs/benchmark/raw-cache.json.
// Desvios documentados no relatorio REDIS-CACHE-REPORT.md.

import { spawnSync } from "node:child_process";
import { mkdirSync, writeFileSync } from "node:fs";
import { performance } from "node:perf_hooks";
import { createHmac } from "node:crypto";

const ROOT = process.cwd();
const OUT = `${ROOT}\\docs\\benchmark`;
mkdirSync(OUT, { recursive: true });

const variantArg = (process.argv[2] || "both").toLowerCase();
const USERS = Number.parseInt(process.argv[3] || "100", 10);
const DURATION_MS = 30000;
const SEC = "u9V7Kf6rM9zQ8Yx2pL5cD0sA7nE4bH1jQw3tR6yU8iM=";
const PORT_OFF = 18082;
const PORT_ON = 18083;
const PG = "lal-cache-postgres";
const REDIS = "lal-cache-redis";

function b64u(b) { return Buffer.from(b).toString("base64url"); }
function mint(sub, isAdmin, expSec) {
  const now = Math.floor(Date.now() / 1000);
  const h = b64u(JSON.stringify({ alg: "HS256", typ: "JWT" }));
  const p = b64u(JSON.stringify({ sub, isAdmin, tokenVersion: "11111111-1111-1111-1111-111111111111", iat: now, exp: now + expSec }));
  const sig = createHmac("sha256", Buffer.from(SEC, "base64")).update(`${h}.${p}`).digest();
  return `${h}.${p}.${b64u(sig)}`;
}

function docker(args, opts = {}) {
  const r = spawnSync("docker", args, { encoding: "utf8", timeout: opts.timeout || 180000, ...opts });
  return { code: r.status, out: (r.stdout || "") + (r.stderr || "") };
}

function psql(sql) {
  const r = docker(["exec", PG, "psql", "-U", "lal_user", "-d", "lal_bench_cache", "-t", "-A", "-c", sql], { timeout: 60000 });
  return r.out.trim();
}

function sleep(ms) { return new Promise((r) => setTimeout(r, ms)); }

async function waitHealth(port, timeoutMs = 180000) {
  const t0 = performance.now();
  while (performance.now() - t0 < timeoutMs) {
    try {
      const r = await fetch(`http://localhost:${port}/actuator/health`, { signal: AbortSignal.timeout(2000) });
      if (r.ok) return Math.round(performance.now() - t0);
    } catch {}
    await sleep(500);
  }
  return null;
}

function percentiles(samples) {
  const s = [...samples].sort((a, b) => a - b);
  const at = (p) => s.length ? s[Math.min(s.length - 1, Math.floor((p / 100) * s.length))] : null;
  return {
    n: s.length,
    p50: at(50), p95: at(95), p99: at(99),
    max: s[s.length - 1] ?? null,
    mean: s.length ? s.reduce((a, b) => a + b, 0) / s.length : null,
  };
}

async function jsonOrNull(res) {
  try { return await res.json(); } catch { return null; }
}

async function createUsers(base, count) {
  // Signup: POST /user {email,password} (nickname gerado no servidor).
  // Login: POST /user/auth {email,password} -> data.token.
  const users = [];
  for (let i = 0; i < count; i++) {
    const email = `cachebench-${i}@email.com`;
    const nickname = `CacheBench${i}`;
    try {
      await fetch(`${base}/user`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password: "12345678" }),
        signal: AbortSignal.timeout(10000),
      }).then((r) => r.text().catch(() => ""));
    } catch {}
    try {
      const r = await fetch(`${base}/user/auth`, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        body: JSON.stringify({ email, password: "12345678" }),
        signal: AbortSignal.timeout(10000),
      });
      const j = await jsonOrNull(r);
      if (j?.data?.token) users.push({ token: j.data.token, email, nickname });
    } catch {}
  }
  return users;
}

const ENDPOINTS = [
  ["/user/me", "profile"],
  ["/user/items?page=0&size=20", "inventory"],
  ["/shop/offers?page=0&size=20", "offers"],
  ["/user/transactions?page=0&size=20", "transactions"],
  ["/friend?page=0&size=20", "friends"],
  ["/ticket/my?page=0&size=20", "tickets"],
];

async function runLoad(base, users, durationMs) {
  const stats = new Map(ENDPOINTS.map(([, name]) => [name, { samples: [], errors: 0 }]));
  const deadline = Date.now() + durationMs;
  let stopped = false;

  async function worker(user, offset) {
    let i = offset;
    while (!stopped && Date.now() < deadline) {
      const [path, name] = ENDPOINTS[i % ENDPOINTS.length];
      i++;
      const bucket = stats.get(name);
      const s = performance.now();
      try {
        const r = await fetch(base + path, {
          headers: { Authorization: `Bearer ${user.token}` },
          signal: AbortSignal.timeout(10000),
        });
        bucket.samples.push(performance.now() - s);
        if (r.status >= 500) bucket.errors++;
        await r.text().catch(() => "");
      } catch {
        bucket.errors++;
        bucket.samples.push(performance.now() - s);
      }
    }
  }

  const workers = users.map((u, idx) => worker(u, idx % ENDPOINTS.length));
  await Promise.all(workers);
  stopped = true;

  const result = {};
  let total = 0;
  for (const [, name] of ENDPOINTS) {
    const b = stats.get(name);
    total += b.samples.length;
    result[name] = { ...percentiles(b.samples), errors: b.errors };
  }
  result.totalRequests = total;
  result.throughputPerSec = total / (durationMs / 1000);
  result.durationSec = durationMs / 1000;
  return result;
}

function sqlSnapshot() {
  const num = (sql) => {
    const m = psql(sql).match(/\d+/g);
    return m ? Number(m[m.length - 1]) : 0;
  };
  return {
    calls: num("SELECT COALESCE(SUM(calls),0)::bigint FROM pg_stat_statements;"),
    rows: num("SELECT COALESCE(SUM(rows),0)::bigint FROM pg_stat_statements;"),
  };
}

function redisInfo() {
  const r = docker(["exec", REDIS, "redis-cli", "-a", "benchpass", "--no-auth-warning", "INFO", "memory"]);
  const used = Number((r.out.match(/used_memory:(\d+)/) || [])[1] || 0);
  const keys = docker(["exec", REDIS, "redis-cli", "-a", "benchpass", "--no-auth-warning", "DBSIZE"]);
  return { usedMemoryBytes: used, dbsize: keys.out.trim() };
}

const COMMON_ENV = [
  // Perfil dev (lê env); o perfil test força %test.app.cache.enabled=false,
  // o que invalidaria a variante ON. Secret/rate-limit replicados via env.
  "-e", "QUARKUS_PROFILE=dev",
  "-e", "DB_URL=jdbc:postgresql://lal-cache-postgres:5432/lal_bench_cache",
  "-e", "DB_USER=lal_user",
  "-e", "DB_PASSWORD=lal_pass",
  "-e", "QUARKUS_DATASOURCE_DEVSERVICES_ENABLED=false",
  "-e", "JWT_SECRET=" + SEC,
  "-e", "JWT_EXPIRATION=99999999999",
  "-e", "REFRESH_EXPIRATION=7776000000",
  "-e", "REFRESH_RECOVERY_WINDOW=300000",
  "-e", "RATE_LIMIT_ENABLED=false",
  "-e", "ADMIN_BOOTSTRAP_PASSWORD=lalAdmin2026",
  "-e", "CLIENT_ID=bench-client-id",
  "-e", "CLOUDFLARE_TOKEN=bench",
  "-e", "CLOUDFLARE_ACCESS_KEY_ID=bench",
  "-e", "CLOUDFLARE_SECRET_ACCESS_KEY=bench",
  "-e", "CLOUDFLARE_BUCKET_NAME=bench-bucket",
  "-e", "CLOUDFLARE_PUBLIC_URL=http://localhost/bench",
  "-e", "CORS_ALLOWED_ORIGINS=http://localhost:5173",
  "-e", "REDIS_HOST=lal-cache-redis",
  "-e", "REDIS_PORT=6379",
  "-e", "REDIS_PASSWORD=benchpass",
];

async function runVariant(variant) {
  const cacheOn = variant === "on";
  const container = cacheOn ? "lal-cache-api-on" : "lal-cache-api-off";
  const port = cacheOn ? PORT_ON : PORT_OFF;
  const base = `http://localhost:${port}`;
  const result = { variant, cacheEnabled: cacheOn, usersRequested: USERS, measuredAt: new Date().toISOString() };

  docker(["rm", "-f", container]);
  const env = [...COMMON_ENV, "-e", `CACHE_ENABLED=${cacheOn}`];
  const run = docker(["run", "-d", "--name", container, "--network", "lal-bench",
    "--memory=1g", "--cpus=4", "-p", `${port}:8080`, ...env, "lal-bench-quarkus:cache"], { timeout: 60000 });
  if (run.code !== 0) { result.startupError = run.out.slice(-2000); return result; }

  const startupMs = await waitHealth(port);
  if (startupMs == null) {
    result.startupError = "health nao subiu em 180s";
    result.logs = docker(["logs", "--tail", "60", container]).out.slice(-4000);
    docker(["rm", "-f", container]);
    return result;
  }
  result.startupMs = startupMs;

  const users = await createUsers(base, USERS);
  result.usersCreated = users.length;
  if (users.length === 0) { result.error = "nenhum usuario criado"; docker(["rm", "-f", container]); return result; }

  // warm-up (excluido da medicao): aquece JIT e, na variante ON, popula o cache
  await runLoad(base, users.slice(0, Math.min(users.length, 10)), 5000);

  if (cacheOn) docker(["exec", REDIS, "redis-cli", "-a", "benchpass", "--no-auth-warning", "FLUSHALL"]);

  const before = sqlSnapshot();
  const load = await runLoad(base, users, DURATION_MS);
  const after = sqlSnapshot();

  result.load = load;
  result.sql = {
    callsBefore: before.calls, callsAfter: after.calls, callsDelta: after.calls - before.calls,
    rowsBefore: before.rows, rowsAfter: after.rows, rowsDelta: after.rows - before.rows,
    perRequest: (after.calls - before.calls) / Math.max(load.totalRequests, 1),
  };
  result.redis = cacheOn ? redisInfo() : null;
  result.errorsTotal = Object.values(load).reduce((acc, v) => acc + (v && typeof v.errors === "number" ? v.errors : 0), 0);

  docker(["rm", "-f", container]);
  return result;
}

async function main() {
  docker(["network", "create", "lal-bench"]);
  docker(["rm", "-f", PG, REDIS]);

  const pgRun = docker(["run", "-d", "--name", PG, "--network", "lal-bench",
    "-e", "POSTGRES_DB=lal_bench_cache", "-e", "POSTGRES_USER=lal_user", "-e", "POSTGRES_PASSWORD=lal_pass",
    "-e", "POSTGRES_INITDB_ARGS=--data-checksums",
    "-v", `${ROOT}\\docker\\postgres:/docker-entrypoint-initdb.d:ro`,
    "postgres:16"], { timeout: 120000 });
  if (pgRun.code !== 0) { console.error("postgres nao subiu:\n" + pgRun.out.slice(-2000)); process.exit(1); }

  // pg_isready ate aceitar
  for (let i = 0; i < 60; i++) {
    const r = docker(["exec", PG, "pg_isready", "-U", "lal_user", "-d", "lal_bench_cache"]);
    if (r.out.includes("accepting connections")) break;
    await sleep(1000);
  }
  // pg_stat_statements exige shared_preload_libraries; ativa via ALTER SYSTEM + restart se necessario
  let ext = psql("SELECT 1 FROM pg_extension WHERE extname='pg_stat_statements';");
  if (ext !== "1") {
    psql("ALTER SYSTEM SET shared_preload_libraries = 'pg_stat_statements';");
    docker(["restart", PG]);
    for (let i = 0; i < 60; i++) {
      const r = docker(["exec", PG, "pg_isready", "-U", "lal_user", "-d", "lal_bench_cache"]);
      if (r.out.includes("accepting connections")) break;
      await sleep(1000);
    }
    psql("CREATE EXTENSION IF NOT EXISTS pg_stat_statements;");
    psql("SELECT pg_stat_statements_reset();");
  }

  const redisRun = docker(["run", "-d", "--name", REDIS, "--network", "lal-bench",
    "redis:7-alpine", "redis-server", "--requirepass", "benchpass", "--maxmemory", "256mb",
    "--maxmemory-policy", "volatile-lru", "--appendonly", "no", "--save", ""], { timeout: 120000 });
  if (redisRun.code !== 0) { console.error("redis nao subiu:\n" + redisRun.out.slice(-2000)); process.exit(1); }
  await sleep(2000);

  const variants = variantArg === "both" ? ["off", "on"] : [variantArg];
  const results = {};
  for (const v of variants) {
    console.log(`\n=== CACHE ${v.toUpperCase()} (users=${USERS}) ===`);
    results[v] = await runVariant(v);
    const l = results[v].load;
    console.log(JSON.stringify({
      startupMs: results[v].startupMs, usersCreated: results[v].usersCreated,
      throughputPerSec: l?.throughputPerSec, sqlPerRequest: results[v].sql?.perRequest,
      errors: results[v].errorsTotal,
    }));
  }

  const file = `${OUT}\\raw-cache.json`;
  writeFileSync(file, JSON.stringify(results, null, 2));
  console.log("\nRAW:", file);

  docker(["rm", "-f", PG, REDIS]);
}

main().catch((e) => { console.error(e); process.exit(1); });
