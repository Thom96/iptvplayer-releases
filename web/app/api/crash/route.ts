import { NextResponse } from "next/server";
import { hasDatabase, q } from "@/lib/db";

export const dynamic = "force-dynamic";

/** The app sends at most 16,000 characters; a little room for multi-byte text. */
const MAX_BYTES = 64 * 1024;
/** Only the newest reports are kept. */
const KEEP = 500;

/**
 * Crash reports from the app: the technical error of the last crash on a TV, with the login blanked out on the
 * TV before it is sent (see CrashLog in the app). Nothing in it identifies the account.
 *
 * POST (text body)                                   → 204
 * GET  (header X-Gallo-Admin: CRASH_READ_TOKEN)      → the newest 50 reports; 404 without the right token.
 */
export async function POST(req: Request) {
  if (!hasDatabase()) return NextResponse.json({ error: "no_database" }, { status: 503 });
  const text = await req.text();
  if (!text.trim()) return NextResponse.json({ error: "empty" }, { status: 400 });
  if (text.length > MAX_BYTES) return NextResponse.json({ error: "too_large" }, { status: 413 });
  await q("INSERT INTO crash_log (report) VALUES ($1)", [text]);
  await q("DELETE FROM crash_log WHERE id <= (SELECT MAX(id) - $1 FROM crash_log)", [KEEP]);
  return new NextResponse(null, { status: 204 });
}

export async function GET(req: Request) {
  const token = process.env.CRASH_READ_TOKEN;
  if (!token || req.headers.get("x-gallo-admin") !== token) return NextResponse.json({ error: "not_found" }, { status: 404 });
  if (!hasDatabase()) return NextResponse.json({ error: "no_database" }, { status: 503 });
  const rows = await q<{ id: number; report: string; created_at: string }>(
    "SELECT id, report, created_at FROM crash_log ORDER BY id DESC LIMIT 50",
  );
  return NextResponse.json(rows, { headers: { "Cache-Control": "no-store" } });
}
