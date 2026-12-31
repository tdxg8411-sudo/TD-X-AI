const json = (data, status = 200, headers = {}) =>
  new Response(JSON.stringify(data), { status, headers });

async function openAI(messages, env) {
  if (!env.OPENAI_API_KEY) throw new Error("OPENAI_API_KEY is not configured");
  const r = await fetch("https://api.openai.com/v1/chat/completions", {
    method: "POST",
    headers: { Authorization: "Bearer " + env.OPENAI_API_KEY, "Content-Type": "application/json" },
    body: JSON.stringify({ model: env.OPENAI_MODEL || "gpt-4.1-mini", messages, max_completion_tokens: 4096 })
  });
  const data = await r.json();
  if (!r.ok) throw new Error(data.error?.message || "OpenAI request failed");
  return data.choices?.[0]?.message?.content || "";
}

async function gemini(messages, env, webSearch = false) {
  if (!env.GEMINI_API_KEY) throw new Error("GEMINI_API_KEY is not configured");
  const system = messages.find(m => m.role === "system")?.content || "";
  const contents = messages.filter(m => m.role !== "system").map(m => ({
    role: m.role === "assistant" ? "model" : "user",
    parts: [{ text: typeof m.content === "string" ? m.content : JSON.stringify(m.content) }]
  }));
  const model = webSearch ? (env.GEMINI_SEARCH_MODEL || "gemini-2.5-flash") : (env.GEMINI_MODEL || "gemini-3.5-flash-lite");
  const r = await fetch("https://generativelanguage.googleapis.com/v1beta/models/" + model + ":generateContent?key=" + encodeURIComponent(env.GEMINI_API_KEY), {
    method: "POST", headers: { "Content-Type": "application/json" },
    body: JSON.stringify({
      systemInstruction: { parts: [{ text: system }] },
      contents,
      generationConfig: { maxOutputTokens: 4096 },
      ...(webSearch ? { tools: [{ google_search: {} }] } : {})
    })
  });
  const data = await r.json();
  if (!r.ok) throw new Error(data.error?.message || "Gemini request failed");
  const candidate = data.candidates?.[0];
  let answer = candidate?.content?.parts?.map(p => p.text || "").join("") || "";
  const grounding = candidate?.groundingMetadata;
  const sources = (grounding?.groundingChunks || []).map(x => x.web).filter(x => x?.uri);
  if (sources.length) {
    answer += "\n\nस्रोत (Google Search):\n" +
      sources.slice(0, 8).map((x, i) => (i + 1) + ". " + (x.title || x.uri) + " — " + x.uri).join("\n");
  }
  const suggestions = grounding?.webSearchQueries || [];
  if (suggestions.length) answer += "\n\nखोज सुझाव: " + suggestions.join(" • ");
  return answer;
}

async function claude(messages, env) {
  if (!env.ANTHROPIC_API_KEY) throw new Error("ANTHROPIC_API_KEY is not configured");
  const system = messages.find(m => m.role === "system")?.content || "";
  const input = messages.filter(m => m.role !== "system").map(m => ({
    role: m.role === "assistant" ? "assistant" : "user",
    content: typeof m.content === "string" ? m.content : JSON.stringify(m.content)
  }));
  const r = await fetch("https://api.anthropic.com/v1/messages", {
    method: "POST",
    headers: {
      "x-api-key": env.ANTHROPIC_API_KEY,
      "anthropic-version": "2023-06-01",
      "content-type": "application/json"
    },
    body: JSON.stringify({ model: env.ANTHROPIC_MODEL || "claude-sonnet-4-20250514", max_tokens: 4096, system, messages: input })
  });
  const data = await r.json();
  if (!r.ok) throw new Error(data.error?.message || "Claude request failed");
  return data.content?.filter(p => p.type === "text").map(p => p.text).join("") || "";
}

export default {
  async fetch(request, env) {
    const headers = {
      "Access-Control-Allow-Origin": "*",
      "Access-Control-Allow-Methods": "GET, POST, OPTIONS",
      "Access-Control-Allow-Headers": "Content-Type, Authorization",
      "Content-Type": "application/json"
    };
    if (request.method === "OPTIONS") return new Response(null, { headers });
    const url = new URL(request.url);
    if (url.pathname === "/health" && request.method === "GET") {
      return json({
        ok: true,
        service: "TDX AI Backend",
        providers: {
          openai: Boolean(env.OPENAI_API_KEY),
          gemini: Boolean(env.GEMINI_API_KEY),
          claude: Boolean(env.ANTHROPIC_API_KEY)
        }
      }, 200, headers);
    }
    if (url.pathname !== "/chat" || request.method !== "POST") return json({ error: "Not found" }, 404, headers);
    if (env.APP_ACCESS_TOKEN && request.headers.get("Authorization") !== "Bearer " + env.APP_ACCESS_TOKEN) {
      return json({ error: "Unauthorized" }, 401, headers);
    }
    try {
      const body = await request.json();
      if (!Array.isArray(body.messages) || body.messages.length < 1 || body.messages.length > 42) {
        return json({ error: "Invalid messages" }, 400, headers);
      }
      const provider = String(body.provider || "gemini").toLowerCase();
      const webSearch = body.webSearch === true;
      const call = (provider === "gemini" || webSearch) ? () => gemini(body.messages, env, webSearch)
        : provider === "claude" ? () => claude(body.messages, env)
        : provider === "openai" ? () => openAI(body.messages, env) : null;

      let answer;
      if (provider === "council" && !webSearch) {
        const available = [
          ["OpenAI", env.OPENAI_API_KEY, () => openAI(body.messages, env)],
          ["Gemini", env.GEMINI_API_KEY, () => gemini(body.messages, env)],
          ["Claude", env.ANTHROPIC_API_KEY, () => claude(body.messages, env)]
        ].filter(item => item[1]);
        if (available.length < 2 || !env.OPENAI_API_KEY) return json({ error: { message: "AI Council के लिए OPENAI_API_KEY (final summary) और कम-से-कम एक अन्य provider key सेट करें: GEMINI_API_KEY या ANTHROPIC_API_KEY." } }, 503, headers);
        const results = await Promise.all(available.map(async ([name, , fn]) => {
          try { return { name, answer: await fn() }; }
          catch (e) { return { name, answer: "Provider error: " + e.message }; }
        }));
        const synthesisMessages = [
          ...body.messages,
          { role: "user", content: "AI Council: नीचे अलग-अलग AI के उत्तर हैं। इनके बीच सहमति/असहमति जाँचकर हिंदी में एक स्पष्ट, तथ्य-सावधान संयुक्त उत्तर दो.\n\n" +
            results.map(x => "## " + x.name + "\n" + x.answer).join("\n\n") }
        ];
        answer = await openAI(synthesisMessages, env);
      } else {
        if (!call) return json({ error: { message: "Unsupported provider. Use openai, gemini, claude, or council." } }, 400, headers);
        try {
          answer = await call();
        } catch (providerError) {
          const message = String(providerError?.message || "");
          const isOpenAICreditError = provider === "openai" &&
            /credit|billing|quota|insufficient_quota|exceeded your current quota/i.test(message);
          if (isOpenAICreditError && env.GEMINI_API_KEY) {
            answer = await gemini(body.messages, env);
          } else {
            throw providerError;
          }
        }
      }
      return json({ choices: [{ message: { role: "assistant", content: answer } }] }, 200, headers);
    } catch (e) {
      return json({ error: { message: e.message || "Request failed" } }, 502, headers);
    }
  }
};
