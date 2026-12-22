# Beats

An Android app that makes songs from a few words. Pick a genre, a voice and a mood, describe the song, and Beats asks [ACE Music](https://acemusic.ai) to compose it. Songs are saved on the phone, with a player, a waveform, and sharing.

![Beats logo](docs/logo.png)

## What Stage 1 does

- Songs with male or female singing, or instrumentals only
- Genres: Afrobeats, Amapiano, Gospel, Hip-hop, R&B, Trap, Drill, Afro-fusion, Highlife, Dancehall, Reggae, Pop, Soul, Lo-fi
- Mood, instruments, tempo, length and singing language
- Your own lyrics, or leave them empty and the AI writes them
- Player with waveform, seeking, and 10-second skips
- Library saved on the phone, with search, rename and delete
- Share the MP3, or save a copy to the phone's Music folder
- Dark theme (default), light theme, or match the phone

Coming in Stage 2: remake and extend songs, upload your own vocals, and separate vocals from music.

## Install

1. Open the **Releases** page of this repository and download the newest `.apk`.
2. Tap the file on your phone. If Android blocks it, allow installs from your browser or Files app, then tap **Install**.
3. If Google Play Protect warns about an unrecognised app, tap **Install anyway**. The app is not from the Play Store.
4. Get a free key at [acemusic.ai/api-key](https://acemusic.ai/api-key) and paste it into Beats when it asks.

Every build is signed with the same key, so a newer build installs over an older one.

## How it is built

- Kotlin and Jetpack Compose, Android 7 (API 24) and newer
- Room for the library, Media3 ExoPlayer for playback, OkHttp for the network
- The ACE Music key is stored with EncryptedSharedPreferences and is never part of the code
- GitHub Actions builds the APK on every push to `main` and publishes it as a release (`.github/workflows/build-apk.yml`)

There is no server of our own. The app talks directly to ACE Music using the key you enter.

## Privacy

The song description and lyrics are sent to ACE Music to make each song. The key and the finished songs stay on the phone.

## Known limits

- Not every phone and ACE Music account has been tested yet.
- ACE Music's free capacity is not guaranteed, so songs can fail when the service is busy.
- Before charging anyone for songs made with the app, read [ACE Music's terms](https://acemusic.ai/terms/).
- The signing key in `app/debug.keystore` is public on purpose, so builds are signed consistently. A private key is the right choice before publishing on the Play Store.
