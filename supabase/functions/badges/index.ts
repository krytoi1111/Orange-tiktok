// Публичный список бейджей для приложения: GET /functions/v1/badges
// Деплой: supabase functions deploy badges --no-verify-jwt
// (в Dashboard: Edge Functions -> badges -> выключить «Verify JWT»)
import { createClient } from "jsr:@supabase/supabase-js@2";

Deno.serve(async () => {
  const sb = createClient(
    Deno.env.get("SUPABASE_URL")!,
    Deno.env.get("SUPABASE_SERVICE_ROLE_KEY")!, // есть в Edge Functions по умолчанию, в приложение не попадает
  );
  const [badges, held, notice] = await Promise.all([
    sb.from("badge").select("id,title,text,button,colour,image").order("sort"),
    sb.from("held").select("badge_id,uid"),
    sb.from("notice").select("update_on,title,text,link").eq("id", 1).maybeSingle(),
  ]);
  if (badges.error || held.error) {
    return new Response(JSON.stringify({ error: "db" }), { status: 500 });
  }
  const users: Record<string, string[]> = {};
  for (const h of held.data ?? []) (users[h.badge_id] ??= []).push(h.uid);

  const body = {
    badges: (badges.data ?? []).map((b) => ({ ...b, users: users[b.id] ?? [] })),
    verdicts: {},
    update: {
      on: notice.data?.update_on ?? false,
      title: notice.data?.title ?? "Вышло новое обновление",
      text: notice.data?.text ?? "Мод пора обновить для обновления - @ttclickmod",
      link: notice.data?.link ?? "https://t.me/ttclickmod",
    },
    now: Math.floor(Date.now() / 1000),
  };
  return new Response(JSON.stringify(body), {
    headers: {
      "content-type": "application/json; charset=utf-8",
      "cache-control": "public, max-age=30",
      "access-control-allow-origin": "*",
    },
  });
});
