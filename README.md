# Riburom 2.0.0

Native Android keyboard for Russian and English typing.

## Typing
- Standard staggered Russian JCUKEN and English QWERTY geometry.
- Keys have a consistent height, clear hit areas, subtle press feedback and no per-letter keyboard rebuild.
- Shift, caps lock and sentence capitalization.
- Long-press Backspace starts repeat deletion and gradually accelerates while held.
- Double-space inserts a period.
- Swipe left or right on the spacebar to move the text cursor.
- The final key adapts to Search, Done, Send, Next and Go fields.
- Optional number row, disabled by default.
- System spell-check suggestions are shown when the Android spell-check service is available. Text is not sent to an external server for suggestions.

## Panels
- Emoji picker organized by category and recent emojis.
- Clipboard history with pin and delete actions.
- Symbols panel.
- Optional translation initiated only by an explicit tap.
- Material-style vector controls rather than emoji characters in the toolbar.

## Appearance
- Calm light and dark palettes, semi-transparent glass-style keys, thin highlights, and restrained ripple/scale animations.
- System window blur is used when supported by Android; translucent surfaces are the fallback.
- Existing app ID and launcher icon are preserved.

## Build and install
GitHub Actions builds the installable APK. The latest file is published under **Releases → Riburom 2.0.0**. The published file is named `Riburom.apk` and can be installed directly without extracting an archive.
Install the APK, open Riburom, tap **Включить Riburom**, enable it in Android input settings, then tap **Выбрать Riburom**.

Minimum Android version: 6.0 (API 23).

## Privacy
Clipboard history remains on-device and is not collected in secure password fields. Typed text and spell-check requests are handled by Android's configured local spell-check service; the keyboard does not upload typed text. Translation sends selected text or the current line to the HTTPS endpoint configured in settings only when the user explicitly taps the translation key. Do not send passwords, verification codes or other sensitive information to translation services.
