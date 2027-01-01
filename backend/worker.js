export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const headers = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      "Content-Type": "application/json"
    };
    if (request.method === "OPTIONS") return new Response(null, { headers });

    // Voice endpoints are retained for compatibility, but the free app build uses
    // Android's built-in text-to-speech and does not call ElevenLabs automatically.
    if (url.pathname === "/voices" && request.method === "GET") {
      return new Response(JSON.stringify({ voices: [], note: "Use Android built-in voices for no-cost speech." }), { headers });
    }

    if (url.pathname === "/voice" && request.method === "POST") {
      return new Response(JSON.stringify({ error: "Online voice disabled in free mode. Use Android text-to-speech." }), { status: 410, headers });
    }

    if (url.pathname !== "/chat" || request.method !== "POST") {
      return new Response(JSON.stringify({ error: "Not found" }), { status: 404, headers });
    }
    if (!env.GEMINI_API_KEY) {
      return new Response(JSON.stringify({ error: "GEMINI_API_KEY is not configured in Cloudflare Worker secrets." }), { status: 503, headers });
    }

    try {
      const body = await request.json();
      if (!Array.isArray(body.messages) || body.messages.length < 1 || body.messages.length > 42) {
        return new Response(JSON.stringify({ error: "Invalid messages" }), { status: 400, headers });
      }

      const systemParts = [];
      const contents = [];
      for (const message of body.messages) {
        const role = message?.role;
        if (role === "system" || role === "developer") {
          if (typeof message.content === "string" && message.content.trim()) systemParts.push(message.content);
          continue;
        }
        if (role !== "user" && role !== "assistant") continue;
        const parts = [];
        if (typeof message.content === "string") {
          if (message.content.trim()) parts.push({ text: message.content });
        } else if (Array.isArray(message.content)) {
          for (const item of message.content) {
            if (item?.type === "text" && typeof item.text === "string") {
              parts.push({ text: item.text });
            } else if (item?.type === "image_url" && typeof item.image_url?.url === "string") {
              const match = item.image_url.url.match(/^data:([^;]+);base64,([A-Za-z0-9+/=]+)$/);
              if (match) parts.push({ inline_data: { mime_type: match[1], data: match[2] } });
            }
          }
        }
        if (parts.length) contents.push({ role: role === "assistant" ? "model" : "user", parts });
      }

      if (!contents.length) {
        return new Response(JSON.stringify({ error: "No usable user message was supplied." }), { status: 400, headers });
      }

      const upstream = await fetch(
        "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent?key=" + encodeURIComponent(env.GEMINI_API_KEY),
        {
          method: "POST",
          headers: { "Content-Type": "application/json" },
          body: JSON.stringify({
            system_instruction: { parts: [{ text: systemParts.join("\n\n") }] },
            contents,
            generationConfig: { temperature: 0.7, maxOutputTokens: 4096 }
          })
        }
      );

      const raw = await upstream.text();
      if (!upstream.ok) return new Response(raw, { status: upstream.status, headers });

      const result = JSON.parse(raw);
      const answer = (result.candidates?.[0]?.content?.parts || [])
        .map(part => typeof part.text === "string" ? part.text : "")
        .join("")
        .trim();
      if (!answer) {
        return new Response(JSON.stringify({ error: { message: "Gemini ने खाली जवाब दिया।" } }), { status: 502, headers });
      }

      // Keep the OpenAI-compatible response shape expected by the existing Android app.
      return new Response(JSON.stringify({
        choices: [{ message: { role: "assistant", content: answer } }],
        provider: "Gemini",
        model: "gemini-3.5-flash-lite"
      }), { status: 200, headers });
    } catch (error) {
      return new Response(JSON.stringify({ error: { message: "Gemini request failed: " + String(error).slice(0, 300) } }), { status: 500, headers });
    }
  }
};
