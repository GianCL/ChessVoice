import {
  evaluateRelayEligibility,
  executeLichessRoundPush,
  isValidLichessRoundId,
  timingSafeEqualStrings,
  type LichessBroadcastMappingRow,
  type LichessRelayStatus,
} from "./lichess_relay.ts";

export interface Env {
  DB: D1Database;
  GOOGLE_WEB_CLIENT_ID?: string;
  LICHESS_BROADCAST_TOKEN?: string;
  BROADCAST_ADMIN_SECRET?: string;
}

interface UserProgressRow {
  google_sub: string;
  player_id: string;
  profile_json: string;
  academy_json: string;
  coach_json: string;
  dino_records_json: string;
  updated_at: number;
}

interface SyncPushPayload {
  playerId?: string;
  profileJson?: string;
  academyJson?: string;
  coachJson?: string;
  dinoRecordsJson?: string;
  updatedAt?: number;
}

interface VerifiedGoogleUser {
  sub: string;
  aud: string;
  exp: number;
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
  "Access-Control-Allow-Headers": "Content-Type, Authorization",
};

const MAX_SYNC_FIELD_BYTES = 131_072; // 128 KB por sección para proteger el plan gratuito D1

async function verifyGoogleIdToken(request: Request, env: Env): Promise<VerifiedGoogleUser | null> {
  const auth = request.headers.get("Authorization") ?? "";
  if (!auth.startsWith("Bearer ")) return null;
  const token = auth.slice(7).trim();
  if (token.length < 40 || token.length > 4096) return null;

  try {
    const resp = await fetch(`https://oauth2.googleapis.com/tokeninfo?id_token=${encodeURIComponent(token)}`);
    if (!resp.ok) return null;
    const data = (await resp.json()) as Record<string, unknown>;
    const sub = typeof data.sub === "string" ? data.sub.trim() : "";
    const aud = typeof data.aud === "string" ? data.aud.trim() : "";
    const iss = typeof data.iss === "string" ? data.iss.trim() : "";
    const exp = Number(data.exp ?? 0);
    const nowSec = Math.floor(Date.now() / 1000);

    if (!sub || sub.length > 128) return null;
    if (iss !== "https://accounts.google.com" && iss !== "accounts.google.com") return null;
    if (!Number.isFinite(exp) || exp <= nowSec) return null;

    const expectedAud = (env.GOOGLE_WEB_CLIENT_ID ?? "").trim();
    if (expectedAud && aud !== expectedAud) return null;

    return { sub, aud, exp };
  } catch {
    return null;
  }
}

function safeJsonText(raw: unknown, fallback = "{}"): string {
  if (typeof raw !== "string") return fallback;
  if (raw.length > MAX_SYNC_FIELD_BYTES) return fallback;
  const trimmed = raw.trim();
  return trimmed.length === 0 ? fallback : trimmed;
}

function json(data: unknown, status = 200, extraHeaders?: Record<string, string>): Response {
  return new Response(JSON.stringify(data), {
    status,
    headers: { "Content-Type": "application/json; charset=utf-8", ...CORS_HEADERS, ...(extraHeaders ?? {}) },
  });
}

function html(body: string, status = 200): Response {
  return new Response(body, {
    status,
    headers: { "Content-Type": "text/html; charset=utf-8" },
  });
}

const HOME_HTML = `<!doctype html>
<html lang="es">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Reyes del Ajedrez — Entrenamiento profesional de ajedrez</title>
  <style>
    :root { color-scheme: dark; }
    body { margin: 0; font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif; background: #0f172a; color: #e2e8f0; display: flex; min-height: 100vh; align-items: center; justify-content: center; padding: 24px; }
    main { max-width: 640px; width: 100%; background: #1e293b; border: 1px solid #334155; border-radius: 16px; padding: 32px; box-shadow: 0 20px 40px rgba(0,0,0,.35); }
    .badge { display: inline-block; font-size: 12px; font-weight: 700; color: #fbbf24; background: rgba(251,191,36,.12); border: 1px solid rgba(251,191,36,.35); padding: 4px 10px; border-radius: 999px; letter-spacing: .04em; }
    h1 { margin: 14px 0 8px; font-size: 28px; color: #f8fafc; }
    p { line-height: 1.6; color: #cbd5e1; }
    a { color: #38bdf8; text-decoration: none; font-weight: 600; }
    a:hover { text-decoration: underline; }
    .actions { margin-top: 22px; display: flex; flex-wrap: wrap; gap: 12px; }
    .btn { display: inline-block; padding: 10px 16px; border-radius: 10px; background: #059669; color: #fff; font-weight: 600; }
    .btn-sec { display: inline-block; padding: 10px 16px; border-radius: 10px; border: 1px solid #475569; color: #e2e8f0; font-weight: 600; }
    footer { margin-top: 24px; font-size: 13px; color: #94a3b8; border-top: 1px solid #334155; padding-top: 14px; }
  </style>
</head>
<body>
  <main>
    <span class="badge">ENTRENAMIENTO PROFESIONAL</span>
    <h1>Reyes del Ajedrez</h1>
    <p>
      Aplicación Android de entrenamiento profesional de ajedrez con control por voz
      <strong>Chess Voice</strong> 100&nbsp;% offline, 30 niveles calibrados con Stockfish&nbsp;19
      y Rodent&nbsp;IV, Academia interactiva, Profesor con IA y retos competitivos de
      <strong>Dino Tácticas</strong> con ranking por ciudad, país y mundial.
    </p>
    <p>
      Contacto y soporte: <a href="mailto:gifer64@gmail.com">gifer64@gmail.com</a>
    </p>
    <div class="actions">
      <a class="btn" href="/privacidad">Política de Privacidad</a>
      <a class="btn-sec" href="mailto:gifer64@gmail.com">Contactar soporte</a>
    </div>
    <footer>
      © 2026 Reyes del Ajedrez · Servicio oficial de rankings de Dino Tácticas.
    </footer>
  </main>
</body>
</html>`;

const PRIVACY_HTML = `<!doctype html>
<html lang="es">
<head>
  <meta charset="utf-8" />
  <meta name="viewport" content="width=device-width, initial-scale=1" />
  <title>Política de Privacidad — Reyes del Ajedrez</title>
  <style>
    :root { color-scheme: dark; }
    body { margin: 0; font-family: system-ui, -apple-system, Segoe UI, Roboto, sans-serif; background: #0f172a; color: #e2e8f0; padding: 24px; line-height: 1.65; }
    main { max-width: 720px; margin: 24px auto; background: #1e293b; border: 1px solid #334155; border-radius: 16px; padding: 32px; box-shadow: 0 20px 40px rgba(0,0,0,.35); }
    h1 { margin-top: 0; font-size: 26px; color: #f8fafc; }
    h2 { margin-top: 24px; font-size: 18px; color: #fbbf24; }
    p, li { color: #cbd5e1; }
    ul { padding-left: 20px; }
    a { color: #38bdf8; text-decoration: none; font-weight: 600; }
    a:hover { text-decoration: underline; }
    .highlight { background: rgba(16,185,129,.12); border: 1px solid rgba(16,185,129,.35); border-radius: 10px; padding: 12px 14px; color: #d1fae5; }
    footer { margin-top: 28px; font-size: 13px; color: #94a3b8; border-top: 1px solid #334155; padding-top: 14px; }
  </style>
</head>
<body>
  <main>
    <p><a href="/">← Volver a Reyes del Ajedrez</a></p>
    <h1>Política de Privacidad</h1>
    <p><strong>Aplicación:</strong> Reyes del Ajedrez (<code>com.chessvoice.app</code>)<br />
    <strong>Última actualización:</strong> 23 de diciembre de 2026</p>

    <h2>1. Datos que solicitamos</h2>
    <p>El uso de la aplicación de ajedrez, voz y entrenamiento funciona también en modo offline sin necesidad de crear una cuenta. Cuando el jugador decide crear su perfil opcional para participar en el ranking online de <strong>Dino Tácticas</strong> o inicia sesión con Google, solicitamos:</p>
    <ul>
      <li><strong>Correo electrónico</strong> y <strong>nombre completo</strong> (obtenidos mediante Google Sign-In o ingresados voluntariamente por el usuario).</li>
      <li><strong>Edad</strong> (para asignar automáticamente su categoría: Sub-8, Sub-10, Sub-12, Sub-14, Sub-16, Sub-18 o Open).</li>
      <li><strong>País</strong> (código ISO-2), <strong>ciudad</strong> y <strong>academia o club</strong> (o <em>Independiente</em>).</li>
    </ul>
    <p>La aplicación <strong>no</strong> graba, almacena ni envía audio del micrófono a ningún servidor: el reconocimiento de voz <em>Chess Voice</em> se procesa íntegramente de forma local en el dispositivo.</p>

    <h2>2. Uso exclusivo de los datos</h2>
    <p>Los datos del perfil se utilizan <strong>exclusivamente</strong> para:</p>
    <ul>
      <li>Crear e identificar el perfil del jugador dentro de la aplicación.</li>
      <li>Calcular y mostrar las clasificaciones de <strong>Dino Tácticas</strong> (Local, Ciudad, País y Mundial).</li>
    </ul>
    <p>No vendemos, alquilamos ni compartimos datos personales con terceros ni mostramos publicidad.</p>

    <h2>3. Privacidad estricta en los rankings públicos</h2>
    <p class="highlight">
      El <strong>correo electrónico</strong> y el <strong>nombre completo</strong> nunca se muestran ni se devuelven en las respuestas públicas de los rankings. En las tablas de clasificación únicamente se muestra el <strong>nombre abreviado</strong> (por ejemplo, <em>«Mateo G.»</em>), la <strong>categoría</strong>, la <strong>academia</strong>, la ciudad/país y el resultado deportivo (ejercicios completados, vidas y tiempo).
    </p>

    <h2>4. Almacenamiento y seguridad</h2>
    <p>El perfil se guarda localmente en el dispositivo del usuario y, al enviar una marca competitiva a Dino Tácticas, se transmite cifrado mediante HTTPS a nuestra base de datos en Cloudflare D1.</p>

    <h2>5. Eliminación de datos y contacto</h2>
    <p>Cualquier jugador, padre, madre o tutor puede solicitar la revisión o eliminación total de sus datos personales en cualquier momento escribiendo a <a href="mailto:gifer64@gmail.com">gifer64@gmail.com</a> con el asunto <em>«Eliminación de datos — Reyes del Ajedrez»</em>.</p>

    <footer>
      © 2026 Reyes del Ajedrez · Contacto: <a href="mailto:gifer64@gmail.com">gifer64@gmail.com</a>
    </footer>
  </main>
</body>
</html>`;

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
  return "Open";
}

const GENERIC_RANK_NAMES = new Set([
  "jugador",
  "invitado",
  "guest",
  "anonimo",
  "anonymous",
  "player",
  "usuario",
  "user",
  "sin nombre",
  "n/a",
  "-",
  "—",
]);

function isValidRankedName(raw: string): boolean {
  const norm = normalizeText(raw);
  if (norm.length < 2) return false;
  return !GENERIC_RANK_NAMES.has(norm);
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
  return fb.length >= 2 ? fb : "";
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
  async fetch(request: Request, env: Env, ctx?: ExecutionContext): Promise<Response> {
    if (request.method === "OPTIONS") {
      return new Response(null, { status: 204, headers: CORS_HEADERS });
    }
    const url = new URL(request.url);

    if (request.method === "GET" && (url.pathname === "/" || url.pathname === "")) {
      return html(HOME_HTML, 200);
    }

    if (request.method === "GET" && (url.pathname === "/privacidad" || url.pathname === "/privacidad/")) {
      return html(PRIVACY_HTML, 200);
    }

    // === AUT-CHESSVOICE-27: Sincronización privada en la nube (Google ID Token + D1) ===
    if (request.method === "GET" && url.pathname === "/api/sync/pull") {
      const user = await verifyGoogleIdToken(request, env);
      if (!user) return json({ error: "No autorizado: Google ID Token inválido o expirado" }, 401);

      const row = await env.DB.prepare(
        `SELECT player_id, profile_json, academy_json, coach_json, dino_records_json, updated_at
         FROM user_progress
         WHERE google_sub = ?`
      )
        .bind(user.sub)
        .first<Omit<UserProgressRow, "google_sub">>();

      if (!row) {
        return json({ exists: false }, 200);
      }

      return json({
        exists: true,
        playerId: row.player_id,
        profileJson: row.profile_json,
        academyJson: row.academy_json,
        coachJson: row.coach_json,
        dinoRecordsJson: row.dino_records_json,
        updatedAt: row.updated_at,
      });
    }

    if (request.method === "POST" && url.pathname === "/api/sync/push") {
      const user = await verifyGoogleIdToken(request, env);
      if (!user) return json({ error: "No autorizado: Google ID Token inválido o expirado" }, 401);

      let body: SyncPushPayload;
      try {
        body = (await request.json()) as SyncPushPayload;
      } catch {
        return json({ error: "JSON inválido" }, 400);
      }

      const incomingPlayerId = cleanPlayerId(body.playerId);
      if (!incomingPlayerId) return json({ error: "playerId inválido" }, 400);

      const rawUpdatedAt = Number(body.updatedAt ?? Date.now());
      const now = Date.now();
      const updatedAt = Number.isFinite(rawUpdatedAt) && rawUpdatedAt > 0
        ? Math.min(Math.floor(rawUpdatedAt), now + 300_000)
        : now;

      const profileJson = safeJsonText(body.profileJson);
      const academyJson = safeJsonText(body.academyJson);
      const coachJson = safeJsonText(body.coachJson);
      const dinoRecordsJson = safeJsonText(body.dinoRecordsJson);

      const existing = await env.DB.prepare(
        `SELECT player_id, profile_json, academy_json, coach_json, dino_records_json, updated_at
         FROM user_progress WHERE google_sub = ?`
      )
        .bind(user.sub)
        .first<Omit<UserProgressRow, "google_sub">>();

      // AUT-94: fusión monótona en servidor (nunca descarta progreso por reloj desfasado ni LWW destructivo)
      const parseObj = (raw: string): Record<string, unknown> => {
        try {
          const parsed = JSON.parse(raw);
          return parsed && typeof parsed === "object" && !Array.isArray(parsed)
            ? (parsed as Record<string, unknown>)
            : {};
        } catch {
          return {};
        }
      };
      const isBetterDinoRecord = (cand: Record<string, unknown>, cur: Record<string, unknown>): boolean => {
        const cComp = Number(cand.completedCount ?? 0);
        const curComp = Number(cur.completedCount ?? 0);
        if (cComp !== curComp) return cComp > curComp;
        const cLives = Number(cand.livesLeft ?? 0);
        const curLives = Number(cur.livesLeft ?? 0);
        if (cLives !== curLives) return cLives > curLives;
        const cElapsed = Number(cand.elapsedMs ?? Number.MAX_SAFE_INTEGER);
        const curElapsed = Number(cur.elapsedMs ?? Number.MAX_SAFE_INTEGER);
        if (cElapsed !== curElapsed) return cElapsed < curElapsed;
        return Number(cand.recordedAtEpochMs ?? 0) > Number(cur.recordedAtEpochMs ?? 0);
      };
      const outcomeRank = (v: unknown): number => (v === "WON" ? 2 : v === "DRAWN" ? 1 : 0);

      let mergedProfileJson = profileJson;
      let mergedAcademyJson = academyJson;
      let mergedCoachJson = coachJson;
      let mergedDinoRecordsJson = dinoRecordsJson;
      let mergedUpdatedAt = updatedAt;

      if (existing) {
        mergedUpdatedAt = Math.max(updatedAt, Number(existing.updated_at ?? 0), now);
        const incomingNewer = updatedAt >= Number(existing.updated_at ?? 0);

        // Academy union
        const exAc = parseObj(existing.academy_json);
        const inAc = parseObj(academyJson);
        const unionStr = (a: unknown, b: unknown): string[] => {
          const set = new Set<string>();
          if (Array.isArray(a)) for (const x of a) if (typeof x === "string") set.add(x);
          if (Array.isArray(b)) for (const x of b) if (typeof x === "string") set.add(x);
          return Array.from(set);
        };
        const exDay = Number(exAc.lastLessonEpochDay ?? 0);
        const inDay = Number(inAc.lastLessonEpochDay ?? 0);
        const mergedAc = {
          ...(incomingNewer ? inAc : exAc),
          schemaVersion: Math.max(Number(exAc.schemaVersion ?? 1), Number(inAc.schemaVersion ?? 1)),
          completedLessonIds: unionStr(exAc.completedLessonIds, inAc.completedLessonIds),
          passedQuizModuleIds: unionStr(exAc.passedQuizModuleIds, inAc.passedQuizModuleIds),
          unlockedBadges: unionStr(exAc.unlockedBadges, inAc.unlockedBadges),
          lastLessonEpochDay: Math.max(exDay, inDay),
          streakDays: exDay === inDay
            ? Math.max(Number(exAc.streakDays ?? 0), Number(inAc.streakDays ?? 0))
            : (inDay > exDay ? Number(inAc.streakDays ?? 0) : Number(exAc.streakDays ?? 0)),
        };
        mergedAcademyJson = JSON.stringify(mergedAc);

        // Coach monotonic merge
        const exCo = parseObj(existing.coach_json);
        const inCo = parseObj(coachJson);
        const exGames = Number(exCo.totalReviewedGames ?? 0);
        const inGames = Number(inCo.totalReviewedGames ?? 0);
        const baseCo = inGames > exGames ? inCo : (exGames > inGames ? exCo : (Number(inCo.lastReviewedAtEpochMs ?? 0) >= Number(exCo.lastReviewedAtEpochMs ?? 0) ? inCo : exCo));
        mergedCoachJson = JSON.stringify({
          ...baseCo,
          reviewedGameIds: unionStr(exCo.reviewedGameIds, inCo.reviewedGameIds).slice(-200),
        });

        // Dino records + dinosaurResults + beginnerStars + playerMistakes monotonic merge
        const exD = parseObj(existing.dino_records_json);
        const inD = parseObj(dinoRecordsJson);
        const mergeBestMap = (aRaw: unknown, bRaw: unknown): Record<string, unknown> => {
          const a = (aRaw && typeof aRaw === "object" ? aRaw : {}) as Record<string, Record<string, unknown>>;
          const b = (bRaw && typeof bRaw === "object" ? bRaw : {}) as Record<string, Record<string, unknown>>;
          const res: Record<string, unknown> = { ...a };
          for (const k of Object.keys(b)) {
            if (!res[k] || isBetterDinoRecord(b[k], res[k] as Record<string, unknown>)) res[k] = b[k];
          }
          return res;
        };
        const mergeMaxNumMap = (aRaw: unknown, bRaw: unknown): Record<string, number> => {
          const a = (aRaw && typeof aRaw === "object" ? aRaw : {}) as Record<string, unknown>;
          const b = (bRaw && typeof bRaw === "object" ? bRaw : {}) as Record<string, unknown>;
          const res: Record<string, number> = {};
          for (const k of new Set([...Object.keys(a), ...Object.keys(b)])) {
            res[k] = Math.max(Number(a[k] ?? 0) || 0, Number(b[k] ?? 0) || 0);
          }
          return res;
        };
        const mergeOutcomeMap = (aRaw: unknown, bRaw: unknown): Record<string, string> => {
          const a = (aRaw && typeof aRaw === "object" ? aRaw : {}) as Record<string, unknown>;
          const b = (bRaw && typeof bRaw === "object" ? bRaw : {}) as Record<string, unknown>;
          const res: Record<string, string> = {};
          for (const k of new Set([...Object.keys(a), ...Object.keys(b)])) {
            const best = outcomeRank(b[k]) > outcomeRank(a[k]) ? b[k] : a[k];
            if (best === "WON" || best === "DRAWN") res[k] = best;
          }
          return res;
        };
        const mergeMistakes = (aRaw: unknown, bRaw: unknown): unknown[] => {
          const arr = [...(Array.isArray(aRaw) ? aRaw : []), ...(Array.isArray(bRaw) ? bRaw : [])];
          const seen = new Set<string>();
          const out: unknown[] = [];
          for (const item of arr) {
            if (!item || typeof item !== "object") continue;
            const rec = item as Record<string, unknown>;
            const fen4 = String(rec.fen ?? "").trim().split(" ").slice(0, 4).join(" ");
            const sol = String(rec.solutionUci ?? "").trim().toLowerCase();
            if (!fen4 || sol.length < 4) continue;
            const key = `${fen4}|${sol}`;
            if (!seen.has(key)) {
              seen.add(key);
              out.push(rec);
              if (out.length >= 300) break;
            }
          }
          return out;
        };
        const exLastTs = Number(exD.lastTaskTimestampMs ?? 0);
        const inLastTs = Number(inD.lastTaskTimestampMs ?? 0);
        const exLastId = String(exD.lastTaskId ?? "");
        const inLastId = String(inD.lastTaskId ?? "");
        mergedDinoRecordsJson = JSON.stringify({
          bestByTask: mergeBestMap(exD.bestByTask, inD.bestByTask),
          lastSubmitResultByTask: {
            ...((exD.lastSubmitResultByTask && typeof exD.lastSubmitResultByTask === "object" ? exD.lastSubmitResultByTask : {}) as Record<string, unknown>),
            ...((inD.lastSubmitResultByTask && typeof inD.lastSubmitResultByTask === "object" ? inD.lastSubmitResultByTask : {}) as Record<string, unknown>),
          },
          lastTaskId: inLastTs >= exLastTs && inLastId ? inLastId : (exLastId || inLastId),
          lastTaskTimestampMs: Math.max(exLastTs, inLastTs),
          taskUsageCounts: mergeMaxNumMap(exD.taskUsageCounts, inD.taskUsageCounts),
          taskLastPlayedMs: mergeMaxNumMap(exD.taskLastPlayedMs, inD.taskLastPlayedMs),
          dinosaurResults: mergeOutcomeMap(exD.dinosaurResults, inD.dinosaurResults),
          beginnerStars: mergeMaxNumMap(exD.beginnerStars, inD.beginnerStars),
          playerMistakes: mergeMistakes(exD.playerMistakes, inD.playerMistakes),
        });

        // Profile monotonic merge (keep newer theme prefs while unioning usage maps)
        const exP = parseObj(existing.profile_json);
        const inP = parseObj(profileJson);
        mergedProfileJson = JSON.stringify({
          ...(incomingNewer ? inP : exP),
          usageCounts: mergeMaxNumMap(exP.usageCounts, inP.usageCounts),
          usageLastSeenMs: mergeMaxNumMap(exP.usageLastSeenMs, inP.usageLastSeenMs),
        });
      }

      // Conservar siempre el `player_id` original de la cuenta si ya existía en la nube
      const canonicalPlayerId = existing?.player_id || incomingPlayerId;

      await env.DB.prepare(
        `INSERT INTO user_progress (google_sub, player_id, profile_json, academy_json, coach_json, dino_records_json, updated_at)
         VALUES (?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(google_sub) DO UPDATE SET
           player_id = excluded.player_id,
           profile_json = excluded.profile_json,
           academy_json = excluded.academy_json,
           coach_json = excluded.coach_json,
           dino_records_json = excluded.dino_records_json,
           updated_at = excluded.updated_at`
      )
        .bind(user.sub, canonicalPlayerId, mergedProfileJson, mergedAcademyJson, mergedCoachJson, mergedDinoRecordsJson, mergedUpdatedAt)
        .run();

      return json({
        ok: true,
        updated: true,
        updatedAt: mergedUpdatedAt,
        playerId: canonicalPlayerId,
      });
    }

    // Consulta asistida oficial de ID FIDE vía API pública JSON de Lichess (AUT-84)
    if (request.method === "GET" && url.pathname === "/api/fide/lookup") {
      const allowedTitles = ["GM", "IM", "FM", "CM", "WGM", "WIM", "WFM", "WCM"];
      const allowedTitleSet = new Set(allowedTitles);
      const rawId = (url.searchParams.get("id") ?? "").replace(/\D+/g, "");
      if (!/^\d{5,10}$/.test(rawId)) {
        return json({ ok: false, error: "ID FIDE inválido (5 a 10 dígitos)" }, 400);
      }

      const fedToIso2: Record<string, string> = {
        PER: "PE", ESP: "ES", ARG: "AR", MEX: "MX", COL: "CO", CHI: "CL", CHL: "CL",
        ECU: "EC", BOL: "BO", VEN: "VE", URU: "UY", PAR: "PY", BRA: "BR", USA: "US",
        CUB: "CU", DOM: "DO", PAN: "PA", CRC: "CR", GUA: "GT", ESA: "SV", HON: "HN",
        NCA: "NI", PUR: "PR", CAN: "CA", NOR: "NO", SWE: "SE", DEN: "DK", FIN: "FI",
        ISL: "IS", ENG: "GB", SCO: "GB", WLS: "GB", GBR: "GB", IRL: "IE", FRA: "FR",
        GER: "DE", DEU: "DE", ITA: "IT", POR: "PT", NED: "NL", BEL: "BE", SUI: "CH",
        AUT: "AT", POL: "PL", CZE: "CZ", SVK: "SK", HUN: "HU", ROU: "RO", BUL: "BG",
        GRE: "GR", TUR: "TR", RUS: "RU", UKR: "UA", BLR: "BY", GEO: "GE", ARM: "AM",
        AZE: "AZ", KAZ: "KZ", UZB: "UZ", IND: "IN", CHN: "CN", JPN: "JP", KOR: "KR",
        PHI: "PH", VIE: "VN", INA: "ID", AUS: "AU", NZL: "NZ", EGY: "EG", MAR: "MA",
        TUN: "TN", RSA: "ZA", ISR: "IL", IRI: "IR", CRO: "HR", SRB: "RS", SLO: "SI",
        BIH: "BA", MNE: "ME", MKD: "MK", ALB: "AL", LAT: "LV", LTU: "LT", EST: "EE",
      };

      const mapFederation = (fed: unknown): string => {
        if (typeof fed !== "string") return "";
        const code = fed.trim().toUpperCase();
        if (fedToIso2[code]) return fedToIso2[code];
        return /^[A-Z]{2}$/.test(code) ? code : "";
      };

      const safeRating = (val: unknown): number => {
        const n = Number(val);
        return Number.isFinite(n) && n > 0 && n <= 3500 ? Math.floor(n) : 0;
      };

      const currentMonth = new Date().toISOString().slice(0, 7);
      const ac = new AbortController();
      const timer = setTimeout(() => ac.abort(), 4500);
      try {
        const upstream = await fetch(`https://lichess.org/api/fide/player/${rawId}`, {
          method: "GET",
          headers: {
            "User-Agent": "ReyesDelAjedrez/1.4 (com.chessvoice.app)",
            Accept: "application/json",
          },
          signal: ac.signal,
        });
        if (upstream.status === 404) {
          return json({ ok: false, fideId: rawId, allowedTitles, error: "ID FIDE no encontrado" }, 404);
        }
        if (!upstream.ok) {
          return json(
            {
              ok: false,
              fideId: rawId,
              error: `Servicio FIDE temporalmente no disponible (HTTP ${upstream.status}). Completa tus datos manualmente.`,
            },
            502
          );
        }
        const data = (await upstream.json()) as {
          id?: number | string;
          name?: string;
          federation?: string;
          year?: number;
          title?: string;
          standard?: number;
          rapid?: number;
          blitz?: number;
        };
        const fullName = typeof data.name === "string" ? data.name.trim() : "";
        if (!fullName) {
          return json({ ok: false, fideId: rawId, allowedTitles, error: "ID FIDE no encontrado" }, 404);
        }

        const rawTitle = typeof data.title === "string" ? data.title.trim().toUpperCase() : "";
        const title = allowedTitleSet.has(rawTitle) ? rawTitle : "";
        const countryCode = mapFederation(data.federation);
        const birthYear = Number.isInteger(Number(data.year)) && Number(data.year) >= 1900 && Number(data.year) <= 2030
          ? Number(data.year)
          : 0;

        return new Response(
          JSON.stringify({
            ok: true,
            fideId: String(data.id ?? rawId),
            fullName,
            countryCode,
            title,
            rating: safeRating(data.standard),
            rapidRating: safeRating(data.rapid),
            blitzRating: safeRating(data.blitz),
            birthYear,
            ratingMonth: currentMonth,
            allowedTitles,
          }),
          {
            status: 200,
            headers: {
              "Content-Type": "application/json; charset=utf-8",
              "Cache-Control": "public, max-age=86400",
              ...CORS_HEADERS,
            },
          }
        );
      } catch (err) {
        const isTimeout = err instanceof Error && err.name === "AbortError";
        return json(
          {
            ok: false,
            fideId: rawId,
            error: isTimeout
              ? "Tiempo de espera agotado al consultar FIDE. Completa tus datos manualmente."
              : "No se pudo consultar FIDE en este momento. Completa tus datos manualmente.",
          },
          isTimeout ? 504 : 502
        );
      } finally {
        clearTimeout(timer);
      }
    }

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
      const entries = (res.results ?? [])
        .map((row) => ({ row, pubName: (row.display_name || row.nickname || "").trim() }))
        .filter(({ pubName }) => isValidRankedName(pubName))
        .map(({ row, pubName }, idx) => ({
          rank: idx + 1,
          playerId: row.player_id,
          nickname: pubName,
          displayName: pubName,
          category: !row.category || row.category.toLowerCase() === "libre" ? "Open" : row.category,
          academy: row.academy || "Independiente",
          countryCode: row.country_code,
          city: row.city,
          completedCount: row.completed_count,
          totalCount: row.total_count,
          livesLeft: row.lives_left,
          elapsedMs: row.elapsed_ms,
          updatedAtEpochMs: row.updated_at,
        }));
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
      if (!isValidRankedName(displayName)) {
        return json({ error: "Nombre real requerido para entrar al ranking (sin genéricos)" }, 400);
      }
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

    // Relay idempotente AUT-25 compatible con Lichess Broadcast (cero tokens en APK ni Git).
    if (request.method === "POST" && url.pathname === "/api/broadcast/publish") {
      let body: Record<string, unknown>;
      try {
        body = (await request.json()) as Record<string, unknown>;
      } catch {
        return json({ ok: false, error: "JSON inválido" }, 400);
      }

      const senderRole = typeof body.senderRole === "string" ? body.senderRole.trim() : "";
      if (senderRole !== "ARBITER_BROADCASTER") {
        return json({ ok: false, error: "Solo ARBITER_BROADCASTER puede publicar al relay" }, 403);
      }

      const sessionId = typeof body.sessionId === "string" ? body.sessionId.trim() : "";
      const round = Number(body.round);
      const board = Number(body.board);
      const seq = Number(body.seq);
      const pgn = typeof body.pgn === "string" ? body.pgn.trim() : "";
      const discrepancyCount = Number.isInteger(Number(body.discrepancyCount)) ? Math.max(0, Number(body.discrepancyCount)) : 0;

      if (!/^[A-Za-z0-9_-]{4,80}$/.test(sessionId)) {
        return json({ ok: false, error: "sessionId inválido" }, 400);
      }
      if (!Number.isInteger(round) || round < 1 || round > 999) {
        return json({ ok: false, error: "round inválido" }, 400);
      }
      if (!Number.isInteger(board) || board < 1 || board > 999) {
        return json({ ok: false, error: "board inválido" }, 400);
      }
      if (!Number.isInteger(seq) || seq < 1) {
        return json({ ok: false, error: "seq debe ser entero positivo" }, 400);
      }
      const looksLikePgn = pgn.length > 0 && pgn.length <= 65_536 && (/\[[A-Za-z]+\s+"[^"]*"\]/.test(pgn) || /\b1\.\s*\S+/.test(pgn));
      if (!looksLikePgn) {
        return json({ ok: false, error: "PGN vacío, demasiado grande o inválido" }, 400);
      }

      try {
        const existing = await env.DB.prepare(
          `SELECT pgn FROM broadcast_events WHERE session_id = ? AND seq = ?`
        )
          .bind(sessionId, seq)
          .first<{ pgn: string }>();

        if (existing) {
          if (existing.pgn === pgn) {
            return json({ ok: true, idempotent: true, duplicate: true, sessionId, seq });
          }
          return json({ ok: false, error: "conflict", detail: "seq ya existe con PGN distinto", sessionId, seq }, 409);
        }

        await env.DB.prepare(
          `INSERT INTO broadcast_events (session_id, seq, round, board, pgn, sender_role, discrepancy_count, created_at)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?)`
        )
          .bind(sessionId, seq, round, board, pgn, senderRole, discrepancyCount, Date.now())
          .run();

        return json({ ok: true, idempotent: false, duplicate: false, sessionId, seq, round, board });
      } catch (err) {
        const msg = err instanceof Error ? err.message : "db_error";
        if (msg.toLowerCase().includes("rate") || msg.toLowerCase().includes("too many")) {
          return new Response(JSON.stringify({ ok: false, error: "rate_limited", retryable: true }), {
            status: 429,
            headers: { "Content-Type": "application/json; charset=utf-8", "Retry-After": "4" },
          });
        }
        return json({ ok: false, error: "relay_unavailable", retryable: true }, 503);
      }
    }

    // === AUT-53 / AUT-54: Sala espejo en vivo sin token (casual TTL 1 h, eval bar, fair play) ===
    if (request.method === "POST" && url.pathname === "/api/live/push") {
      let body: Record<string, unknown>;
      try {
        body = (await request.json()) as Record<string, unknown>;
      } catch {
        return json({ ok: false, error: "JSON inválido" }, 400);
      }
      const roomId = typeof body.roomId === "string" ? body.roomId.trim() : "";
      if (!/^[A-Za-z0-9_-]{4,48}$/.test(roomId)) {
        return json({ ok: false, error: "roomId inválido" }, 400);
      }
      const rawMode = typeof body.mode === "string" ? body.mode.trim().toLowerCase() : "casual";
      const mode = rawMode === "tournament" || rawMode === "simul" ? rawMode : "casual";
      const stripPii = (s: string) =>
        s.replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "").replace(/[\r\n"[\]]+/g, " ").replace(/\s+/g, " ").trim();
      const whiteName = stripPii(typeof body.whiteName === "string" ? body.whiteName : "").slice(0, 60);
      const blackName = stripPii(typeof body.blackName === "string" ? body.blackName : "").slice(0, 60);
      if (!isValidRankedName(whiteName) || !isValidRankedName(blackName)) {
        return json({ ok: false, error: "Identidad válida requerida (sin invitados ni genéricos)" }, 400);
      }
      const eventName = stripPii(typeof body.eventName === "string" ? body.eventName : "Partida Reyes del Ajedrez").slice(0, 80) || "Partida Reyes del Ajedrez";
      const roundNum = Number.isInteger(Number(body.round)) ? Math.max(1, Number(body.round)) : 1;
      const boardNum = Number.isInteger(Number(body.board)) ? Math.max(1, Number(body.board)) : 1;
      const fen = typeof body.fen === "string" ? body.fen.trim().slice(0, 120) : "";
      const rawPgn = typeof body.pgn === "string" ? body.pgn : "";
      const pgn = rawPgn
        .split(/\r?\n/)
        .filter((l) => !/^\s*\[(email|whiteemail|blackemail)\s/i.test(l))
        .join("\n")
        .replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "")
        .trim();
      const rawResult = typeof body.result === "string" ? body.result.trim() : "*";
      const result = rawResult === "1-0" || rawResult === "0-1" || rawResult === "1/2-1/2" ? rawResult : "*";
      const evalCp = Number.isFinite(Number(body.evalCp)) && body.evalCp !== null && body.evalCp !== undefined
        ? Math.max(-10000, Math.min(10000, Math.round(Number(body.evalCp))))
        : null;
      const mateIn = Number.isInteger(Number(body.mateIn)) && body.mateIn !== null && body.mateIn !== undefined
        ? Math.max(-99, Math.min(99, Number(body.mateIn)))
        : null;
      const canPublishBest = mode !== "tournament" || result !== "*";
      const rawLines = Array.isArray(body.bestLines) ? body.bestLines : [];
      const bestLines = canPublishBest
        ? rawLines
            .filter((x): x is string => typeof x === "string")
            .map((x) => stripPii(x).slice(0, 60))
            .filter(Boolean)
            .slice(0, 3)
        : [];
      const tournamentRef = stripPii(typeof body.tournamentRef === "string" ? body.tournamentRef : "").slice(0, 60);
      const boardUid = stripPii(typeof body.boardUid === "string" ? body.boardUid : "").slice(0, 40);
      const seq = Number(body.seq);
      if (!fen) return json({ ok: false, error: "FEN requerido" }, 400);
      if (pgn.length > 65_536) return json({ ok: false, error: "PGN demasiado grande" }, 400);
      if (!Number.isInteger(seq) || seq < 1) return json({ ok: false, error: "seq inválido" }, 400);

      const now = Date.now();
      // AUT-54: TTL de 1 hora en amistosas (`casual`); 24 h en torneo y 12 h en simultánea
      const ttlHours = mode === "tournament" ? 24 : mode === "simul" ? 12 : 1;
      const expiresAt = now + ttlHours * 3_600_000;
      await env.DB.prepare(`DELETE FROM live_mirror_rooms WHERE expires_at < ?`).bind(now).run();
      const existing = await env.DB.prepare(
        `SELECT seq FROM live_mirror_rooms WHERE room_id = ?`
      ).bind(roomId).first<{ seq: number }>();

      if (!existing || seq >= existing.seq) {
        await env.DB.prepare(
          `INSERT INTO live_mirror_rooms (room_id, mode, white_name, black_name, event_name, round_num, board_num, fen, pgn, result, eval_cp, mate_in, best_lines_json, tournament_ref, board_uid, seq, created_at, updated_at, expires_at)
           VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
           ON CONFLICT(room_id) DO UPDATE SET
             mode = excluded.mode,
             white_name = excluded.white_name,
             black_name = excluded.black_name,
             event_name = excluded.event_name,
             round_num = excluded.round_num,
             board_num = excluded.board_num,
             fen = excluded.fen,
             pgn = excluded.pgn,
             result = excluded.result,
             eval_cp = excluded.eval_cp,
             mate_in = excluded.mate_in,
             best_lines_json = excluded.best_lines_json,
             tournament_ref = excluded.tournament_ref,
             board_uid = excluded.board_uid,
             seq = excluded.seq,
             updated_at = excluded.updated_at,
             expires_at = excluded.expires_at`
        )
          .bind(
            roomId, mode, whiteName, blackName, eventName, roundNum, boardNum,
            fen, pgn, result, evalCp, mateIn, JSON.stringify(bestLines),
            tournamentRef, boardUid, seq, now, now, expiresAt
          )
          .run();
      }
      // AUT-57: Evaluación y relé no bloqueante hacia Lichess Broadcast (solo torneo mapeado)
      let relayStatus: LichessRelayStatus = "not_applicable";
      if (mode === "tournament" && tournamentRef && boardUid) {
        const mapping = await env.DB.prepare(
          `SELECT tournament_ref, board_uid, lichess_round_id, board_number, enabled,
                  lichess_relay_status, lichess_relay_error, lichess_relay_retry_after_ms,
                  lichess_relay_updated_at, updated_at
           FROM lichess_broadcast_mappings
           WHERE tournament_ref = ? AND board_uid = ?`
        )
          .bind(tournamentRef, boardUid)
          .first<LichessBroadcastMappingRow>();
        relayStatus = evaluateRelayEligibility({
          mode,
          tournamentRef,
          boardUid,
          isFinalResult: result !== "*",
          mapping,
          token: env.LICHESS_BROADCAST_TOKEN,
          nowMs: now,
        });
        if (relayStatus === "queued" && mapping && env.LICHESS_BROADCAST_TOKEN) {
          const pushPromise = executeLichessRoundPush({
            db: env.DB,
            mapping,
            token: env.LICHESS_BROADCAST_TOKEN,
            rawPgn: pgn,
            nowMs: now,
          });
          if (ctx) {
            ctx.waitUntil(pushPromise);
          } else {
            await pushPromise;
          }
        }
      }

      const viewerUrl = `${url.origin}/api/live/${roomId}`;
      const pgnUrl = `${url.origin}/api/live/${roomId}.pgn`;
      return json({
        ok: true,
        roomId,
        mode,
        seq,
        result,
        ttlHours,
        evalCp,
        mateIn,
        expiresAt,
        viewerUrl,
        pgnUrl,
        relayStatus,
      });
    }

    if (request.method === "GET" && url.pathname.startsWith("/api/live/") && url.pathname !== "/api/live/state") {
      const tail = url.pathname.slice("/api/live/".length);
      const isBestMoves = tail.endsWith("/best-moves");
      const cleanTail = isBestMoves ? tail.slice(0, -"/best-moves".length) : tail;
      const isPgn = !isBestMoves && cleanTail.endsWith(".pgn");
      const roomId = (isPgn ? cleanTail.slice(0, -4) : cleanTail).trim();
      if (!/^[A-Za-z0-9_-]{4,48}$/.test(roomId)) {
        return json({ ok: false, error: "roomId inválido" }, 400);
      }
      const row = await env.DB.prepare(
        `SELECT room_id, mode, white_name, black_name, event_name, round_num, board_num, fen, pgn, result, eval_cp, mate_in, best_lines_json, tournament_ref, board_uid, seq, updated_at, expires_at
         FROM live_mirror_rooms WHERE room_id = ?`
      ).bind(roomId).first<{
        room_id: string; mode: string; white_name: string; black_name: string;
        event_name: string; round_num: number; board_num: number; fen: string;
        pgn: string; result: string; eval_cp: number | null; mate_in: number | null;
        best_lines_json: string; tournament_ref: string; board_uid: string;
        seq: number; updated_at: number; expires_at: number;
      }>();
      if (!row || row.expires_at < Date.now()) {
        return json({ ok: false, error: "Sala no encontrada o expirada" }, 404);
      }
      if (isBestMoves) {
        if (row.mode === "tournament" && row.result === "*") {
          return json({
            ok: false,
            error: "Fair play: mejores jugadas ocultas en torneo hasta que termine la partida.",
            locked: true,
          }, 403);
        }
        let lines: string[] = [];
        try { lines = JSON.parse(row.best_lines_json || "[]"); } catch { lines = []; }
        return json({
          ok: true,
          roomId: row.room_id,
          evalCp: row.eval_cp ?? null,
          mateIn: row.mate_in ?? null,
          bestLines: Array.isArray(lines) ? lines.slice(0, 3) : [],
          note: "Consulta bajo demanda exclusiva para la mesa seleccionada.",
        });
      }
      if (isPgn) {
        return new Response(row.pgn, {
          status: 200,
          headers: {
            "Content-Type": "application/x-chess-pgn; charset=utf-8",
            "Content-Disposition": `inline; filename="${row.room_id}.pgn"`,
            ...CORS_HEADERS,
          },
        });
      }
      const whitePct = row.mate_in !== null && row.mate_in !== undefined
        ? (row.mate_in > 0 ? 100 : 0)
        : row.eval_cp !== null && row.eval_cp !== undefined
        ? Math.max(2, Math.min(98, Math.round(50 + Math.max(-1000, Math.min(1000, row.eval_cp)) / 20)))
        : 50;
      const evalLabel = row.mate_in !== null && row.mate_in !== undefined
        ? `M${row.mate_in}`
        : row.eval_cp !== null && row.eval_cp !== undefined
        ? `${row.eval_cp >= 0 ? "+" : ""}${(row.eval_cp / 100).toFixed(2)}`
        : "0.00";
      const wantsJson = url.searchParams.get("format") === "json" ||
        (request.headers.get("Accept") ?? "").includes("application/json");
      if (wantsJson) {
        let lichessRelayStatus: string | null = null;
        let lichessRelayUpdatedAt: number | null = null;
        if (row.mode === "tournament" && row.tournament_ref && row.board_uid) {
          const m = await env.DB.prepare(
            `SELECT lichess_relay_status, lichess_relay_updated_at
             FROM lichess_broadcast_mappings
             WHERE tournament_ref = ? AND board_uid = ?`
          )
            .bind(row.tournament_ref, row.board_uid)
            .first<{ lichess_relay_status: string; lichess_relay_updated_at: number | null }>();
          if (m) {
            lichessRelayStatus = m.lichess_relay_status;
            lichessRelayUpdatedAt = m.lichess_relay_updated_at;
          }
        }
        return json({
          ok: true,
          roomId: row.room_id,
          mode: row.mode,
          whiteName: row.white_name,
          blackName: row.black_name,
          eventName: row.event_name,
          round: row.round_num,
          board: row.board_num,
          fen: row.fen,
          pgn: row.pgn,
          result: row.result,
          evalCp: row.eval_cp ?? null,
          mateIn: row.mate_in ?? null,
          whiteAdvantagePct: whitePct,
          bestMovesUrl: `/api/live/${row.room_id}/best-moves`,
          tournamentRef: row.tournament_ref ?? "",
          boardUid: row.board_uid ?? "",
          lichessRelayStatus,
          lichessRelayUpdatedAt,
          seq: row.seq,
          updatedAt: row.updated_at,
          expiresAt: row.expires_at,
        });
      }
      const esc = (s: string) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;");
      const fairPlayLocked = row.mode === "tournament" && row.result === "*";
      const viewerHtml = `<!doctype html><html lang="es"><head><meta charset="utf-8"/><meta name="viewport" content="width=device-width,initial-scale=1"/>
<meta http-equiv="refresh" content="6"/>
<title>${esc(row.white_name)} vs ${esc(row.black_name)} — En vivo</title>
<style>body{font-family:system-ui,sans-serif;background:#0f172a;color:#e2e8f0;margin:0;padding:20px}main{max-width:720px;margin:auto;background:#1e293b;border:1px solid #334155;border-radius:14px;padding:20px}pre{background:#0f172a;padding:12px;border-radius:10px;overflow:auto;white-space:pre-wrap}.badge{display:inline-block;padding:3px 9px;border-radius:999px;background:#0284c7;color:#fff;font-size:12px;font-weight:700}.evalbar{height:12px;background:#0f172a;border-radius:999px;overflow:hidden;border:1px solid #334155;margin:10px 0}.evalfill{height:100%;background:#f8fafc;width:${whitePct}%}.btns{display:flex;gap:8px;flex-wrap:wrap;margin-top:12px}a,button{background:#38bdf8;color:#042036;border:0;border-radius:8px;padding:8px 12px;font-weight:700;text-decoration:none;cursor:pointer}</style></head>
<body><main><span class="badge">${esc(row.mode.toUpperCase())} · ${esc(row.result)} · ${esc(evalLabel)}</span>
<h1>${esc(row.white_name)} vs ${esc(row.black_name)}</h1>
<p>${esc(row.event_name)} · R${row.round_num} · M${row.board_num}</p>
<div class="evalbar" title="Evaluación: ${esc(evalLabel)}"><div class="evalfill"></div></div>
<p><strong>FEN:</strong></p><pre id="fen">${esc(row.fen)}</pre>
<p><strong>PGN:</strong></p><pre id="pgn">${esc(row.pgn)}</pre>
${fairPlayLocked ? `<p>🔒 Fair play: mejores jugadas disponibles al finalizar la partida.</p>` : `<p><button onclick="fetch('/api/live/${esc(row.room_id)}/best-moves').then(r=>r.json()).then(d=>document.getElementById('bm').textContent=(d.bestLines||[]).join(' · ')||'Sin líneas cargadas')">Ver mejores jugadas (esta mesa)</button> <span id="bm"></span></p>`}
<div class="btns"><button onclick="navigator.clipboard.writeText(document.getElementById('pgn').textContent)">Copiar PGN</button>
<a href="/api/live/${esc(row.room_id)}.pgn" download="${esc(row.room_id)}.pgn">Descargar PGN</a>
<a href="https://lichess.org/paste" target="_blank" rel="noopener">Abrir en Lichess Análisis</a></div></main></body></html>`;
      return new Response(viewerHtml, {
        status: 200,
        headers: { "Content-Type": "text/html; charset=utf-8", ...CORS_HEADERS },
      });
    }

    // === AUT-54: Cola de propuestas de resultado de torneo (nunca auto-confirmadas, sin `sid`) ===
    if (request.method === "POST" && url.pathname === "/api/tournament/result-proposals") {
      let body: Record<string, unknown>;
      try { body = (await request.json()) as Record<string, unknown>; } catch { return json({ ok: false, error: "JSON inválido" }, 400); }
      const stripPii = (s: string) =>
        s.replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "").replace(/[\r\n"[\]<>]+/g, " ").replace(/\s+/g, " ").trim();
      const tournamentRef = stripPii(typeof body.tournamentRef === "string" ? body.tournamentRef : "").slice(0, 60);
      const boardUid = stripPii(typeof body.boardUid === "string" ? body.boardUid : "").slice(0, 40);
      const roundNum = Number(body.round);
      const whiteName = stripPii(typeof body.whiteName === "string" ? body.whiteName : "").slice(0, 60);
      const blackName = stripPii(typeof body.blackName === "string" ? body.blackName : "").slice(0, 60);
      const proposedResult = typeof body.proposedResult === "string" ? body.proposedResult.trim() : "";
      const pgn = typeof body.pgn === "string" ? body.pgn.replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "").trim().slice(0, 65_536) : "";
      if (!tournamentRef || !boardUid) return json({ ok: false, error: "tournamentRef y boardUid requeridos" }, 400);
      if (!Number.isInteger(roundNum) || roundNum < 1 || roundNum > 999) return json({ ok: false, error: "round inválido" }, 400);
      if (!isValidRankedName(whiteName) || !isValidRankedName(blackName)) {
        return json({ ok: false, error: "Identidad válida requerida (sin invitados ni genéricos)" }, 400);
      }
      if (proposedResult !== "1-0" && proposedResult !== "0-1" && proposedResult !== "1/2-1/2") {
        return json({ ok: false, error: "proposedResult inválido" }, 400);
      }
      const id = `${tournamentRef.replace(/[^A-Za-z0-9_-]/g, "_")}_R${roundNum}_${boardUid.replace(/[^A-Za-z0-9_-]/g, "_")}`;
      const now = Date.now();
      // SIEMPRE se guarda como `pending_arbiter` (nunca auto-confirmada)
      await env.DB.prepare(
        `INSERT INTO tournament_result_proposals (id, tournament_ref, board_uid, round_num, white_name, black_name, proposed_result, pgn, status, created_at, decided_at)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'pending_arbiter', ?, NULL)
         ON CONFLICT(id) DO UPDATE SET
           white_name = excluded.white_name,
           black_name = excluded.black_name,
           proposed_result = excluded.proposed_result,
           pgn = excluded.pgn,
           status = 'pending_arbiter',
           decided_at = NULL`
      ).bind(id, tournamentRef, boardUid, roundNum, whiteName, blackName, proposedResult, pgn, now).run();
      return json({ ok: true, id, tournamentRef, boardUid, round: roundNum, proposedResult, status: "pending_arbiter" });
    }

    if (request.method === "GET" && url.pathname === "/api/tournament/result-proposals") {
      const tournamentRef = (url.searchParams.get("tournamentRef") ?? "").trim();
      if (!tournamentRef) return json({ ok: false, error: "tournamentRef requerido" }, 400);
      const res = await env.DB.prepare(
        `SELECT id, tournament_ref, board_uid, round_num, white_name, black_name, proposed_result, status, created_at, decided_at
         FROM tournament_result_proposals WHERE tournament_ref = ? ORDER BY round_num ASC, board_uid ASC`
      ).bind(tournamentRef).all<{
        id: string; tournament_ref: string; board_uid: string; round_num: number;
        white_name: string; black_name: string; proposed_result: string;
        status: string; created_at: number; decided_at: number | null;
      }>();
      const proposals = (res.results ?? []).map((r) => ({
        id: r.id,
        tournamentRef: r.tournament_ref,
        boardUid: r.board_uid,
        round: r.round_num,
        whiteName: r.white_name,
        blackName: r.black_name,
        proposedResult: r.proposed_result,
        status: r.status,
        createdAt: r.created_at,
        decidedAt: r.decided_at,
      }));
      return json({ ok: true, tournamentRef, proposals });
    }

    if (request.method === "POST" && url.pathname.startsWith("/api/tournament/result-proposals/") && url.pathname.endsWith("/approve")) {
      let body: Record<string, unknown>;
      try { body = (await request.json()) as Record<string, unknown>; } catch { return json({ ok: false, error: "JSON inválido" }, 400); }
      if (body.senderRole !== "ARBITER_BROADCASTER") {
        return json({ ok: false, error: "Solo ARBITER_BROADCASTER puede aprobar resultados" }, 403);
      }
      const id = decodeURIComponent(url.pathname.slice("/api/tournament/result-proposals/".length, -"/approve".length)).trim();
      const nextStatus = body.action === "reject" ? "rejected" : "approved";
      await env.DB.prepare(
        `UPDATE tournament_result_proposals SET status = ?, decided_at = ? WHERE id = ?`
      ).bind(nextStatus, Date.now(), id).run();
      return json({ ok: true, id, status: nextStatus });
    }

    if (request.method === "GET" && url.pathname === "/api/tournament/updresult.xml") {
      const tournamentRef = (url.searchParams.get("tournamentRef") ?? "").trim();
      const roundNum = Number(url.searchParams.get("round") ?? "1");
      if (!tournamentRef) return json({ ok: false, error: "tournamentRef requerido" }, 400);
      const escXml = (s: string) => s.replace(/&/g, "&amp;").replace(/</g, "&lt;").replace(/>/g, "&gt;").replace(/"/g, "&quot;").replace(/'/g, "&apos;");
      const res = await env.DB.prepare(
        `SELECT board_uid, white_name, black_name, proposed_result
         FROM tournament_result_proposals
         WHERE tournament_ref = ? AND round_num = ? AND status = 'approved'
         ORDER BY board_uid ASC`
      ).bind(tournamentRef, Math.max(1, Number.isInteger(roundNum) ? roundNum : 1)).all<{
        board_uid: string; white_name: string; black_name: string; proposed_result: string;
      }>();
      const lines = [
        `<?xml version="1.0" encoding="UTF-8"?>`,
        `<UpdResult tournamentRef="${escXml(tournamentRef)}" round="${Math.max(1, Number.isInteger(roundNum) ? roundNum : 1)}">`,
        ...(res.results ?? []).map(
          (r) => `  <Game boardUid="${escXml(r.board_uid)}" white="${escXml(r.white_name)}" black="${escXml(r.black_name)}" result="${escXml(r.proposed_result)}" />`
        ),
        `</UpdResult>`,
      ];
      return new Response(lines.join("\n"), {
        status: 200,
        headers: { "Content-Type": "application/xml; charset=utf-8", ...CORS_HEADERS },
      });
    }

    // === AUT-57: Administración/diagnóstico protegido de mapeos Lichess Broadcast ===
    if (url.pathname === "/api/lichess/mappings" && (request.method === "POST" || request.method === "GET")) {
      const adminSecret = (env.BROADCAST_ADMIN_SECRET ?? "").trim();
      if (!adminSecret) {
        return json({ ok: false, error: "BROADCAST_ADMIN_SECRET no configurado" }, 503);
      }
      const auth = request.headers.get("Authorization") ?? "";
      const provided = auth.startsWith("Bearer ") ? auth.slice(7).trim() : "";
      if (!provided || !timingSafeEqualStrings(provided, adminSecret)) {
        return json({ ok: false, error: "No autorizado" }, 403);
      }

      if (request.method === "POST") {
        let body: Record<string, unknown>;
        try { body = (await request.json()) as Record<string, unknown>; } catch { return json({ ok: false, error: "JSON inválido" }, 400); }
        const stripPii = (s: string) =>
          s.replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "").replace(/[\r\n"[\]<>]+/g, " ").replace(/\s+/g, " ").trim();
        const tournamentRef = stripPii(typeof body.tournamentRef === "string" ? body.tournamentRef : "").slice(0, 60);
        const boardUid = stripPii(typeof body.boardUid === "string" ? body.boardUid : "").slice(0, 40);
        const lichessRoundId = typeof body.lichessRoundId === "string" ? body.lichessRoundId.trim() : "";
        const boardNumber = Number(body.boardNumber ?? 1);
        const enabled = body.enabled === false || body.enabled === 0 ? 0 : 1;

        if (!tournamentRef || !boardUid) {
          return json({ ok: false, error: "tournamentRef y boardUid requeridos" }, 400);
        }
        if (!isValidLichessRoundId(lichessRoundId)) {
          return json({ ok: false, error: "lichessRoundId inválido" }, 400);
        }
        if (!Number.isInteger(boardNumber) || boardNumber < 1 || boardNumber > 999) {
          return json({ ok: false, error: "boardNumber inválido (1..999)" }, 400);
        }
        const now = Date.now();
        await env.DB.prepare(
          `INSERT INTO lichess_broadcast_mappings (tournament_ref, board_uid, lichess_round_id, board_number, enabled, lichess_relay_status, lichess_relay_error, lichess_relay_retry_after_ms, lichess_relay_updated_at, updated_at)
           VALUES (?, ?, ?, ?, ?, 'idle', '', 0, NULL, ?)
           ON CONFLICT(tournament_ref, board_uid) DO UPDATE SET
             lichess_round_id = excluded.lichess_round_id,
             board_number = excluded.board_number,
             enabled = excluded.enabled,
             updated_at = excluded.updated_at`
        )
          .bind(tournamentRef, boardUid, lichessRoundId, boardNumber, enabled, now)
          .run();
        return json({
          ok: true,
          tournamentRef,
          boardUid,
          lichessRoundId,
          boardNumber,
          enabled: enabled === 1,
          tokenConfigured: Boolean((env.LICHESS_BROADCAST_TOKEN ?? "").trim()),
        });
      }

      const tournamentRef = (url.searchParams.get("tournamentRef") ?? "").trim();
      if (!tournamentRef) return json({ ok: false, error: "tournamentRef requerido" }, 400);
      const res = await env.DB.prepare(
        `SELECT tournament_ref, board_uid, lichess_round_id, board_number, enabled,
                lichess_relay_status, lichess_relay_error, lichess_relay_retry_after_ms,
                lichess_relay_updated_at, updated_at
         FROM lichess_broadcast_mappings
         WHERE tournament_ref = ?
         ORDER BY board_number ASC, board_uid ASC`
      )
        .bind(tournamentRef)
        .all<LichessBroadcastMappingRow>();
      return json({
        ok: true,
        tournamentRef,
        tokenConfigured: Boolean((env.LICHESS_BROADCAST_TOKEN ?? "").trim()),
        mappings: (res.results ?? []).map((r) => ({
          tournamentRef: r.tournament_ref,
          boardUid: r.board_uid,
          lichessRoundId: r.lichess_round_id,
          boardNumber: r.board_number,
          enabled: r.enabled === 1,
          lichessRelayStatus: r.lichess_relay_status,
          lichessRelayError: r.lichess_relay_error,
          lichessRelayUpdatedAt: r.lichess_relay_updated_at,
          updatedAt: r.updated_at,
        })),
      });
    }

    // === AUT-70: Presencia en vivo (ONLINE <= 60 s / OFFLINE, sin PII ni invitados) ===
    const PRESENCE_ONLINE_WINDOW_MS = 90_000;
    const PRESENCE_CLOCK_JITTER_MS = 5_000;
    const PRESENCE_LIST_LIMIT = 50;

    if (request.method === "POST" && url.pathname === "/api/presence/ping") {
      let body: Record<string, unknown>;
      try {
        body = (await request.json()) as Record<string, unknown>;
      } catch {
        return json({ ok: false, error: "JSON inválido" }, 400);
      }
      const playerId = cleanPlayerId(body.playerId);
      if (!playerId) {
        return json({ ok: false, error: "playerId inválido" }, 400);
      }
      const rawName = typeof body.displayName === "string" ? body.displayName : "";
      const displayName = rawName
        .replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "")
        .replace(/[\r\n"[\]<>]+/g, " ")
        .replace(/\s+/g, " ")
        .trim()
        .slice(0, 40);
      if (!isValidRankedName(displayName)) {
        return json({ ok: false, error: "Identidad válida requerida (sin invitados ni genéricos)" }, 400);
      }
      const countryCode = cleanCountryCode(body.countryCode) ?? "";
      const ALLOWED_ACTIVITIES = new Set([
        "IDLE",
        "PLAYING_BLINDFOLD",
        "PLAYING_2P",
        "PLAYING_BOT",
        "DINO_TACTICS",
        "ACADEMY",
      ]);
      const rawActivityType = typeof body.activityType === "string" ? body.activityType.trim().toUpperCase() : "IDLE";
      const activityType = ALLOWED_ACTIVITIES.has(rawActivityType) ? rawActivityType : "IDLE";
      const rawActivityLabel = typeof body.activityLabel === "string" ? body.activityLabel : "";
      const activityLabel = rawActivityLabel
        .replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "")
        .replace(/[\r\n"[\]<>]+/g, " ")
        .replace(/\s+/g, " ")
        .trim()
        .slice(0, 48);
      const rawMatchId = typeof body.activeMatchId === "string" ? body.activeMatchId.trim() : "";
      const activeMatchId = /^[A-Za-z0-9_-]{4,64}$/.test(rawMatchId) ? rawMatchId : null;
      const now = Date.now();
      await env.DB.prepare(
        `INSERT INTO user_presence (player_id, display_name, country_code, last_seen_ms, activity_type, activity_label, active_match_id)
         VALUES (?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(player_id) DO UPDATE SET
           display_name = excluded.display_name,
           country_code = excluded.country_code,
           last_seen_ms = excluded.last_seen_ms,
           activity_type = excluded.activity_type,
           activity_label = excluded.activity_label,
           active_match_id = excluded.active_match_id`
      )
        .bind(playerId, displayName, countryCode, now, activityType, activityLabel, activeMatchId)
        .run();
      return json(
        {
          ok: true,
          status: "ONLINE",
          lastSeenMs: now,
          activityType,
          activityLabel,
          activeMatchId,
        },
        200,
        { "Cache-Control": "no-store" }
      );
    }

    if (request.method === "GET" && url.pathname === "/api/presence/list") {
      const excludeId = (url.searchParams.get("excludePlayerId") ?? "").trim();
      const now = Date.now();
      const res = await env.DB.prepare(
        `SELECT player_id, display_name, country_code, last_seen_ms, activity_type, activity_label, active_match_id
         FROM user_presence
         ORDER BY last_seen_ms DESC
         LIMIT 100`
      ).all<{
        player_id: string;
        display_name: string;
        country_code: string;
        last_seen_ms: number;
        activity_type?: string;
        activity_label?: string;
        active_match_id?: string | null;
      }>();

      const sanitized = (res.results ?? [])
        .map((r) => {
          const cleanName = (r.display_name ?? "")
            .replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "")
            .replace(/[\r\n"[\]<>]+/g, " ")
            .replace(/\s+/g, " ")
            .trim()
            .slice(0, 40);
          const cleanLabel = (r.activity_label ?? "")
            .replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "")
            .replace(/[\r\n"[\]<>]+/g, " ")
            .replace(/\s+/g, " ")
            .trim()
            .slice(0, 48);
          const rawMid = (r.active_match_id ?? "").trim();
          const safeMid = /^[A-Za-z0-9_-]{4,64}$/.test(rawMid) ? rawMid : null;
          return {
            playerId: r.player_id,
            displayName: cleanName,
            countryCode: cleanCountryCode(r.country_code) ?? "",
            lastSeenMs: Number(r.last_seen_ms ?? 0),
            activityType: (r.activity_type ?? "IDLE").trim().toUpperCase() || "IDLE",
            activityLabel: cleanLabel,
            activeMatchId: safeMid,
          };
        })
        .filter((u) => {
          if (!u.playerId || u.playerId === excludeId) return false;
          if (!isValidRankedName(u.displayName)) return false;
          return true;
        })
        .map((u) => ({
          ...u,
          status: (now - u.lastSeenMs) >= -PRESENCE_CLOCK_JITTER_MS && (now - u.lastSeenMs) <= PRESENCE_ONLINE_WINDOW_MS
            ? "ONLINE"
            : "OFFLINE",
        }));

      sanitized.sort((a, b) => {
        if (a.status !== b.status) return a.status === "ONLINE" ? -1 : 1;
        if (a.status === "ONLINE") {
          return normalizeText(a.displayName).localeCompare(normalizeText(b.displayName));
        }
        return b.lastSeenMs - a.lastSeenMs;
      });

      return json(
        {
          ok: true,
          nowMs: now,
          onlineWindowMs: PRESENCE_ONLINE_WINDOW_MS,
          users: sanitized.slice(0, PRESENCE_LIST_LIMIT),
        },
        200,
        { "Cache-Control": "no-store" }
      );
    }

    // === AUT-77: Transmisión ligera (Ver en vivo) y desafíos entre alumnos ===
    const cleanSafeText = (v: unknown, maxLen: number): string =>
      (typeof v === "string" ? v : "")
        .replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "")
        .replace(/[\r\n"[\]<>]+/g, " ")
        .replace(/\s+/g, " ")
        .trim()
        .slice(0, maxLen);

    if (request.method === "POST" && url.pathname === "/api/live/update") {
      let body: Record<string, unknown>;
      try {
        body = (await request.json()) as Record<string, unknown>;
      } catch {
        return json({ ok: false, error: "JSON inválido" }, 400);
      }
      const matchId = typeof body.matchId === "string" ? body.matchId.trim() : "";
      if (!/^[A-Za-z0-9_-]{4,64}$/.test(matchId)) {
        return json({ ok: false, error: "matchId inválido" }, 400);
      }
      const whiteName = cleanSafeText(body.whiteName, 40) || "Blancas";
      const blackName = cleanSafeText(body.blackName, 40) || "Negras";
      const mode = cleanSafeText(body.mode, 24).toUpperCase() || "STANDARD";
      const fen = cleanSafeText(body.fen, 120);
      if (!fen) {
        return json({ ok: false, error: "FEN requerido" }, 400);
      }
      const rawLast = typeof body.lastMoveUci === "string" ? body.lastMoveUci.trim().toLowerCase() : "";
      const lastMoveUci = /^[a-h][1-8][a-h][1-8][qrbn]?$/.test(rawLast) ? rawLast : "";
      const status = body.status === "finished" ? "finished" : "active";
      const now = Date.now();
      const clampMs = (v: unknown, fallback: number, maxMs = 3_600_000): number => {
        const n = typeof v === "number" && Number.isFinite(v) ? Math.round(v) : NaN;
        return Number.isFinite(n) ? Math.min(maxMs, Math.max(0, n)) : fallback;
      };
      const existing = await env.DB.prepare(
        `SELECT fen, last_move_uci, status, turn_started_at_ms, white_remaining_ms, black_remaining_ms, increment_ms
         FROM live_matches WHERE match_id = ?`
      )
        .bind(matchId)
        .first<{
          fen: string;
          last_move_uci: string;
          status: string;
          turn_started_at_ms: number;
          white_remaining_ms: number;
          black_remaining_ms: number;
          increment_ms: number;
        }>();

      const sideToMove = fen.split(" ")[1] === "b" ? "b" : "w";
      const reqInc = typeof body.incrementMs === "number" && Number.isFinite(body.incrementMs)
        ? Math.min(60_000, Math.max(0, Math.round(body.incrementMs)))
        : null;
      const nextIncrementMs = reqInc ?? Number(existing?.increment_ms ?? 0);

      let nextWhiteRemainingMs = clampMs(body.whiteRemainingMs, Number(existing?.white_remaining_ms ?? 300_000));
      let nextBlackRemainingMs = clampMs(body.blackRemainingMs, Number(existing?.black_remaining_ms ?? 300_000));
      let nextTurnStartedAtMs = 0;

      if (!existing) {
        nextTurnStartedAtMs = status === "finished" || !lastMoveUci ? 0 : now;
      } else {
        const prevFen = existing.fen ?? "";
        const prevLast = (existing.last_move_uci ?? "").trim().toLowerCase();
        const prevTurnStart = Number(existing.turn_started_at_ms ?? 0);
        const prevWhite = Number(existing.white_remaining_ms ?? 300_000);
        const prevBlack = Number(existing.black_remaining_ms ?? 300_000);
        const isNewMove = lastMoveUci.length > 0 && lastMoveUci !== prevLast && fen !== prevFen;

        if (isNewMove) {
          // Very first move of the match: respect base clock provided by client if clock wasn't running yet.
          let wRem = prevTurnStart <= 0 && !prevLast ? clampMs(body.whiteRemainingMs, prevWhite) : prevWhite;
          let bRem = prevTurnStart <= 0 && !prevLast ? clampMs(body.blackRemainingMs, prevBlack) : prevBlack;
          const elapsed = prevTurnStart > 0 ? Math.max(0, now - prevTurnStart) : 0;
          const moverSide = sideToMove === "b" ? "w" : "b";
          if (moverSide === "w") {
            wRem = Math.max(0, wRem - elapsed) + nextIncrementMs;
          } else {
            bRem = Math.max(0, bRem - elapsed) + nextIncrementMs;
          }
          nextWhiteRemainingMs = wRem;
          nextBlackRemainingMs = bRem;
          nextTurnStartedAtMs = status === "finished" ? 0 : now;
        } else if (!prevLast && prevTurnStart <= 0 && !lastMoveUci) {
          // Pre-game setup push: allow setting initial clocks safely before move 1.
          nextWhiteRemainingMs = clampMs(body.whiteRemainingMs, prevWhite);
          nextBlackRemainingMs = clampMs(body.blackRemainingMs, prevBlack);
          nextTurnStartedAtMs = 0;
        } else {
          // Draw offer, resign, illegal-loss or idempotent duplicate push: keep authoritative clocks.
          nextWhiteRemainingMs = prevWhite;
          nextBlackRemainingMs = prevBlack;
          nextTurnStartedAtMs = status === "finished" ? 0 : prevTurnStart;
        }
      }

      await env.DB.prepare(
        `INSERT INTO live_matches (
           match_id, white_name, black_name, mode, fen, last_move_uci, status, updated_at_ms,
           turn_started_at_ms, white_remaining_ms, black_remaining_ms, increment_ms
         )
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
         ON CONFLICT(match_id) DO UPDATE SET
           white_name = excluded.white_name,
           black_name = excluded.black_name,
           mode = excluded.mode,
           fen = excluded.fen,
           last_move_uci = excluded.last_move_uci,
           status = excluded.status,
           updated_at_ms = excluded.updated_at_ms,
           turn_started_at_ms = excluded.turn_started_at_ms,
           white_remaining_ms = excluded.white_remaining_ms,
           black_remaining_ms = excluded.black_remaining_ms,
           increment_ms = excluded.increment_ms`
      )
        .bind(
          matchId,
          whiteName,
          blackName,
          mode,
          fen,
          lastMoveUci,
          status,
          now,
          nextTurnStartedAtMs,
          nextWhiteRemainingMs,
          nextBlackRemainingMs,
          nextIncrementMs
        )
        .run();
      // AUT-97: Mantener viva la presencia del jugador cuando envía jugadas activas en /api/live/update
      const candidatePresenceIds = [body.playerId, body.whitePlayerId, body.blackPlayerId]
        .map((v) => cleanPlayerId(v))
        .filter((v): v is string => Boolean(v));
      if (candidatePresenceIds.length > 0) {
        const uniqueIds = Array.from(new Set(candidatePresenceIds));
        await Promise.all(
          uniqueIds.map((pid) =>
            env.DB.prepare(
              `UPDATE user_presence SET last_seen_ms = ? WHERE player_id = ?`
            )
              .bind(now, pid)
              .run()
              .catch(() => {})
          )
        );
      }

      return json({
        ok: true,
        matchId,
        updatedAtMs: now,
        serverNowMs: now,
        turnStartedAtMs: nextTurnStartedAtMs,
        whiteRemainingMs: nextWhiteRemainingMs,
        blackRemainingMs: nextBlackRemainingMs,
        incrementMs: nextIncrementMs,
      });
    }

    if (request.method === "GET" && url.pathname === "/api/live/state") {
      const matchId = (url.searchParams.get("matchId") ?? "").trim();
      if (!/^[A-Za-z0-9_-]{4,64}$/.test(matchId)) {
        return json({ ok: false, error: "matchId inválido" }, 400);
      }
      const row = await env.DB.prepare(
        `SELECT match_id, white_name, black_name, mode, fen, last_move_uci, status, updated_at_ms,
                turn_started_at_ms, white_remaining_ms, black_remaining_ms, increment_ms
         FROM live_matches WHERE match_id = ?`
      )
        .bind(matchId)
        .first<{
          match_id: string;
          white_name: string;
          black_name: string;
          mode: string;
          fen: string;
          last_move_uci: string;
          status: string;
          updated_at_ms: number;
          turn_started_at_ms: number;
          white_remaining_ms: number;
          black_remaining_ms: number;
          increment_ms: number;
        }>();
      if (!row) {
        return json({ ok: false, error: "Partida no encontrada" }, 404);
      }
      const serverNowMs = Date.now();
      return json({
        ok: true,
        serverNowMs,
        match: {
          matchId: row.match_id,
          whiteName: cleanSafeText(row.white_name, 40) || "Blancas",
          blackName: cleanSafeText(row.black_name, 40) || "Negras",
          mode: row.mode,
          fen: row.fen,
          lastMoveUci: row.last_move_uci,
          status: row.status,
          updatedAtMs: Number(row.updated_at_ms ?? 0),
          serverNowMs,
          turnStartedAtMs: Number(row.turn_started_at_ms ?? 0),
          whiteRemainingMs: Number(row.white_remaining_ms ?? 300_000),
          blackRemainingMs: Number(row.black_remaining_ms ?? 300_000),
          incrementMs: Number(row.increment_ms ?? 0),
        },
      });
    }

    if (request.method === "POST" && url.pathname === "/api/challenges/send") {
      let body: Record<string, unknown>;
      try {
        body = (await request.json()) as Record<string, unknown>;
      } catch {
        return json({ ok: false, error: "JSON inválido" }, 400);
      }
      const fromPlayerId = cleanPlayerId(body.fromPlayerId);
      const toPlayerId = cleanPlayerId(body.toPlayerId);
      const fromName = cleanSafeText(body.fromName, 40);
      if (!fromPlayerId || !toPlayerId || !isValidRankedName(fromName)) {
        return json({ ok: false, error: "Identidad válida requerida para desafiar" }, 400);
      }
      const rawCid = typeof body.challengeId === "string" ? body.challengeId.trim() : "";
      const challengeId = /^[A-Za-z0-9_-]{4,64}$/.test(rawCid)
        ? rawCid
        : `ch_${crypto.randomUUID().replace(/-/g, "").slice(0, 12)}`;
      const ALLOWED_MODES = new Set(["TWO_PLAYER_STANDARD", "TWO_PLAYER_BLINDFOLD", "DINO_TACTICS_DUEL"]);
      const rawMode = typeof body.gameMode === "string" ? body.gameMode.trim().toUpperCase() : "TWO_PLAYER_STANDARD";
      const gameMode = ALLOWED_MODES.has(rawMode) ? rawMode : "TWO_PLAYER_STANDARD";
      const timeControl = cleanSafeText(body.timeControl, 16) || "5+0";
      const ALLOWED_SIDES = new Set(["WHITE", "BLACK", "RANDOM"]);
      const rawSide = typeof body.suggestedSide === "string" ? body.suggestedSide.trim().toUpperCase() : "RANDOM";
      const suggestedSide = ALLOWED_SIDES.has(rawSide) ? rawSide : "RANDOM";
      const rawTaskId = typeof body.taskId === "string" ? body.taskId.trim() : "";
      const taskId = /^[A-Za-z0-9_-]{2,48}$/.test(rawTaskId) ? rawTaskId : null;
      const now = Date.now();
      await env.DB.prepare(
        `INSERT INTO live_challenges (challenge_id, from_player_id, from_name, to_player_id, game_mode, time_control, suggested_side, task_id, status, active_match_id, created_at_ms)
         VALUES (?, ?, ?, ?, ?, ?, ?, ?, 'pending', NULL, ?)`
      )
        .bind(challengeId, fromPlayerId, fromName, toPlayerId, gameMode, timeControl, suggestedSide, taskId, now)
        .run();
      return json({
        ok: true,
        challenge: {
          challengeId,
          fromPlayerId,
          fromName,
          toPlayerId,
          gameMode,
          timeControl,
          suggestedSide,
          taskId,
          status: "PENDING",
          activeMatchId: null,
          createdAtMs: now,
        },
      });
    }

    if (request.method === "GET" && url.pathname === "/api/challenges/inbox") {
      const playerId = cleanPlayerId(url.searchParams.get("playerId"));
      if (!playerId) {
        return json({ ok: false, error: "playerId inválido" }, 400);
      }
      const res = await env.DB.prepare(
        `SELECT challenge_id, from_player_id, from_name, to_player_id, game_mode, time_control, suggested_side, task_id, status, active_match_id, created_at_ms
         FROM live_challenges
         WHERE to_player_id = ? AND status = 'pending'
         ORDER BY created_at_ms DESC
         LIMIT 20`
      )
        .bind(playerId)
        .all<{
          challenge_id: string;
          from_player_id: string;
          from_name: string;
          to_player_id: string;
          game_mode: string;
          time_control: string;
          suggested_side: string;
          task_id: string | null;
          status: string;
          active_match_id: string | null;
          created_at_ms: number;
        }>();
      const challenges = (res.results ?? []).map((r) => ({
        challengeId: r.challenge_id,
        fromPlayerId: r.from_player_id,
        fromName: cleanSafeText(r.from_name, 40),
        toPlayerId: r.to_player_id,
        gameMode: r.game_mode,
        timeControl: r.time_control,
        suggestedSide: r.suggested_side,
        taskId: r.task_id,
        status: (r.status ?? "pending").toUpperCase(),
        activeMatchId: r.active_match_id,
        createdAtMs: Number(r.created_at_ms ?? 0),
      }));
      return json({ ok: true, challenges });
    }

    if (request.method === "GET" && url.pathname === "/api/challenges/outgoing") {
      const playerId = cleanPlayerId(url.searchParams.get("playerId"));
      if (!playerId) {
        return json({ ok: false, error: "playerId inválido" }, 400);
      }
      const cutoffMs = Date.now() - 3_600_000;
      const res = await env.DB.prepare(
        `SELECT challenge_id, from_player_id, from_name, to_player_id, game_mode, time_control, suggested_side, task_id, status, active_match_id, created_at_ms
         FROM live_challenges
         WHERE from_player_id = ? AND created_at_ms >= ?
         ORDER BY created_at_ms DESC
         LIMIT 20`
      )
        .bind(playerId, cutoffMs)
        .all<{
          challenge_id: string;
          from_player_id: string;
          from_name: string;
          to_player_id: string;
          game_mode: string;
          time_control: string;
          suggested_side: string;
          task_id: string | null;
          status: string;
          active_match_id: string | null;
          created_at_ms: number;
        }>();
      const challenges = (res.results ?? []).map((r) => ({
        challengeId: r.challenge_id,
        fromPlayerId: r.from_player_id,
        fromName: cleanSafeText(r.from_name, 40),
        toPlayerId: r.to_player_id,
        gameMode: r.game_mode,
        timeControl: r.time_control,
        suggestedSide: r.suggested_side,
        taskId: r.task_id,
        status: (r.status ?? "pending").toUpperCase(),
        activeMatchId: r.active_match_id,
        createdAtMs: Number(r.created_at_ms ?? 0),
      }));
      return json({ ok: true, challenges });
    }

    if (request.method === "POST" && url.pathname === "/api/challenges/respond") {
      let body: Record<string, unknown>;
      try {
        body = (await request.json()) as Record<string, unknown>;
      } catch {
        return json({ ok: false, error: "JSON inválido" }, 400);
      }
      const challengeId = typeof body.challengeId === "string" ? body.challengeId.trim() : "";
      const playerId = cleanPlayerId(body.playerId);
      const rawStatus = typeof body.status === "string" ? body.status.trim().toLowerCase() : "";
      if (!/^[A-Za-z0-9_-]{4,64}$/.test(challengeId) || !playerId) {
        return json({ ok: false, error: "Parámetros inválidos" }, 400);
      }
      if (rawStatus !== "accepted" && rawStatus !== "declined" && rawStatus !== "busy") {
        return json({ ok: false, error: "Estado de respuesta inválido" }, 400);
      }
      const activeMatchId = rawStatus === "accepted"
        ? `live_${crypto.randomUUID().replace(/-/g, "").slice(0, 12)}`
        : null;
      await env.DB.prepare(
        `UPDATE live_challenges
         SET status = ?, active_match_id = ?
         WHERE challenge_id = ? AND to_player_id = ?`
      )
        .bind(rawStatus, activeMatchId, challengeId, playerId)
        .run();
      const updated = await env.DB.prepare(
        `SELECT challenge_id, from_player_id, from_name, to_player_id, game_mode, time_control, suggested_side, task_id, status, active_match_id, created_at_ms
         FROM live_challenges WHERE challenge_id = ?`
      )
        .bind(challengeId)
        .first<{
          challenge_id: string;
          from_player_id: string;
          from_name: string;
          to_player_id: string;
          game_mode: string;
          time_control: string;
          suggested_side: string;
          task_id: string | null;
          status: string;
          active_match_id: string | null;
          created_at_ms: number;
        }>();
      if (!updated) return json({ ok: false, error: "Desafío no encontrado" }, 404);
      return json({
        ok: true,
        challenge: {
          challengeId: updated.challenge_id,
          fromPlayerId: updated.from_player_id,
          fromName: cleanSafeText(updated.from_name, 40),
          toPlayerId: updated.to_player_id,
          gameMode: updated.game_mode,
          timeControl: updated.time_control,
          suggestedSide: updated.suggested_side,
          taskId: updated.task_id,
          status: (updated.status ?? "pending").toUpperCase(),
          activeMatchId: updated.active_match_id,
          createdAtMs: Number(updated.created_at_ms ?? 0),
        },
      });
    }

    // === AUT-79: Política de versión mínima y actualización obligatoria ===
    if (request.method === "GET" && url.pathname === "/api/app/version-policy") {
      return json({
        latestVersionCode: 66,
        latestVersionName: "1.4",
        minSupportedVersionCode: 1,
        forceUpdate: false,
        updateUrl: "https://github.com/GianCL/ChessVoice/releases/latest",
        message: "",
      });
    }

    return json({ error: "Ruta no encontrada" }, 404);
  },
};
