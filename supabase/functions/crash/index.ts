// Приём отчётов об ошибках из приложения: POST /functions/v1/crash
// Деплой: supabase functions deploy crash --no-verify-jwt  (в Dashboard: выключить «Verify JWT»)
// Отчёт присылается только если человек сам согласился в приложении (окно при первом запуске).
// В таблицу пишет эта функция (service role); читать отчёты может только админ (RLS).
import { createClient } from "jsr:@supabase/supabase-js@2";

const MAX_BYTES = 20_000;           // приложение режет отчёт до 16 000 байт
const ok = (v: boolean, status = 200) =>
  new Response(JSON.stringify({ ok: v }), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });

Deno.serve(async (req) => {
  if (req.method !== "POST") return ok(false, 405);

  const raw = await req.text();
  if (raw.length === 0 || new TextEncoder().encode(raw).length > MAX_BYTES) return ok(false, 413);

  let body: Record<string, unknown>;
  try {
    body = JSON.parse(raw);
  } catch {
    return ok(false, 400);
  }
  if (typeof body !== "object" || body === null) return ok(false, 400);

  const id = String(body.id ?? "");
  if (!/^[0-9a-fA-F-]{36}$/.test(id)) return ok(false, 400);

  const stack = String(body.stack ?? "");
  const sb = createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
  );
  // защита от залива: не больше 120 отчётов в минуту на весь проект
  const since = new Date(Date.now() - 60_000).toISOString();
  const recent = await sb.from("reports").select("id", { count: "exact", head: true }).gte("created_at", since);
  if ((recent.count ?? 0) > 120) return ok(false, 429);

  const { error } = await sb.from("reports").upsert(
    {
      id,
      version: String(body.version ?? "").slice(0, 40),
      summary: stack.split("\n")[0].slice(0, 300),
      payload: body,
    },
    { onConflict: "id", ignoreDuplicates: true },
  );
  return ok(!error, error ? 500 : 200);
});
