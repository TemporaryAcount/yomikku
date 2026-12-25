const CORS = {
  "Content-Type": "application/json",
  "Access-Control-Allow-Origin": "*",
  "Access-Control-Allow-Methods": "GET,POST,OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type",
};

const cleanPin = (p) => {
  const s = (p || "").trim().replace(/[^A-Za-z0-9_-]/g, "");
  return s.length >= 4 && s.length <= 32 ? s : null;
};

export default {
  async fetch(req, env) {
    if (req.method === "OPTIONS") return new Response(null, { status: 204, headers: CORS });

    const m = new URL(req.url).pathname.match(/^\/sync\/([^/]+)\/?$/);
    if (!m) return new Response(JSON.stringify({ error: "Not found" }), { status: 404, headers: CORS });

    const pin = cleanPin(decodeURIComponent(m[1]));
    if (!pin) return new Response(JSON.stringify({ error: "Bad PIN" }), { status: 400, headers: CORS });

    const key = "room:" + pin;
    const current = (await env.SYNC_KV.get(key, { type: "json" })) || {};

    if (req.method === "GET") {
      return new Response(JSON.stringify({ room: pin, records: current }), { headers: CORS });
    }

    if (req.method === "POST") {
      const incoming = (await req.json().catch(() => null))?.records;
      if (!incoming || typeof incoming !== "object") {
        return new Response(JSON.stringify({ error: "Send { records }" }), { status: 400, headers: CORS });
      }

      const merged = { ...current };
      for (const [k, rec] of Object.entries(incoming)) {
        if (!rec || typeof rec !== "object") continue;
        const prev = merged[k];
        if (!prev || Number(rec.updatedAt || 0) >= Number(prev.updatedAt || 0)) {
          merged[k] = { ...prev, ...rec, mangaKey: k, updatedAt: Number(rec.updatedAt || Date.now()) };
        }
      }

      await env.SYNC_KV.put(key, JSON.stringify(merged));
      return new Response(JSON.stringify({ room: pin, records: merged }), { headers: CORS });
    }

    return new Response(JSON.stringify({ error: "Method not allowed" }), { status: 405, headers: CORS });
  },
};
