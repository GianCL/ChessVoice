/**
 * Relé seguro y desacoplado hacia Lichess Broadcast (`AUT-57`).
 * - Cero tokens en código fuente, D1 ni respuestas.
 * - Degradación limpia cuando `LICHESS_BROADCAST_TOKEN` no está configurado.
 * - Sanitización estricta de PGN y errores, más backoff `HTTP 429` (2..60 s).
 */

export interface LichessBroadcastMappingRow {
  tournament_ref: string;
  board_uid: string;
  lichess_round_id: string;
  board_number: number;
  enabled: number;
  lichess_relay_status: string;
  lichess_relay_error: string;
  lichess_relay_retry_after_ms: number;
  lichess_relay_updated_at: number | null;
  updated_at: number;
}

export type LichessRelayStatus =
  | "not_applicable"
  | "unmapped"
  | "unconfigured"
  | "backoff"
  | "debounced"
  | "queued"
  | "sent"
  | "rate_limited"
  | "error";

export interface LichessRelayOutcome {
  relayStatus: LichessRelayStatus;
  retryAfterSec?: number;
  sanitizedError?: string;
}

export const LICHESS_MIN_PUSH_INTERVAL_MS = 2_000;
const MAX_PGN_BYTES = 65_536;

export function isValidLichessRoundId(raw: string): boolean {
  return /^[A-Za-z0-9]{6,16}$/.test(raw.trim());
}

export function sanitizePgnForLichess(rawPgn: string): string {
  const cleaned = rawPgn
    .replace(/\r\n/g, "\n")
    .replace(/\r/g, "\n")
    .split("\n")
    .filter((line) => !/^\s*\[(email|whiteemail|blackemail|sid)\s/i.test(line))
    .join("\n")
    .replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "")
    .replace(/\bBearer\s+[A-Za-z0-9._-]+/gi, "Bearer <redacted>")
    .trim();
  return cleaned.length > MAX_PGN_BYTES ? cleaned.slice(0, MAX_PGN_BYTES) : cleaned;
}

export function clampRetryAfterSeconds(headerValue: string | null | undefined): number {
  const parsed = Number((headerValue ?? "").trim());
  if (!Number.isFinite(parsed) || parsed <= 0) return 8;
  return Math.max(2, Math.min(60, Math.round(parsed)));
}

export function sanitizeRelayError(raw: string): string {
  return raw
    .replace(/[^\s@]+@[^\s@]+\.[^\s@]+/g, "<email>")
    .replace(/\bBearer\s+[A-Za-z0-9._-]+/gi, "Bearer <redacted>")
    .replace(/\blip_[A-Za-z0-9]+/g, "<token>")
    .replace(/[\r\n]+/g, " ")
    .replace(/\s+/g, " ")
    .trim()
    .slice(0, 160);
}

export function timingSafeEqualStrings(a: string, b: string): boolean {
  const enc = new TextEncoder();
  const ab = enc.encode(a);
  const bb = enc.encode(b);
  const maxLen = Math.max(ab.length, bb.length);
  let diff = ab.length ^ bb.length;
  for (let i = 0; i < maxLen; i++) {
    diff |= (ab[i] ?? 0) ^ (bb[i] ?? 0);
  }
  return diff === 0;
}

export function evaluateRelayEligibility(params: {
  mode: string;
  tournamentRef: string;
  boardUid: string;
  isFinalResult: boolean;
  mapping: LichessBroadcastMappingRow | null;
  token: string | undefined;
  nowMs: number;
}): LichessRelayStatus {
  if (params.mode !== "tournament" || !params.tournamentRef || !params.boardUid) {
    return "not_applicable";
  }
  const m = params.mapping;
  if (!m || m.enabled !== 1 || !isValidLichessRoundId(m.lichess_round_id)) {
    return "unmapped";
  }
  const token = (params.token ?? "").trim();
  if (!token) {
    return "unconfigured";
  }
  if (m.lichess_relay_retry_after_ms > params.nowMs) {
    return "backoff";
  }
  if (
    !params.isFinalResult &&
    m.lichess_relay_updated_at !== null &&
    params.nowMs - m.lichess_relay_updated_at < LICHESS_MIN_PUSH_INTERVAL_MS
  ) {
    return "debounced";
  }
  return "queued";
}

export async function recordRelayStatus(
  db: D1Database,
  tournamentRef: string,
  boardUid: string,
  status: LichessRelayStatus,
  errorMsg: string,
  retryAfterMs: number,
  nowMs: number
): Promise<void> {
  await db
    .prepare(
      `UPDATE lichess_broadcast_mappings
       SET lichess_relay_status = ?,
           lichess_relay_error = ?,
           lichess_relay_retry_after_ms = ?,
           lichess_relay_updated_at = ?
       WHERE tournament_ref = ? AND board_uid = ?`
    )
    .bind(status, sanitizeRelayError(errorMsg), Math.max(0, Math.floor(retryAfterMs)), nowMs, tournamentRef, boardUid)
    .run();
}

export async function executeLichessRoundPush(params: {
  db: D1Database;
  mapping: LichessBroadcastMappingRow;
  token: string;
  rawPgn: string;
  nowMs: number;
  fetchImpl?: typeof fetch;
}): Promise<LichessRelayOutcome> {
  const fetchFn = params.fetchImpl ?? fetch;
  const cleanPgn = sanitizePgnForLichess(params.rawPgn);
  if (!cleanPgn) {
    await recordRelayStatus(
      params.db,
      params.mapping.tournament_ref,
      params.mapping.board_uid,
      "error",
      "PGN vacío tras sanitización",
      0,
      params.nowMs
    );
    return { relayStatus: "error", sanitizedError: "PGN vacío tras sanitización" };
  }

  const endpoint = `https://lichess.org/api/broadcast/round/${encodeURIComponent(params.mapping.lichess_round_id)}/push`;
  try {
    const resp = await fetchFn(endpoint, {
      method: "POST",
      headers: {
        Authorization: `Bearer ${params.token.trim()}`,
        "Content-Type": "text/plain; charset=utf-8",
      },
      body: cleanPgn,
    });
    if (resp.ok) {
      await recordRelayStatus(
        params.db,
        params.mapping.tournament_ref,
        params.mapping.board_uid,
        "sent",
        "",
        0,
        params.nowMs
      );
      return { relayStatus: "sent" };
    }
    if (resp.status === 429) {
      const retrySec = clampRetryAfterSeconds(resp.headers.get("Retry-After"));
      const msg = `HTTP 429 retry_after=${retrySec}s`;
      await recordRelayStatus(
        params.db,
        params.mapping.tournament_ref,
        params.mapping.board_uid,
        "rate_limited",
        msg,
        params.nowMs + retrySec * 1_000,
        params.nowMs
      );
      return { relayStatus: "rate_limited", retryAfterSec: retrySec, sanitizedError: msg };
    }
    const msg = `HTTP ${resp.status}`;
    await recordRelayStatus(
      params.db,
      params.mapping.tournament_ref,
      params.mapping.board_uid,
      "error",
      msg,
      0,
      params.nowMs
    );
    return { relayStatus: "error", sanitizedError: msg };
  } catch (err) {
    const msg = sanitizeRelayError(err instanceof Error ? err.message : "network_error");
    await recordRelayStatus(
      params.db,
      params.mapping.tournament_ref,
      params.mapping.board_uid,
      "error",
      msg,
      0,
      params.nowMs
    );
    return { relayStatus: "error", sanitizedError: msg };
  }
}
