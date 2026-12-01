# Beats

A beat maker for Android that works offline.

- Style patterns: Afrobeats, Amapiano, Hip-hop, Drill, R&B, Pop, Gospel, Highlife, Reggae, Dancehall, plus your own
- 2-bar step sequencer and tap pads
- Load your own sounds and samples, trim them and change pitch
- Record your voice over a beat
- Save songs (WAV) to the phone's Music/Beats folder and share them

AI song generation is planned for a later stage.

## Get the APK

1. Open the **Actions** tab.
2. Open the newest **Build APK** run that has a green tick.
3. Under **Artifacts**, download **Beats-APK** and unzip it.
   (**Beats-APK-temporary-key** means the signing secrets are not set yet.)
4. Send `Beats.apk` to the phone and install it (allow "install unknown apps" when asked).

Needs Android 7.0 or newer.

## Signing key

Add these under **Settings > Secrets and variables > Actions**: `SIGNING_KEY_BASE64` and `SIGNING_PASSWORD`.
Keep a private backup of both. Never commit them. Without the same key, an update cannot install over the old app.
