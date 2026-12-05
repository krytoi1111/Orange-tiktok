// Сохранение градиента ника: POST /functions/v1/gradient  {"uid": "...", "colours": ["FF8A00","FFD400"]}
// Пустой или отсутствующий "colours" убирает градиент.
// Деплой: supabase functions deploy gradient --no-verify-jwt  (в Dashboard: выключить «Verify JWT»)
// Доступ: только аккаунты со значком «Спонсор» (таблица held) и разработчики из списка ниже.
// Важно: приложение не доказывает, чей это UID, поэтому кто-то мог бы поменять градиент чужому спонсору.
// Для личного мода это безвредно (меняется только цвет ника); защиту можно добавить позже.
import { createClient } from "jsr:@supabase/supabase-js@2";

const DEVELOPERS = ["7601186867522339848", "7128318769517134853"];
const ALLOWED = ["sponsor"];
const reply = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), {
    status,
    headers: { "content-type": "application/json; charset=utf-8" },
  });

Deno.serve(async (req) => {
  if (req.method !== "POST") return reply({ error: "method" }, 405);
  let body: Record<string, unknown>;
  try {
    body = await req.json();
  } catch {
    return reply({ error: "json" }, 400);
  }

  const uid = String(body?.uid ?? "");
  if (!/^[0-9]{10,25}$/.test(uid)) return reply({ error: "uid" }, 400);

  const sb = createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!,
  );

  // who may have a gradient
  let allowed = DEVELOPERS.includes(uid);
  if (!allowed) {
    const held = await sb.from("held").select("badge_id").eq("uid", uid).in("badge_id", ALLOWED);
    allowed = !held.error && (held.data?.length ?? 0) > 0;
  }
  if (!allowed) return reply({ error: "supporters only" }, 403);

  const colours = body?.colours;
  if (colours === undefined || (Array.isArray(colours) && colours.length === 0)) {
    await sb.from("gradients").delete().eq("uid", uid);
    return reply({ ok: true });
  }
  if (
    !Array.isArray(colours) || colours.length < 2 || colours.length > 8 ||
    !colours.every((c) => typeof c === "string" && /^[0-9A-Fa-f]{6}$/.test(c))
  ) return reply({ error: "colours" }, 400);

  // not more often than every 10 seconds
  const old = await sb.from("gradients").select("updated_at").eq("uid", uid).maybeSingle();
  if (old.data && Date.now() - new Date(old.data.updated_at).getTime() < 10_000) {
    return reply({ error: "wait" }, 429);
  }

  const { error } = await sb.from("gradients").upsert({
    uid,
    colours: colours.map((c) => String(c).toUpperCase()),
    updated_at: new Date().toISOString(),
  });
  return error ? reply({ error: "db" }, 500) : reply({ ok: true });
});
