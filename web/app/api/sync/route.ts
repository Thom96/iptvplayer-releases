import { createHash } from "node:crypto";
import { NextResponse } from "next/server";
import { hasDatabase, one } from "@/lib/db";

export const dynamic = "force-dynamic";

/** The app's account key: 64 hex characters, derived on the TV from the IPTV login (never the login itself). */
const KEY = /^[0-9a-f]{64}$/;
/** A household's profiles, progress and favourites fit easily; this keeps abuse small. */
const MAX_BYTES = 512 * 1024;

function account(req: Request): string | null {
  const key = req.headers.get("x-gallo-account");
  if (!key || !KEY.test(key)) return null;
  return createHash("sha256").update(key).digest("hex");
}

/**
 * Watch data shared between the TVs of one IPTV account: profiles, continue watching, favourites, recent
 * channels. The app merges; this only stores, with a version so two TVs can't overwrite each other.
 *
 * GET  (header X-Gallo-Account)                  → { version, data } (version 0 and data null: nothing yet)
 * PUT  (same header, body { version, data })     → { version } with the new version, or 409 with
 *      { version, data } when another TV saved in between: the app merges that and tries again.
 */
export async function GET(req: Request) {
  if (!hasDatabase()) return NextResponse.json({ error: "no_database" }, { status: 503 });
  const acc = account(req);
  if (!acc) return NextResponse.json({ error: "bad_account" }, { status: 400 });
  const row = await one<{ version: number; data: string }>("SELECT version, data FROM sync_state WHERE account = $1", [acc]);
  return NextResponse.json(row ? { version: row.version, data: JSON.parse(row.data) } : { version: 0, data: null }, {
    headers: { "Cache-Control": "no-store" },
  });
}

export async function PUT(req: Request) {
  if (!hasDatabase()) return NextResponse.json({ error: "no_database" }, { status: 503 });
  const acc = account(req);
  if (!acc) return NextResponse.json({ error: "bad_account" }, { status: 400 });
  const text = await req.text();
  if (text.length > MAX_BYTES) return NextResponse.json({ error: "too_large" }, { status: 413 });
  let body: { version?: unknown; data?: unknown };
  try {
    body = JSON.parse(text);
  } catch {
    return NextResponse.json({ error: "bad_json" }, { status: 400 });
  }
  const version = body.version;
  if (typeof version !== "number" || !Number.isInteger(version) || version < 0) {
    return NextResponse.json({ error: "bad_version" }, { status: 400 });
  }
  if (typeof body.data !== "object" || body.data === null || Array.isArray(body.data)) {
    return NextResponse.json({ error: "bad_data" }, { status: 400 });
  }
  const data = JSON.stringify(body.data);
  // Only on top of the version the TV started from; otherwise someone else saved first.
  const saved =
    version === 0
      ? await one<{ version: number }>(
          "INSERT INTO sync_state (account, version, data) VALUES ($1, 1, $2) ON CONFLICT (account) DO NOTHING RETURNING version",
          [acc, data],
        )
      : await one<{ version: number }>(
          "UPDATE sync_state SET version = version + 1, data = $2, updated_at = now() WHERE account = $1 AND version = $3 RETURNING version",
          [acc, data, version],
        );
  if (saved) return NextResponse.json({ version: saved.version });
  const current = await one<{ version: number; data: string }>("SELECT version, data FROM sync_state WHERE account = $1", [acc]);
  return NextResponse.json(
    current ? { version: current.version, data: JSON.parse(current.data) } : { version: 0, data: null },
    { status: 409 },
  );
}
