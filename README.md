# SM-Board

**SM-Board** is an Android keyboard built for Myanmar users — Burmese (မြန်မာ), English (US), and Myanglish in one keyboard, with an iOS-style look and voice typing that works offline.

[<img src="https://user-images.githubusercontent.com/663460/26973090-f8fdc986-4d14-11e7-995a-e7c5e79ed925.png" alt="Get APK from GitHub" height="80">](https://github.com/KoSalai-eighteen/SM-Board/releases/latest)

## Features

- **Burmese typing** — Gboard-style 3-row / 4-row Myanmar layouts with proper visual-order handling, medial sorting, and double-tap alternates
- **Myanglish** — type Burmese in Latin letters and convert with space; slang dictionary, user learning, and next-word prediction
- **English (US)** — suggestions, autocorrect, and gesture (swipe) typing for English, Myanglish, and Myanmar
- **Offline voice typing** — speak Burmese, get text on-device; segments appear while you talk
- **Clean up text** — Basic (instant rules: punctuation, numbers, English loanwords) or Smart (on-device Gemma) cleanup, with Undo
- **Optional Gemini voice** — bring your own API key for cloud transcription when you want extra accuracy
- **Translate** — Myanmar ↔ English / Thai / Chinese / Korean / Japanese and Myanglish → Burmese / English from the keyboard
- **iOS-style themes** — Liquid Glass / iOS 27 light & dark, glass suggestion pill, balloon key preview, Inter font
- Emoji search (English + Burmese), clipboard history with pinning, one-handed mode, split keyboard, number pad

## Privacy

Typing, suggestions, gesture typing, and offline voice all run **on your device** — no account, no tracking.

Optional cloud features only send text/audio when you explicitly use them, and are labeled in the app:

- **Fast Translate** sends the text you translate to a translation service.
- **Gemini** (voice/translate) sends audio/text to Google using **your own API key**, only in Gemini mode.

If you never enable those, nothing you type leaves your phone.

## Building

SM-Board is built with **GitHub Actions**: run the **Build Release APK (SM-Board)** workflow from the Actions tab and download the APK artifact. Local builds need JDK 17+ and the Android SDK (`./gradlew assembleRelease`).

## Credits & License

SM-Board is a fork of [HeliBoard](https://github.com/HeliBorg/HeliBoard) (itself based on AOSP / OpenBoard), with a Myanmar/Myanglish layer added on top. Thanks to the HeliBoard and OpenBoard contributors.

Licensed under GPL-3.0 (see [LICENSE](LICENSE)); some files are Apache-2.0 or CC-BY-SA-4.0 as noted in their headers. Inter font is under the SIL Open Font License ([LICENSE-Inter-OFL.txt](LICENSE-Inter-OFL.txt)).
