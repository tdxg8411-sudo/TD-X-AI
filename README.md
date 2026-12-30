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
