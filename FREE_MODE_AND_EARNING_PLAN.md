# TDX AI — Zero-cost mode and earning plan

## Zero-spend rule

- Do not add paid API keys, paid subscriptions, paid hosting, or paid build services.
- The Android app uses its configured backend URL. The current Worker implementation calls Gemini through `GEMINI_API_KEY`; it does not need an OpenAI API key.
- Android's built-in TextToSpeech is used for speech output. Online ElevenLabs voice generation is disabled in the free Worker mode.
- Gemini's free quota and Cloudflare's free limits can change or run out. When that happens, chat may temporarily stop; never silently switch to a paid provider.

## Build and install

- The repository's GitHub Actions Android workflow builds a debug APK on pushes to `main`.
- Download the `TD-X-AI-APK` artifact from the successful Actions run. This is for direct testing/install, not Play Store publication.
- Play Store publication is not part of the zero-spend plan because a developer registration fee is normally required.

## Earning path with no upfront spend

1. Use TDX AI to draft original Hindi/Hinglish gaming scripts, titles, descriptions, and thumbnail concepts.
2. Publish original videos on the user's existing YouTube channel using free editing tools and the user's own footage/voice or permitted assets.
3. Build an audience and apply to YouTube monetization only after meeting the current eligibility requirements. Revenue is not guaranteed and may take time.
4. Do not promise automatic passive income. Do not buy views, subscribers, ads, API credits, or subscriptions.

## Safety and privacy

- Never commit API keys or tokens to this repository or an APK.
- Keep backend secrets in the hosting provider's secret store.
- Do not enable paid billing or paid services without the owner's explicit approval.
