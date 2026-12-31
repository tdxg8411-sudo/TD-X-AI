# TD-X-AI
TD X AI – Your Personal AI Assistant for Android. Hindi voice assistant, smart AI chat, internet search, productivity tools, coding help and Android automation.


## OpenAI backend setup

The Android app now expects a backend URL and sends chat requests to `POST /chat`.
Deploy `backend/worker.js` as a Cloudflare Worker, then add a Worker secret named
`OPENAI_API_KEY` containing your OpenAI API key. Do not put the key in Android,
GitHub source files, or a public build artifact.

After deployment, open TD X AI, tap the three-dot menu, choose **Backend URL**,
and enter the Worker base URL (without `/chat`). The app appends `/chat`.

The GitHub Actions Android workflow builds the APK when changes are pushed to
`main`. This Worker source still needs to be deployed to a hosting account before
chat can connect. Protect the public endpoint with platform rate limits and
monitor usage before sharing the app widely.

## Multi-AI setup (TDX Super AI)

The Android app lets you choose a provider from the menu: **AI Provider**.

- **OpenAI / ChatGPT**: set Worker secret `OPENAI_API_KEY`.
- **Google Gemini**: set Worker secret `GEMINI_API_KEY` (optional model override: `GEMINI_MODEL`, default `gemini-2.5-flash`).
- **Anthropic Claude**: set Worker secret `ANTHROPIC_API_KEY` (optional model override: `ANTHROPIC_MODEL`, default `claude-sonnet-4-20250514`).
- **AI Council**: requires `OPENAI_API_KEY` plus at least one of `GEMINI_API_KEY` or `ANTHROPIC_API_KEY`. The configured providers answer independently and OpenAI prepares a combined response.

Optional OpenAI model override: `OPENAI_MODEL` (default `gpt-4.1-mini`).

Add keys as Cloudflare Worker secrets, never in the Android app or GitHub source:
```sh
npx wrangler secret put OPENAI_API_KEY
npx wrangler secret put GEMINI_API_KEY
npx wrangler secret put ANTHROPIC_API_KEY
```

This repository includes `wrangler.toml`. From the repository root, install/use Wrangler and deploy with `npx wrangler deploy` after logging in with `npx wrangler login`. Add the secrets with `npx wrangler secret put OPENAI_API_KEY`, and the optional Gemini/Claude commands above, then deploy. In the app, set **Backend URL** to the Worker base URL. Provider calls use the same `POST /chat` endpoint.

Do not set the optional `APP_ACCESS_TOKEN` secret yet: the current Android client does not send an authorization token, so enabling that secret would make every app request fail with HTTP 401. The endpoint currently relies on provider-side keys plus Cloudflare rate limiting; configure rate limits before public distribution.

**Important:** AI API usage may incur charges. Configure provider billing limits and Cloudflare rate limiting before sharing the Worker publicly. The AI Council makes multiple API calls per request.


## Backend health check

After deploying the Worker, open `https://YOUR-WORKER.workers.dev/health` in a browser. It returns a safe status response showing whether each provider key is configured (`true`/`false`) without revealing any key. The app itself uses `POST /chat`.
