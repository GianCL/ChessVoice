export interface Env {
  DB: D1Database;
}

interface ScorePayload {
  taskId?: string;
  playerId?: string;
  nickname?: string;
  displayName?: string;
  email?: string;
  fullName?: string;
  age?: number;
  category?: string;
  academy?: string;
  countryCode?: string;
  city?: string;
  completedCount?: number;
  totalCount?: number;
  livesLeft?: number;
  elapsedMs?: number;
}

interface ScoreRow {
  player_id: string;
  nickname: string;
  display_name: string;
  category: string;
  academy: string;
  country_code: string;
  city: string;
  city_norm: string;
  completed_count: number;
  total_count: number;
  lives_left: number;
  elapsed_ms: number;
  updated_at: number;
}

const MAX_RANK = 100;

const CORS_HEADERS: Record<string, string> = {
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type",
};

function json(data: unknown, status = 200): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...CORS_HEADERS },
  });
}

function normalizeText(raw: string): string {
  return raw
    .normalize("NFD")
    .replace(/[\u0300-\u036f]/g, "")
    .toLowerCase()
    .replace(/\s+/g, " ")
    .trim();
}

function cleanPlayerId(raw: unknown): string | null {
  if (typeof raw !== "string") return null;
  const cleaned = raw.trim();
  return /^[A-Za-z0-9\-_]{8,64}$/.test(cleaned) ? cleaned : null;
}

function cleanCountryCode(raw: unknown): string | null {
  if (typeof raw !== "string") return null;
  const cc = raw.trim().toUpperCase();
  return /^[A-Z]{2}$/.test(cc) ? cc : null;
}

function cleanCity(raw: unknown): { display: string; norm: string } | null {
  if (typeof raw !== "string") return null;
  const display = raw.trim().replace(/\s+/g, " ");
  if (display.length < 2 || display.length > 40) return null;
  const norm = normalizeText(display);
  return norm.length >= 2 ? { display, norm } : null;
}

function cleanAcademy(raw: unknown): { display: string; norm: string } {
  if (typeof raw !== "string") return { display: "Independiente", norm: "independiente" };
  const display = raw.trim().replace(/\s+/g, " ").slice(0, 60);
  if (display.length < 2) return { display: "Independiente", norm: "independiente" };
  return { display, norm: normalizeText(display) };
}

function cleanEmail(raw: unknown): string {
  if (typeof raw !== "string") return "";
  const t = raw.trim().slice(0, 120);
  return /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(t) ? t : "";
}

function categoryForAge(age: number): string {
  if (age >= 1 && age <= 8) return "Sub-8";
  if (age >= 9 && age <= 10) return "Sub-10";
  if (age >= 11 && age <= 12) return "Sub-12";
  if (age >= 13 && age <= 14) return "Sub-14";
  if (age >= 15 && age <= 16) return "Sub-16";
  if (age >= 17 && age <= 18) return "Sub-18";
  return "Libre";
}

function formatPublicDisplayName(fullName: string, fallbackNick?: string): string {
  const cleaned = fullName.trim().replace(/\s+/g, " ");
  if (cleaned) {
    const parts = cleaned.split(" ").filter(Boolean);
    const first = parts[0].charAt(0).toUpperCase() + parts[0].slice(1);
    if (parts.length === 1) return first;
    const lastIdx = parts.length >= 4 ? 2 : 1;
    const initial = parts[lastIdx].charAt(0).toUpperCase();
    return initial ? `${first} ${initial}.` : first;
  }
  const fb = (fallbackNick ?? "").trim().slice(0, 20);
  return fb.length >= 2 ? fb : "Jugador";
}

function isStrictlyBetter(
  cand: { completedCount: number; livesLeft: number; elapsedMs: number },
  prev: { completed_count: number; lives_left: number; elapsed_ms: number }
): boolean {
  if (cand.completedCount !== prev.completed_count) return cand.completedCount > prev.completed_count;
  if (cand.livesLeft !== prev.lives_left) return cand.livesLeft > prev.lives_left;
  return cand.elapsedMs < prev.elapsed_ms;
}

async function computeRank(
  db: D1Database,
  scope: "global" | "country" | "city",
  taskId: string,
  playerId: string,
  countryCode: string,
  cityNorm: string
): Promise<number | null> {
  const whereClause =
    scope === "global"
      ? "task_id = ?"
      : scope === "country"
      ? "task_id = ? AND country_code = ?"
      : "task_id = ? AND country_code = ? AND city_norm = ?";
  const binds =
    scope === "global"
      ? [taskId]
      : scope === "country"
      ? [taskId, countryCode]
      : [taskId, countryCode, cityNorm];

  const rows = await db
    .prepare(
      `SELECT player_id FROM leaderboard_scores
       WHERE ${whereClause}
       ORDER BY completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC
       LIMIT ?`
    )
    .bind(...binds, MAX_RANK)
    .all<{ player_id: string }>();

  const idx = (rows.results ?? []).findIndex((r) => r.player_id === playerId);
  return idx >= 0 ? idx + 1 : null;
}

async function pruneOutsideAllTop100(
  db: D1Database,
  taskId: string,
  countryCode: string,
  cityNorm: string
): Promise<void> {
  await db
    .prepare(
      `DELETE FROM leaderboard_scores
       WHERE task_id = ?
         AND player_id NOT IN (
           SELECT player_id FROM (
             SELECT player_id FROM leaderboard_scores
             WHERE task_id = ?
             ORDER BY completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC
             LIMIT 100
           )
         )
         AND (country_code != ? OR player_id NOT IN (
           SELECT player_id FROM (
             SELECT player_id FROM leaderboard_scores
             WHERE task_id = ? AND country_code = ?
             ORDER BY completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC
             LIMIT 100
           )
         ))
         AND (country_code != ? OR city_norm != ? OR player_id NOT IN (
           SELECT player_id FROM (
             SELECT player_id FROM leaderboard_scores
             WHERE task_id = ? AND country_code = ? AND city_norm = ?
             ORDER BY completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC
             LIMIT 100
           )
         ))`
    )
    .bind(taskId, taskId, countryCode, taskId, countryCode, countryCode, cityNorm, taskId, countryCode, cityNorm)
    .run();
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/api/tactics/leaderboard") {
      const taskId = (url.searchParams.get("taskId") ?? "").trim();
      if (!taskId || taskId.length > 120) return json({ error: "taskId requerido" }, 400);

      const rawScope = (url.searchParams.get("scope") ?? "global").trim().toLowerCase();
      const scope = rawScope === "city" || rawScope === "country" ? rawScope : "global";
      const rawLimit = Number(url.searchParams.get("limit") ?? "100");
      const limit = Math.min(Math.max(Number.isFinite(rawLimit) ? Math.floor(rawLimit) : MAX_RANK, 1), MAX_RANK);

      // PRIVACIDAD: JAMÁS se seleccionan ni devuelven `email` ni `full_name` en la respuesta pública.
      let query: string;
      let binds: unknown[];
      if (scope === "city") {
        const cc = cleanCountryCode(url.searchParams.get("country") ?? "");
        const city = cleanCity(url.searchParams.get("city") ?? "");
        if (!cc || !city) return json({ error: "country (ISO-2) y city son requeridos para scope=city" }, 400);
        query = `SELECT player_id, nickname, display_name, category, academy, country_code, city, city_norm, completed_count, total_count, lives_left, elapsed_ms, updated_at
                 FROM leaderboard_scores
                 WHERE task_id = ? AND country_code = ? AND city_norm = ?
                 ORDER BY completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC
                 LIMIT ?`;
        binds = [taskId, cc, city.norm, limit];
      } else if (scope === "country") {
        const cc = cleanCountryCode(url.searchParams.get("country") ?? "");
        if (!cc) return json({ error: "country (ISO-2) es requerido para scope=country" }, 400);
        query = `SELECT player_id, nickname, display_name, category, academy, country_code, city, city_norm, completed_count, total_count, lives_left, elapsed_ms, updated_at
                 FROM leaderboard_scores
                 WHERE task_id = ? AND country_code = ?
                 ORDER BY completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC
                 LIMIT ?`;
        binds = [taskId, cc, limit];
      } else {
        query = `SELECT player_id, nickname, display_name, category, academy, country_code, city, city_norm, completed_count, total_count, lives_left, elapsed_ms, updated_at
                 FROM leaderboard_scores
                 WHERE task_id = ?
                 ORDER BY completed_count DESC, lives_left DESC, elapsed_ms ASC, updated_at ASC
                 LIMIT ?`;
        binds = [taskId, limit];
      }

      const res = await env.DB.prepare(query).bind(...binds).all<ScoreRow>();
      const entries = (res.results ?? []).map((row, idx) => {
        const pubName = (row.display_name || row.nickname || "Jugador").trim();
        return {
          rank: idx + 1,
          playerId: row.player_id,
          nickname: pubName,
          displayName: pubName,
          category: row.category || "Libre",
          academy: row.academy || "Independiente",
          countryCode: row.country_code,
          city: row.city,
          completedCount: row.completed_count,
          totalCount: row.total_count,
          livesLeft: row.lives_left,
          elapsedMs: row.elapsed_ms,
          updatedAtEpochMs: row.updated_at,
        };
      });
      return json({ taskId, scope, limit, entries });
    }

    if (request.method === "POST" && url.pathname === "/api/players/profile") {
      let body: ScorePayload;
      try {
        body = (await request.json()) as ScorePayload;
      } catch {
        return json({ error: "JSON inválido" }, 400);
      }
      const playerId = cleanPlayerId(body.playerId);
      const fullName = typeof body.fullName === "string" ? body.fullName.trim().replace(/\s+/g, " ").slice(0, 80) : "";
      const countryCode = cleanCountryCode(body.countryCode) ?? "PE";
      const city = cleanCity(body.city) ?? { display: "Lima", norm: "lima" };
      const academy = cleanAcademy(body.academy);
      const age = Number.isInteger(Number(body.age)) ? Math.min(Math.max(Number(body.age), 0), 99) : 0;
      const category = categoryForAge(age);
      const displayName = formatPublicDisplayName(fullName, body.nickname);
      const email = cleanEmail(body.email);

      if (!playerId) return json({ error: "playerId inválido" }, 400);
      const now = Date.now();
      await env.DB.prepare(
        `INSERT INTO players_profiles (player_id, email, full_name, display_name, age, category, academy, academy_norm, country_code, city, city_norm, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(player_id) DO UPDATE SET
           email = excluded.email,
           full_name = excluded.full_name,
           display_name = excluded.display_name,
           age = excluded.age,
           category = excluded.category,
           academy = excluded.academy,
           academy_norm = excluded.academy_norm,
           country_code = excluded.country_code,
           city = excluded.city,
           city_norm = excluded.city_norm,
           updated_at = excluded.updated_at`
      )
        .bind(playerId, email, fullName, displayName, age, category, academy.display, academy.norm, countryCode, city.display, city.norm, now)
        .run();

      return json({ ok: true, displayName, category });
    }

    if (request.method === "POST" && url.pathname === "/api/tactics/score") {
      let body: ScorePayload;
      try {
        body = (await request.json()) as ScorePayload;
      } catch {
        return json({ error: "JSON inválido" }, 400);
      }

      const taskId = typeof body.taskId === "string" ? body.taskId.trim() : "";
      const playerId = cleanPlayerId(body.playerId);
      const fullName = typeof body.fullName === "string" ? body.fullName.trim().replace(/\s+/g, " ").slice(0, 80) : "";
      const displayName = formatPublicDisplayName(fullName, body.displayName ?? body.nickname);
      const email = cleanEmail(body.email);
      const age = Number.isInteger(Number(body.age)) ? Math.min(Math.max(Number(body.age), 0), 99) : 0;
      const category = categoryForAge(age);
      const academy = cleanAcademy(body.academy);
      const countryCode = cleanCountryCode(body.countryCode);
      const city = cleanCity(body.city);
      const completedCount = Number(body.completedCount);
      const totalCount = Number(body.totalCount);
      const livesLeft = Number(body.livesLeft);
      const elapsedMs = Number(body.elapsedMs);

      if (!taskId || taskId.length > 120) return json({ error: "taskId inválido" }, 400);
      if (!playerId) return json({ error: "playerId inválido (8-64 chars)" }, 400);
      if (!countryCode) return json({ error: "countryCode debe ser ISO-2" }, 400);
      if (!city) return json({ error: "city inválido (2-40 chars)" }, 400);
      if (!Number.isInteger(totalCount) || totalCount <= 0 || totalCount > 500) return json({ error: "totalCount inválido" }, 400);
      if (!Number.isInteger(completedCount) || completedCount < 0 || completedCount > totalCount) return json({ error: "completedCount inválido" }, 400);
      if (!Number.isInteger(livesLeft) || livesLeft < 0 || livesLeft > 3) return json({ error: "livesLeft debe estar en 0..3" }, 400);
      if (!Number.isFinite(elapsedMs) || elapsedMs <= 0 || elapsedMs > 86_400_000) return json({ error: "elapsedMs inválido" }, 400);

      const existing = await env.DB.prepare(
        `SELECT completed_count, lives_left, elapsed_ms
         FROM leaderboard_scores
         WHERE task_id = ? AND player_id = ?`
      )
        .bind(taskId, playerId)
        .first<{ completed_count: number; lives_left: number; elapsed_ms: number }>();

      const updated = !existing || isStrictlyBetter({ completedCount, livesLeft, elapsedMs }, existing);
      if (updated) {
        const now = Date.now();
        await env.DB.prepare(
          `INSERT INTO leaderboard_scores (task_id, player_id, nickname, display_name, email, full_name, age, category, academy, academy_norm, country_code, city, city_norm, completed_count, total_count, lives_left, elapsed_ms, updated_at)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
           ON CONFLICT(task_id, player_id) DO UPDATE SET
             nickname = excluded.nickname,
             display_name = excluded.display_name,
             email = excluded.email,
             full_name = excluded.full_name,
             age = excluded.age,
             category = excluded.category,
             academy = excluded.academy,
             academy_norm = excluded.academy_norm,
             country_code = excluded.country_code,
             city = excluded.city,
             city_norm = excluded.city_norm,
             completed_count = excluded.completed_count,
             total_count = excluded.total_count,
             lives_left = excluded.lives_left,
             elapsed_ms = excluded.elapsed_ms,
             updated_at = excluded.updated_at`
        )
          .bind(taskId, playerId, displayName, displayName, email, fullName, age, category, academy.display, academy.norm, countryCode, city.display, city.norm, completedCount, totalCount, livesLeft, Math.floor(elapsedMs), now)
          .run();

        await pruneOutsideAllTop100(env.DB, taskId, countryCode, city.norm);
      }

      const [rankGlobal, rankCountry, rankCity] = await Promise.all([
        computeRank(env.DB, "global", taskId, playerId, countryCode, city.norm),
        computeRank(env.DB, "country", taskId, playerId, countryCode, city.norm),
        computeRank(env.DB, "city", taskId, playerId, countryCode, city.norm),
      ]);

      return json({
        ok: true,
        updated,
        displayName,
        category,
        rankGlobal,
        rankCountry,
        rankCity,
        inAnyTop100: rankGlobal !== null || rankCountry !== null || rankCity !== null,
      });
    }

    return json({ error: "Ruta no encontrada" }, 404);
  },
};
