# Riburom

Native Android keyboard with a Material You-inspired interface.

## Included
- Russian and English layouts.
- Six accent colors, dark theme and adjustable key height.
- Local clipboard history (up to 20 text entries).
- Emoji and symbol panels.
- Optional LibreTranslate-compatible translation, started only by tapping the translate key.
- Optional haptic feedback.

## Build
GitHub Actions builds a debug APK on every push to \`main\`. Download it from **Actions → Android APK → Artifacts**.

For a local build run \`gradle assembleDebug\` in the project directory.

## Install
Install the APK, open Riburom, tap **Включить Riburom**, enable it in Android input settings, then tap **Выбрать Riburom**.

Minimum Android version: 6.0 (API 23).

## Privacy
Clipboard history remains on-device and can be cleared in settings. The keyboard does not upload typed text. Translation sends only selected text or the current line to the HTTPS endpoint configured in settings, when the user explicitly taps the translation key. Do not send passwords, verification codes or other sensitive information to translation services.
