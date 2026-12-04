# Riburom

Riburom is a native Android keyboard with Russian and English layouts.

## Keyboard
- Familiar staggered QWERTY/JCUKEN layout with consistent key sizing.
- Calm light and dark themes with translucent glass-like key surfaces.
- Optional number row (off by default).
- Spacebar swipe moves the text cursor.
- Shift, caps lock, sentence capitalization, double-space period and long-press word deletion.
- Emoji, symbols and local clipboard panels.
- Context-aware Enter key for Search, Done, Send, Next and Go fields.
- Optional haptic feedback and optional user-triggered translation.

## Build
GitHub Actions builds the installable APK on every push to `main`.
The latest installable file is published under **Releases → Riburom 1.2.0**.

## Install
Install the APK, open Riburom, tap **Включить Riburom**, enable it in Android input settings, then tap **Выбрать Riburom**.

Minimum Android version: 6.0 (API 23).

## Privacy
Clipboard history remains on-device and is kept only while the keyboard is active; it is not collected in secure password fields. Typed text is not uploaded. Translation sends selected text or the current line to the HTTPS endpoint configured in settings only when the user explicitly taps the translation key. Do not send passwords, verification codes or other sensitive information to translation services.

## Version 1.2.0

The Russian and English letter rows now use a standard staggered layout with consistent letter-key sizing. The number row is optional and disabled by default. The spacebar supports horizontal cursor movement. The previous app ID and launcher icon are preserved.
