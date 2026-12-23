export interface Env {
  DB: D1Database;
}

interface ScorePayload {
  taskId?: string;
  nickname?: string;
  completedCount?: number;
  totalCount?: number;
  livesLeft?: number;
  elapsedMs?: number;
}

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

function cleanNickname(raw: unknown): string | null {
  if (typeof raw !== "string") return null;
  const cleaned = raw.trim().replace(/[^A-Za-z0-9ÁÉÍÓÚáéíóúÑñ_\- ]/g, "").trim();
  if (cleaned.length < 3 || cleaned.length > 20) return null;
  return cleaned;
}

function isStrictlyBetter(
  cand: { completedCount: number; livesLeft: number; elapsedMs: number },
  prev: { completed_count: number; lives_left: number; elapsed_ms: number }
): boolean {
  if (cand.completedCount !== prev.completed_count) return cand.completedCount > prev.completed_count;
  if (cand.livesLeft !== prev.lives_left) return cand.livesLeft > prev.lives_left;
  return cand.elapsedMs < prev.elapsed_ms;
}

export default {
  async fetch(request: Request, env: Env): Promise<Response> {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }
    const url = new URL(request.url);

    if (request.method === "GET" && url.pathname === "/api/tactics/leaderboard") {
      const taskId = (url.searchParams.get("taskId") ?? "").trim();
      if (!taskId || taskId.length > 120) {
        return json({ error: "taskId requerido" }, 400);
      }
      const rawLimit = Number(url.searchParams.get("limit") ?? "50");
      const limit = Math.min(Math.max(Number.isFinite(rawLimit) ? Math.floor(rawLimit) : 50, 1), 100);

      const res = await env.DB.prepare(
        `SELECT nickname, completed_count, total_count, lives_left, elapsed_ms, updated_at_ms
         FROM leaderboard_scores
         WHERE task_id = ?
         ORDER BY completed_count DESC, lives_left DESC, elapsed_ms ASC
         LIMIT ?`
      ).bind(taskId, limit).all<{
        nickname: string;
        completed_count: number;
        total_count: number;
        lives_left: number;
        elapsed_ms: number;
        updated_at_ms: number;
      }>();

      const entries = (res.results ?? []).map((row, idx) => ({
        rank: idx + 1,
        nickname: row.nickname,
        completedCount: row.completed_count,
        totalCount: row.total_count,
        livesLeft: row.lives_left,
        elapsedMs: row.elapsed_ms,
        updatedAtEpochMs: row.updated_at_ms,
      }));
      return json({ taskId, entries });
    }

    if (request.method === "POST" && url.pathname === "/api/tactics/score") {
      let body: ScorePayload;
      try {
        body = (await request.json()) as ScorePayload;
      } catch {
        return json({ error: "JSON inválido" }, 400);
      }

      const taskId = typeof body.taskId === "string" ? body.taskId.trim() : "";
      const nickname = cleanNickname(body.nickname);
      const completedCount = Number(body.completedCount);
      const totalCount = Number(body.totalCount);
      const livesLeft = Number(body.livesLeft);
      const elapsedMs = Number(body.elapsedMs);

      if (!taskId || taskId.length > 120) return json({ error: "taskId inválido" }, 400);
      if (!nickname) return json({ error: "nickname debe tener entre 3 y 20 caracteres válidos" }, 400);
      if (!Number.isInteger(totalCount) || totalCount <= 0 || totalCount > 500) return json({ error: "totalCount inválido" }, 400);
      if (!Number.isInteger(completedCount) || completedCount < 0 || completedCount > totalCount) return json({ error: "completedCount inválido" }, 400);
      if (!Number.isInteger(livesLeft) || livesLeft < 0 || livesLeft > 3) return json({ error: "livesLeft debe estar en 0..3" }, 400);
      if (!Number.isFinite(elapsedMs) || elapsedMs <= 0 || elapsedMs > 86_400_000) return json({ error: "elapsedMs inválido" }, 400);

      const existing = await env.DB.prepare(
        `SELECT completed_count, lives_left, elapsed_ms
         FROM leaderboard_scores
         WHERE task_id = ? AND nickname = ?`
      ).bind(taskId, nickname).first<{
        completed_count: number;
        lives_left: number;
        elapsed_ms: number;
      }>();

      if (existing && !isStrictlyBetter({ completedCount, livesLeft, elapsedMs }, existing)) {
        return json({ updated: false, reason: "Marca existente igual o mejor" });
      }

      const now = Date.now();
      await env.DB.prepare(
        `INSERT INTO leaderboard_scores (task_id, nickname, completed_count, total_count, lives_left, elapsed_ms, updated_at_ms)
         VALUES (?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(task_id, nickname) DO UPDATE SET
           completed_count = excluded.completed_count,
           total_count = excluded.total_count,
           lives_left = excluded.lives_left,
           elapsed_ms = excluded.elapsed_ms,
           updated_at_ms = excluded.updated_at_ms`
      ).bind(taskId, nickname, completedCount, totalCount, livesLeft, Math.floor(elapsedMs), now).run();

      return json({ updated: true, taskId, nickname });
    }

    return json({ error: "Ruta no encontrada" }, 404);
  },
};
