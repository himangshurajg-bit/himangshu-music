# RajTune

> RajTune is an Android music-player fork maintained by Himangshu Raj Gogoi and distributed under GPL-3.0. It is based on an open-source project; its exact origin, required attribution and license notices are documented in [HIMANGSHU_FORK_NOTICES.md](HIMANGSHU_FORK_NOTICES.md) and [LICENSE](LICENSE). This fork is not affiliated with or endorsed by the upstream author.
> This fork omits the upstream Firebase configuration and hardcoded Last.fm credentials. Configure your own Firebase/Last.fm credentials locally if you want those integrations.
> RajTune fork maintainer: Himangshu Raj Gogoi. The About screen includes an in-app UPI support option; support payments are optional and are never processed by the app itself.

<div align="center">
  <img src="assets/banner.png" alt="RajTune Logo"/>

  <p><b>A modern Android music app with ad-free streaming, synced lyrics, offline playback, and an intuitive user experience.</b></p>
</div>

---

## Overview

RajTune delivers a seamless, premium listening experience by leveraging YouTube Music's vast library — without the ads. It adds powerful extras including offline downloads, real-time synchronized lyrics, and environment-aware music recognition.

> [!IMPORTANT]
> Updates are published on this repository’s [GitHub Releases](https://github.com/himangshurajg-bit/himangshu-music/releases) page; the app checks this fork for its releases.

---

## Table of Contents

- [Overview](#overview)
- [Screenshots](#screenshots)
- [Features](#features)
- [Custom Home-Screen Shortcut](#custom-home-screen-shortcut)
- [8D Stereo Audio](#8d-stereo-audio)
- [Himangshu Connect (Cross-Device Sync & Handoff)](#himangshu-connect-cross-device-sync--handoff)
- [320 kbps Audio Extension](#320-kbps-audio-extension)
- [Lossless Audio Extension](#lossless-audio-extension)
- [Installation & Setup](#installation--setup)
- [Support RajTune](#support-rajtune)
- [Contributors](#contributors)
- [Special Thanks](#special-thanks)

---

## Screenshots

<div align="left">
  <table style="margin: 0 auto; border-collapse: collapse;">
    <tr>
      <td align="center" style="padding: 15px; border: none;">
        <b>Home Screen</b><br><br>
        <img src="Screenshots/Home.png" alt="Home Screen" width="220" style="border-radius: 12px; box-shadow: 0 8px 16px rgba(0,0,0,0.2);"/>
      </td>
      <td align="center" style="padding: 15px; border: none;">
        <b>Material Player</b><br><br>
        <img src="Screenshots/Material%20you%20music%20page.png" alt="Material Player" width="220" style="border-radius: 12px; box-shadow: 0 8px 16px rgba(0,0,0,0.2);"/>
      </td>
      <td align="center" style="padding: 15px; border: none;">
        <b>Apple Style Player</b><br><br>
        <img src="Screenshots/Apple%20inspired%20music%20page.png" alt="Apple Style Player" width="220" style="border-radius: 12px; box-shadow: 0 8px 16px rgba(0,0,0,0.2);"/>
      </td>
    </tr>
    <tr>
      <td align="center" style="padding: 15px; border: none;">
        <b>Synchronized Lyrics</b><br><br>
        <img src="Screenshots/lyrics.png" alt="Synchronized Lyrics" width="220" style="border-radius: 12px; box-shadow: 0 8px 16px rgba(0,0,0,0.2);"/>
      </td>
      <td align="center" style="padding: 15px; border: none;">
        <b>Search & Explore</b><br><br>
        <img src="Screenshots/search%20page.png" alt="Search & Explore" width="220" style="border-radius: 12px; box-shadow: 0 8px 16px rgba(0,0,0,0.2);"/>
      </td>
      <td align="center" style="padding: 15px; border: none;">
        <b>Music Library</b><br><br>
        <img src="Screenshots/library.png" alt="Music Library" width="220" style="border-radius: 12px; box-shadow: 0 8px 16px rgba(0,0,0,0.2);"/>
      </td>
    </tr>
  </table>
</div>

---

## Features

### What's New

> **Music DNA (New!)** — Instantly uncover the backstory of any track. RajTune queries Genius for deep track annotations, and intelligently falls back to Wikipedia API extracts for regional or obscure tracks where crowd-sourced meanings are missing.

<br>

<details>
<summary><b>Streaming & Playback</b></summary>
<br>

- **Ad-Free** — Stream without any interruptions.
- **Lossless & Hi-Res Audio Streaming** — Stream uncompressed studio-quality FLAC/ALAC up to 24-bit/192kHz with the [lossless-extension](https://github.com/EchoMusicApp/lossless-extension).
- **High-Quality 320 kbps Streaming** — Stream crystal-clear 320 kbps audio with the [320kbs-extension](https://github.com/EchoMusicApp/320kbs-extension).
- **Data Saver Mode** — Reduce data consumption when streaming on cellular networks.
- **Seamless Playback** — Switch effortlessly between audio-only and video modes.
- **Background Playback** — Listen while using other apps or with the screen off.
- **8D Stereo Audio (experimental)** — Real-time stereo panning modes, width, bass lift, short ambience and delay controls with an exact bypass toggle. This is not HRTF or binaural audio.
- **Offline Mode** — Download tracks, albums, and playlists via a dedicated download manager.
- **Crossfade** — Smooth transitions between tracks.
- **Canvas Animations** — Visual animations while playing music.

</details>

<details>
<summary><b>Discovery & Song Recognition</b></summary>
<br>

- **Song Recognition** — Identify songs playing around you using advanced audio recognition.
- **Listening Insights** — An intelligent, on-device engine that analyzes your listening momentum and auto-injects perfectly aligned tracks into your queue.
- **Smart Recommendations** — Personalized suggestions based on your listening history.
- **Comprehensive Browsing** — Explore Charts, Podcasts, Moods, and Genres.

</details>

<details>
<summary><b>Lyrics</b></summary>
<br>

- **Multiple Lyric Animations** — Choose from various lyric display styles.
- **Word-by-Word Lyrics** — Precise per-word synchronization.
- **Lyrics+** — New lyrics provider for improved accuracy and coverage.
- **AI Translation** — Built-in Google Translate integration for lyrics in any language.

  For AI lyrics translation, select **API Route** in the AI settings, enter your [API key](https://www.api-route.com/api-keys), and choose a model available to that key. The preset uses `https://global.api-route.com/v1/chat/completions` with `claude-fable-5-1`; you can enter another exact model ID from the authenticated `/v1/models` catalog using the custom model option. Model availability depends on your key's group and permissions. See the [quickstart](https://www.api-route.com/docs/quickstart).

  To use [AI/ML API](https://aimlapi.com), select **AI/ML API** in the AI settings and enter your [API key](https://aimlapi.com/app/keys). The preset uses the OpenAI-compatible `https://api.aimlapi.com/v1/chat/completions` endpoint with `openai/gpt-4o-mini` and a few other chat models; any other chat model ID from `https://api.aimlapi.com/v1/models` can be entered with the custom model option. See the [docs](https://docs.aimlapi.com).

</details>

<details>
<summary><b>Integrations</b></summary>
<br>

- **Music Sharing via Odesli** — Share songs as Song.link for cross-platform listening.
- **Set as Ringtone** — Directly set any song as your device ringtone.

</details>

<details>
<summary><b>Smart Playback</b></summary>
<br>

- **Pause on Mute** — Auto-pause when your device is muted.
- **Resume on Bluetooth** — Playback resumes when headphones or earbuds reconnect.

</details>

<details>
<summary><b>Customization</b></summary>
<br>

- **UI Density Scale** — Adjust interface spacing to your preference.
- **High Refresh Rate Support** — Smoother UI and animations on supported displays.
- **Fluid UI & Animations** — Material 3 Emphasized easing and GPU-accelerated lyrics for a silky smooth, lag-free experience.
- **Hide Player Thumbnail** — Keep the player minimal without album art.
- **Crop Album Art** — Adjust album art display to fit your style.
- **Hide Video Songs** — Filter out video content from your feed.
- **Hide YouTube Shorts** — Keep Shorts out of your music browsing.
- **Custom home-screen shortcut** — Set a shortcut name and choose an image for a pinned home-screen shortcut. This does not rename the installed app or change its app-drawer identity; preset launcher-icon themes remain a separate option.

</details>

---

## Custom Home-Screen Shortcut

Open **Settings → Appearance → App name & icon**. Enter a shortcut name, choose an image to preview it, then tap **Add shortcut to home screen**. Android may ask you to confirm the pin request. The app accepts up to 40 characters; Android's shorter shortcut label is limited to 25 characters, so a launcher may display a shortened name. Images are center-cropped to a square and resized for the shortcut; a square image gives the best result.

This custom name and image apply only to the pinned home-screen shortcut. They do not change the installed app's name in the app drawer or system settings, its package identity, or its regular app icon. The separate preset launcher-icon choices can change the app icon. Pinning depends on launcher support, and each launcher controls how shortcuts are displayed.

---

## 8D Stereo Audio

Open **Settings → Player → 8D stereo audio** for the stereo motion modes and controls. The Media3 audio path applies equal-power left/right panning, beat/onset-reactive motion, and low/mid/high frequency-band positioning, alongside stereo width, bass enhancement, optional short ambience and echo, smoothed controls and peak limiting. Turning the feature off returns an unprocessed PCM path.

Frequency bands are not isolated instruments or vocals: mixed tracks overlap, so the app cannot promise that a voice or instrument comes from its own side. This is stereo panning, not HRTF, binaural or true 360-degree localization. Mono cannot be spatially panned, multichannel input uses Media3's fallback path, and detected headset type does not test its stereo response. USB bit-perfect/offload routing and physical audio devices still need testing. See the [8D audio engine notes](docs/8d-audio-engine.md) for architecture, limitations and repeatable checks.

## Himangshu Connect (Cross-Device Sync & Handoff)

**Himangshu Connect** links **Himangshu Music (Android)** with **[Echo Music Desktop](https://github.com/EchoMusicApp/Desktop)** over your local Wi-Fi network — with zero cloud servers.

### Key Capabilities
- **6-Digit Device Pairing**: Open **Settings → Himangshu Connect** (right below **Account**) and tap your Desktop to generate a 6-digit code (auto-refreshes every 60s), or initiate pairing from Desktop and enter the code in the Android popup.
- **Automatic Google Account Login**: Automatically signs Desktop into your YouTube Music Google account upon binding.
- **Bidirectional Local & Spotify Playlist Sync**: Keeps locally created playlists synced between Android and Desktop with zero overlap/duplicates, and syncs your connected Spotify playlists to Desktop's Library.
- **Podcast Progress Sync**: Merges episode timestamps and finished status across devices.
- **5-Minute Auto-Sync & Force Sync**: Automatically syncs every 5 minutes in the background, with a **Force Sync** button and timestamped sync history log showing what synced and when.
- **Seamless Playback Handoff & Remote Control**: Switch playback between **This Phone** and your paired Desktop from the player's audio output sheet or **Settings → Himangshu Connect**. Control play/pause, exact seek position, next/previous, volume, shuffle, and repeat from either device.

📖 **Full Guide**: See [docs/HIMANGSHU_CONNECT.md](./docs/HIMANGSHU_CONNECT.md) for step-by-step setup, pairing, sync details, and troubleshooting.

---

## 320 kbps Audio Extension

Want to experience crystal-clear, high-bitrate **320 kbps** audio in RajTune?

By default, YouTube Music delivers standard streaming quality. RajTune includes built-in support for third-party extension sources, allowing you to stream high-fidelity **320 kbps** audio directly within the app using the official 320 kbps extension!

Visit the official repository to get started:  
**[https://github.com/EchoMusicApp/320kbs-extension](https://github.com/EchoMusicApp/320kbs-extension)**

### How to Enable 320 kbps Audio:

1. **Visit the Extension Repository**:
   - Go to [EchoMusicApp/320kbs-extension](https://github.com/EchoMusicApp/320kbs-extension).
   - Follow the setup and deployment instructions in the repository to deploy or obtain your extension server endpoint.

2. **Add the Server in RajTune**:
   - Open the RajTune app on your Android device.
   - Tap your profile avatar in the top-right corner to open the **Account** sheet.
   - Tap **Extensions** to open the Extension Sources settings.
   - Scroll down to the **Add new** section and tap **Add Custom Server**.
   - Enter a name (such as `320kbps Audio`) and paste your server's endpoint URL.
   - Save the server.

3. **Set Playback Priority**:
   - In the **Extensions** menu, ensure **Prefer Extension Audio** is toggled **ON**.
   - With this enabled, RajTune will automatically search and stream high-bitrate 320 kbps audio from your extension before falling back to YouTube Music.
   - Enjoy studio-quality 320 kbps playback with real-time format and bitrate indicators on the now playing screen!

---

## Lossless Audio Extension

Want to experience studio-master **Lossless (FLAC / ALAC)** and **Hi-Res Audio** (up to 24-bit / 192 kHz) directly in RajTune?

RajTune features a dedicated lossless audio pipeline with bit-perfect DAC pass-through, real-time Bluetooth codec telemetry (LDAC, aptX HD), and live format badges (`FLAC`, `Hi-Res`, `Bit-Perfect`). By connecting the official **Lossless Extension**, you can stream uncompressed, bit-perfect music from lossless providers directly within the app!

Visit the official repository to get started:  
**[https://github.com/EchoMusicApp/lossless-extension](https://github.com/EchoMusicApp/lossless-extension)**

### How to Enable Lossless Audio:

1. **Visit the Extension Repository**:
   - Go to [EchoMusicApp/lossless-extension](https://github.com/EchoMusicApp/lossless-extension).
   - Follow the setup and deployment instructions to deploy your lossless provider instance (e.g., via Vercel, Railway, Docker, or self-hosted server) or obtain your custom lossless endpoint URL.

2. **Add the Lossless Server in RajTune**:
   - Open the RajTune app on your Android device.
   - Tap your profile avatar (or the **Settings** gear icon) to open the **Account / Settings** sheet.
   - Tap **Extensions** to open the Extension Sources screen.
   - Scroll down to the **Add new** section and tap **Add Custom Server**.
   - Enter your server configuration:
     - **Name**: e.g., `Lossless FLAC` or `Hi-Res Audio`
     - **Server URL**: Paste your deployed extension endpoint (e.g., `https://your-lossless-server.vercel.app`).
   - Tap **Done** to save the server.

3. **Configure Playback Priority & Audio Pipeline**:
   - In the **Extensions** menu, ensure **Prefer Extension Audio** is toggled **ON**.
   - When enabled, RajTune will prioritize searching and streaming uncompressed FLAC/ALAC audio from your lossless server before falling back to YouTube Music.
   - *(Optional — Audiophile Hardware)*:
     - **External USB DAC**: Connect a USB DAC via OTG to automatically activate RajTune's **Bit-Perfect Audio Pipeline**, bypassing Android's OS resampling engine (`Bit-Perfect • 24-bit / 192 kHz`).
     - **Hi-Res Bluetooth**: Connect headphones supporting LDAC, aptX HD, or LC3 to view real-time Bluetooth telemetry and the gold **Hi-Res** badge on the player.

4. **Verify Lossless Playback**:
   - Play any track and expand to the full player screen.
   - Look for the format badge (e.g., `FLAC 16-bit / 44.1kHz` or `FLAC 24-bit / 96kHz`) next to the playback controls confirming that you are streaming true lossless audio!

---

## Installation & Setup

### Android Installation

Download the latest signed APK from the [RajTune Releases](https://github.com/himangshurajg-bit/himangshu-music/releases/latest).

<details>
<summary><b>Building from Source</b></summary>
<br>

1. **Clone the Repository**

   ```bash
   git clone https://github.com/himangshurajg-bit/himangshu-music.git
   cd himangshu-music
   ```

2. **Configure Android SDK**
   Create a `local.properties` file:

   ```bash
   echo "sdk.dir=/path/to/your/android/sdk" > local.properties
   ```

   _(For detailed paths on Windows/macOS/Linux, refer to [SETUP.md](SETUP.md))_

3. **Firebase Configuration (Optional)**
   Firebase is required for analytics and crash reporting. See the instructions in [SETUP.md](SETUP.md#3-configure-firebase-optional) for adding your `google-services.json`.

4. **Build the Application**
   To build the Universal Debug variant:
   ```bash
   ./gradlew assembleUniversalGmsDebug
   ```

   _(For optimized ARM64 builds, release builds, or other options, refer to [SETUP.md](SETUP.md))_

</details>

---

## Support RajTune

The app offers an optional UPI support link in its About screen. The app does not process or initiate payments; any payment is reviewed and completed by the user in their own UPI app.

---

## Contributors

This fork is maintained by [Himangshu Raj Gogoi](https://himangshurajg-bit.github.io/personal-portfolio/) ([Telegram @Himangshurajg](https://t.me/Himangshurajg)) and retains required original-source credits and GPL-3.0 notices.

<!-- readme: contributors -start -->
<table>
<tr><td align="center"><a href="https://github.com/himangshurajg-bit"><img src="https://avatars.githubusercontent.com/u/251873442?v=4" alt="himangshurajg-bit" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/iad1tya"><img src="https://avatars.githubusercontent.com/u/147871321?v=4" alt="iad1tya" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/kqtff"><img src="https://avatars.githubusercontent.com/u/261845251?v=4" alt="kqtff" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/gerry02"><img src="https://avatars.githubusercontent.com/u/33490327?v=4" alt="gerry02" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/pranav6004"><img src="https://avatars.githubusercontent.com/u/156088278?v=4" alt="pranav6004" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/Sabari-Vasan-SM"><img src="https://avatars.githubusercontent.com/u/144119741?v=4" alt="Sabari-Vasan-SM" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/pranjal292"><img src="https://avatars.githubusercontent.com/u/239798142?v=4" alt="pranjal292" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/Mickael81"><img src="https://avatars.githubusercontent.com/u/184148670?v=4" alt="Mickael81" width="60" height="60" /></a></td></tr>
<tr><td align="center"><a href="https://github.com/paarthjawalkar"><img src="https://avatars.githubusercontent.com/u/334091017?v=4" alt="paarthjawalkar" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/atomCall"><img src="https://avatars.githubusercontent.com/u/342268731?v=4" alt="atomCall" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/onlyarnav"><img src="https://avatars.githubusercontent.com/u/180920771?v=4" alt="onlyarnav" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/InlitX"><img src="https://avatars.githubusercontent.com/u/193412982?v=4" alt="InlitX" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/marimuthusanthosh"><img src="https://avatars.githubusercontent.com/u/108514105?v=4" alt="marimuthusanthosh" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/sivaprasanth2221"><img src="https://avatars.githubusercontent.com/u/144767115?v=4" alt="sivaprasanth2221" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/sriharinishri"><img src="https://avatars.githubusercontent.com/u/113239165?v=4" alt="sriharinishri" width="60" height="60" /></a></td><td align="center"><a href="https://github.com/Lookoff-AIMLAPI"><img src="https://avatars.githubusercontent.com/u/227839683?v=4" alt="Lookoff-AIMLAPI" width="60" height="60" /></a></td></tr>
<tr><td align="center"><a href="https://github.com/nmnhut0208"><img src="https://avatars.githubusercontent.com/u/44889037?v=4" alt="nmnhut0208" width="60" height="60" /></a></td></tr>
</table>
<!-- readme: contributors -end -->


---

## Special Thanks

RajTune stands on the shoulders of several excellent open-source projects. Sincere thanks to:

| Project                                                                                                                   | Description                                         |
| :------------------------------------------------------------------------------------------------------------------------ | :-------------------------------------------------- |
| **[Echo Music](https://github.com/EchoMusicApp/Echo-Music)** | Upstream base for RajTune — features, playback and fixes ported from Echo Music are credited here; RajTune keeps its own identity, custom icons and OTA updater |
| **[Metrolist](https://github.com/MetrolistGroup/Metrolist)** & **[Vivi Music](https://github.com/vivizzz007/vivi-music)** | Foundational inspiration and architecture reference |
| **[ArchiveTune](https://github.com/koiverse/ArchiveTune)**                                                                | Material You UI inspiration                         |
| **[Better Lyrics](https://better-lyrics.boidu.dev/)**                                                                     | Lyrics enhancement and synchronization              |
| **[SimpMusic](https://github.com/maxrave-dev/SimpMusic)**                                                                 | Lyrics implementation reference                     |
| **[Music Recognizer](https://github.com/aleksey-saenko/MusicRecognizer)**                                                 | Audio recognition (Song Recognition)                       |
| **[BravePipe](https://github.com/bravepipeproject/BravePipe)**                                                            | Decryption handling and backup playback engine      |

---

## Legal Disclaimer & Terms of Use

### 1. 100% Free, Open-Source & Strictly Non-Commercial

RajTune is a fully open-source project (FOSS) created purely for educational purposes and personal use. We do not sell this application, nor do we monetize it in any way. There are no advertisements, no premium features, no subscriptions, and no hidden fees within the app. This project has absolutely no commercial value or financial intent.

### 2. A Custom Browser with Content Filtering

RajTune acts strictly as a specialized, third-party web browser and client. It simply parses the publicly available website content and APIs of YouTube and YouTube Music, rendering them in a custom user interface. The ad-free experience it provides is fundamentally no different from using a standard web browser (like Chrome, Firefox, or Brave) equipped with a common ad-blocking extension (such as uBlock Origin).

### 3. Support Content Creators

We deeply respect the hard work of artists, musicians, and content creators. We strongly encourage all users to subscribe to [YouTube Premium](https://www.youtube.com/premium). Purchasing a Premium subscription is the best way to financially support the creators you listen to and ensure the continued growth of the platform. RajTune is built as a proof-of-concept for developers and enthusiasts, not to harm creators' revenues.

### 4. No Hosting of Copyrighted Material

We do not host, upload, distribute, or store any audio, video, or copyrighted media files on our own servers. All content accessed through this application is stored entirely on Google's/YouTube's servers and remains the property of their respective copyright owners. The app merely acts as a conduit to stream publicly accessible links.

### 5. User Responsibility & Legal Contact

The software is provided "AS IS", without warranty of any kind. The developers of RajTune do not encourage or condone piracy. Users are solely responsible for ensuring their usage of this app complies with their local copyright laws and the Terms of Service of the platforms they access.

Because this app does not host media files, it cannot process DMCA takedown requests for audio or video content. For concerns about this fork’s source code, use the repository’s [GitHub contact page](https://github.com/himangshurajg-bit/himangshu-music).

---

<div align="center">
  <p>Licensed under <a href="LICENSE">GPL-3.0</a></p>
</div>
