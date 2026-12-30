export default {
  async fetch(request, env) {
    const headers = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type",
      "Content-Type": "application/json"
    };
    if (request.method === "OPTIONS") return new Response(null, { headers });
    const url = new URL(request.url);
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
