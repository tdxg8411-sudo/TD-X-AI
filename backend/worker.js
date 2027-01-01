export default {
  async fetch(request, env) {
    const url = new URL(request.url);
    const isVoiceAudio = url.pathname === "/voice" && request.method === "POST";
    const headers = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      "Content-Type": "application/json"
    };
    if (request.method === "OPTIONS") return new Response(null, { headers });

    if (url.pathname === "/voices" && request.method === "GET") {
      if (!env.ELEVENLABS_API_KEY) {
        return new Response(JSON.stringify({ error: "ElevenLabs API key is not configured" }), { status: 503, headers });
      }
      try {
        const upstream = await fetch("https://api.elevenlabs.io/v2/voices?page_size=100", {
          headers: { "xi-api-key": env.ELEVENLABS_API_KEY, "Accept": "application/json" }
        });
        const payload = await upstream.text();
        return new Response(payload, { status: upstream.status, headers });
      } catch (_) {
        return new Response(JSON.stringify({ error: "Could not load ElevenLabs voices" }), { status: 502, headers });
      }
    }

    if (isVoiceAudio) {
      if (!env.ELEVENLABS_API_KEY) {
        return new Response(JSON.stringify({ error: "ElevenLabs API key is not configured" }), { status: 503, headers });
      }
      try {
        const body = await request.json();
        const text = typeof body.text === "string" ? body.text.trim() : "";
        const voiceId = typeof body.voice_id === "string" ? body.voice_id.trim() : "";
        if (!text || text.length > 1800 || !voiceId || !/^[A-Za-z0-9_-]{8,64}$/.test(voiceId)) {
          return new Response(JSON.stringify({ error: "Invalid text or voice_id" }), { status: 400, headers });
        }
        const upstream = await fetch("https://api.elevenlabs.io/v1/text-to-speech/" + encodeURIComponent(voiceId) + "?output_format=mp3_44100_128", {
          method: "POST",
          headers: {
            "xi-api-key": env.ELEVENLABS_API_KEY,
            "Content-Type": "application/json",
            "Accept": "audio/mpeg"
          },
          body: JSON.stringify({
            text,
            model_id: "eleven_multilingual_v2",
            voice_settings: { stability: 0.48, similarity_boost: 0.78, style: 0.25, use_speaker_boost: true }
          })
        });
        if (!upstream.ok) {
          const detail = await upstream.text();
          return new Response(JSON.stringify({ error: "ElevenLabs voice request failed", detail: detail.slice(0, 500) }), { status: upstream.status, headers });
        }
        return new Response(upstream.body, {
          status: 200,
          headers: {
            ...headers,
            "Content-Type": "audio/mpeg",
            "Cache-Control": "no-store"
          }
        });
      } catch (_) {
        return new Response(JSON.stringify({ error: "Voice request failed" }), { status: 500, headers });
      }
    }

    if (url.pathname !== "/chat" || request.method !== "POST") {
      return new Response(JSON.stringify({ error: "Not found" }), { status: 404, headers });
    }
    if (!env.OPENAI_API_KEY) {
      return new Response(JSON.stringify({ error: "Backend API key is not configured" }), { status: 503, headers });
    }
    try {
      const body = await request.json();
      if (!Array.isArray(body.messages) || body.messages.length < 1 || body.messages.length > 42) {
        return new Response(JSON.stringify({ error: "Invalid messages" }), { status: 400, headers });
      }
      const upstream = await fetch("https://api.openai.com/v1/chat/completions", {
        method: "POST",
        headers: {
          "Authorization": "Bearer " + env.OPENAI_API_KEY,
          "Content-Type": "application/json"
        },
        body: JSON.stringify({
          model: "gpt-6.2-sol",
          reasoning_effort: "medium",
          messages: body.messages,
          max_completion_tokens: 4096
        })
      });
      return new Response(await upstream.text(), { status: upstream.status, headers });
    } catch (_) {
      return new Response(JSON.stringify({ error: "Request failed" }), { status: 500, headers });
    }
  }
};
