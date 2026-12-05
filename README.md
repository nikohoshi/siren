<p align="center">
  <img src="assets/siren/banner.svg" alt="SIREN" width="100%">
</p>

<p align="center">
  <b>Music that feels like spinning a record. Dark, calm, yours.</b>
</p>

<p align="center">
  <a href="https://nikohoshi.com/siren"><img src="https://img.shields.io/badge/Download-APK-C1121F?style=for-the-badge" alt="Download APK"></a>
  <a href="https://nikohoshi.com/siren/#builds"><img src="https://img.shields.io/badge/Build%20log-2.1.0-C1121F?style=for-the-badge" alt="Build log"></a>
  <a href="https://github.com/nikohoshi/siren/releases"><img src="https://img.shields.io/badge/Releases-GitHub-0A0A0A?style=for-the-badge" alt="Releases"></a>
  <a href="LICENSE"><img src="https://img.shields.io/badge/License-GPL--3.0-0A0A0A?style=for-the-badge" alt="GPL-3.0"></a>
  <img src="https://img.shields.io/badge/Android-7.0%2B-0A0A0A?style=for-the-badge" alt="Android 7.0+">
</p>

A music app for Android with a click-wheel **Deck**, a draggable **Library Explore** grid, playlist import from many platforms and a glass mini player.

<p align="center">
  <img src="assets/siren/screen-deck.jpg" alt="Click-wheel Deck player" width="38%">
  <img src="assets/siren/screen-explore.jpg" alt="Library Explore grid" width="38%">
</p>

## Features

- **Deck:** a tall glass panel with the album art on a recessed screen. Turn the click wheel to browse, hold then turn to scrub, drag the top knob for volume, and open lyrics from the corner. Shuffle, queue and repeat stay under your thumb.
- **Home:** mixtapes, the yearly Wrapped card and a speed dial to the songs you play most.
- **Library Explore:** Songs and Playlists; switch the diamond grid on and drag it in any direction.
- **Playlist import:** bring playlists from Spotify, Apple Music, Deezer, Tidal, Amazon Music or a file
- **Glass mini player** that floats above every screen
- **In-app updates:** Siren checks its GitHub Releases and offers the new APK

Website, build log and download: **https://nikohoshi.com/siren** · **Releases:** https://github.com/nikohoshi/siren/releases

## About this project

SIREN is a modified version of [Metrolist](https://github.com/MetrolistGroup/Metrolist), changed by Nikohoshi in 2026.
It is free software under the **GNU General Public License v3.0**: see [LICENSE](LICENSE).

What changed from Metrolist:

- New UI (v2): click-wheel Deck with a glass bezel, Library Explore grid, glass mini player, new Home and Library screens
- New name, icon, wordmark and package id (`com.nikohoshi.siren`)
- In-app updates check Siren's GitHub Releases; the Metrolist update feed is not used
- The original Metrolist README is kept as [README-metrolist.md](README-metrolist.md)

Thanks to the Metrolist contributors, whose work this is built on.

This project was built with the help of [Claude](https://claude.ai) (Anthropic).

## Privacy and third-party services

SIREN has no analytics, ads or crash reporting, and Nikohoshi runs no server that receives your data. See the [privacy page](https://nikohoshi.com/siren/privacy).

Three Metrolist features that depend on other people's services are **switched off** in SIREN: Discord integration (it used Metrolist's Discord application), Listen Together (it used a community server) and crash reporting (it sent reports to Metrolist's Sentry project). The code is still here; the switches are in `SirenFeatures.kt`.

## Disclaimer

SIREN is an independent project. It is not affiliated with or endorsed by YouTube, Google, Spotify, Apple Music, Deezer, Tidal or Amazon Music; their names are trademarks of their owners.

Using SIREN to access YouTube Music may violate YouTube's Terms of Service. You use it at your own risk, and the contributors are not liable for any consequences to your account.

## Fonts

The app bundles **Nikohoshi Daily** (Copyright 2026 Nikohoshi), a modified version of Chakra Petch and Quantico. It is licensed under the SIL Open Font License 1.1: see [OFL.txt](shared/src/commonMain/composeResources/font/OFL.txt).

## Build

Requires JDK 25 and the Android SDK (compile SDK 37).

```
./gradlew :androidApp:assembleRelease
```

Optional keys go in `local.properties` or environment variables, never in the repo: `LASTFM_API_KEY`, `LASTFM_SECRET`. For a signed build set `KEYSTORE_PATH`, `KEYSTORE_PASSWORD`, `KEY_ALIAS` and `KEY_PASSWORD`.
