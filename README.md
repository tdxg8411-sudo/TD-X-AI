# TD-X-AI

TD X AI – Your Personal AI Assistant for Android. Hindi voice assistant, smart AI chat, productivity tools, coding help and Android automation.

## Zero-cost mode

The current backend implementation uses the Gemini API through the Cloudflare Worker secret `GEMINI_API_KEY`. It does not require an OpenAI API key. The app uses Android's built-in text-to-speech in free mode; online ElevenLabs voice generation is disabled.

1. Deploy `backend/worker.js` as a Cloudflare Worker using the free tier where available.
2. In Worker secrets, configure `GEMINI_API_KEY` with a key whose free quota is available.
3. In TD X AI, open the menu, choose **Backend URL**, and enter the Worker base URL without `/chat`.

Free quotas and hosting limits can change or be exhausted. Chat may stop when a free quota is exhausted; this project must not silently switch to a paid API. Do not commit API keys to this repository or put them in the APK.

## Free APK build

GitHub Actions builds a debug APK when code is pushed to `main`. Open the repository's **Actions** tab, select the latest successful **Build TD X AI APK** run, and download the `TD-X-AI-APK` artifact.

Direct APK distribution is the zero-registration-cost testing route. Publishing on Google Play is not included because developer registration normally requires a fee.

## No-upfront-cost earning plan

Use TDX AI to help create original Hindi/Hinglish gaming scripts, titles, descriptions, and thumbnail concepts for original videos. Publish using free tools and footage/assets you have permission to use. YouTube monetization requires meeting YouTube's current eligibility requirements; earnings are not guaranteed and are not automatic.

See [FREE_MODE_AND_EARNING_PLAN.md](FREE_MODE_AND_EARNING_PLAN.md) for the operating rules.