<p align="center">
  <img src="fastlane/metadata/android/en-US/images/featureGraphic.png" alt="FFmpeg GUI" width="100%">
</p>

<p align="center">
  <b>The power of FFmpeg, in a Material 3 Expressive app.</b><br>
  Edit and convert video, audio and pictures on your phone, with a live preview of every change. Fully offline.
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-10%2B-3DDC84?logo=android&logoColor=white" alt="Android 10+">
  <img src="https://img.shields.io/badge/Kotlin-2.3-7F52FF?logo=kotlin&logoColor=white" alt="Kotlin 2.3">
  <img src="https://img.shields.io/badge/Jetpack%20Compose-Material%203%20Expressive-00897B" alt="Material 3 Expressive">
  <img src="https://img.shields.io/badge/Internet%20permission-none-00423C" alt="No internet permission">
  <img src="https://img.shields.io/badge/License-EUPL%20v1.2-blue" alt="EUPL v1.2">
</p>

<p align="center">
  <a href="https://ko-fi.com/marcomorosi"><img src="https://img.shields.io/badge/Ko--fi-Support%20the%20project-FF5E5B?logo=ko-fi&logoColor=white" alt="Support the project on Ko-fi"></a>
</p>

<p align="center">
  <a href="https://github.com/marcomorosi06/FFmpegGUI/releases"><img src="https://raw.githubusercontent.com/Kunzisoft/Github-badge/main/get-it-on-github.png" alt="Get it on GitHub" height="70"></a>
</p>

<p align="center">
  <a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.cuscus.ffmpeggui%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fmarcomorosi06%2FFFmpegGUI%22%2C%22author%22%3A%22marcomorosi06%22%2C%22name%22%3A%22FFmpeg%20GUI%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Afalse%7D%22%7D"><img src="docs/badges/obtainium-stable.svg" alt="Get it on Obtainium: stable releases" height="48"></a><a href="https://apps.obtainium.imranr.dev/redirect?r=obtainium://app/%7B%22id%22%3A%22com.cuscus.ffmpeggui%22%2C%22url%22%3A%22https%3A%2F%2Fgithub.com%2Fmarcomorosi06%2FFFmpegGUI%22%2C%22author%22%3A%22marcomorosi06%22%2C%22name%22%3A%22FFmpeg%20GUI%22%2C%22additionalSettings%22%3A%22%7B%5C%22includePrereleases%5C%22%3Atrue%7D%22%7D"><img src="docs/badges/obtainium-prerelease.svg" alt="Get it on Obtainium: also pre-releases" height="48"></a>
</p>

<p align="center">
  <sub>With <a href="https://github.com/ImranR98/Obtainium">Obtainium</a>, the first button follows stable releases only, the second one pre-releases too. There is no stable release yet: the first button will fetch it as soon as it is out.</sub><br>
  <sub>Android 10 or newer, 64-bit (arm64-v8a, x86_64).</sub>
</p>

<table>
  <tr>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/1_editor.png" alt="Video editor"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/2_transitions.png" alt="101 transitions"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/3_subtitles.png" alt="Subtitles from speech"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/4_cutout.png" alt="Subject cut-out"></td>
  </tr>
</table>

<details>
<summary>More screenshots</summary>

<table>
  <tr>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/5_adjust.png" alt="Photo adjustments"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/6_filters.png" alt="Filters"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/7_equalizer.png" alt="Equalizer"></td>
    <td><img src="fastlane/metadata/android/en-US/images/phoneScreenshots/8_command.png" alt="FFmpeg command studio"></td>
  </tr>
</table>

</details>

## Why FFmpeg GUI

- **Private.** No internet, storage, media, camera or microphone permission. No ads, trackers or account.
- **Live.** The preview shows every edit, with ports of the filters the export uses.
- **Open.** The FFmpeg command is always in view: edit it, or write your own.
- **Made for the phone.** Hardware encoding, background exports, layouts for phones, tablets and monitors.

## Features

| Editor | What it does |
|---|---|
| **Video** | Timeline, speed curves, 101 transitions, keyframes, texts, overlays, effects, chroma key, HDR |
| **Audio** | Waveform editor, ten-band equaliser, compressor, reverb, loudness levelling, tags and cover art |
| **Pictures** | Adjustments, filters, layers, shapes, crop and perspective, SVG and ASCII art editors, Ultra HDR |
| **GIF** | Its own editor, with colours and dithering shown as they will be |
| **Smart features** | Subtitles from speech, translation, dubbing, stems, subject cut-out, magic eraser, covered faces |

The smart features run on the phone. Except for face finding, which works at once, each needs a model: you download it once in the browser, and the app checks it before use.

**[All the features](docs/FEATURES.md)** | **[The AI models](docs/MODELS.md)**

<details>
<summary>Supported formats</summary>

| Kind | Formats |
|---|---|
| Video | MP4, MKV, WebM, AVI, GIF |
| Audio | MP3, M4A (AAC), OGG (Vorbis), OPUS, FLAC, WAV |
| Pictures | JPG, PNG, WEBP, AVIF, BMP, TIFF, SVG, ASCII art (TXT), ANSI art (ANS) |
| Anything else | Stream copy, or any FFmpeg command you write |

</details>

## Good to know

- **It is in alpha.** What protects you, and how to report a vulnerability: [SECURITY.md](SECURITY.md).
- **AI voices and erased pictures are marked** inside the file, as the EU AI Act asks. The marks are made to carry nothing about you, though nobody can prove that they carry none: [what they say, and what a file can tell about you](docs/AI_MARKS.md). Please do not remove them.

## Development transparency

AI tools were extensively used during development. System architecture, technical decisions, code review, and verification were handled by a human.

Don't trust AI-generated code? Verify it yourself or don't install it at all.

## Build

You need JDK 17 or newer, the Android SDK, `git` and `bash`.

```bash
git clone https://github.com/marcomorosi06/FFmpegGUI
cd FFmpegGUI
./scripts/fetch-sherpa-onnx.sh     # speech recognition AAR, if app/libs does not have it
./scripts/fetch-ffmpeg-kit-next.sh # the pinned FFmpeg runtime, checked by its SHA-256
./gradlew assembleDebug            # APK in app/build/outputs/apk/debug/
```

## Documentation

| Page | What is in it |
|---|---|
| [Features](docs/FEATURES.md) | Everything the app does, in detail |
| [AI models](docs/MODELS.md) | Who made each one, licence, source, hashes, training data |
| [AI marks](docs/AI_MARKS.md) | How files made with AI are marked, and how to check one |
| [Building and releasing](docs/BUILDING.md) | FFmpeg from source, troubleshooting, reproducible releases |
| [Architecture](docs/ARCHITECTURE.md) | Modules, data flow, "where do I change X" |
| [Credits](docs/CREDITS.md) | Libraries and versions, models, pictures, people |
| [Security](SECURITY.md) | What the app can reach, and private reports |

## Support the project

FFmpeg GUI is made by one person, in spare time, and will stay free and open source. If it is useful to you, you can buy me a coffee on [Ko-fi](https://ko-fi.com/marcomorosi): it keeps the project going.

<a href="https://www.star-history.com/#marcomorosi06/FFmpegGUI&Date">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/svg?repos=marcomorosi06/FFmpegGUI&type=Date&theme=dark&transparent=true">
    <img src="https://api.star-history.com/svg?repos=marcomorosi06/FFmpegGUI&type=Date&transparent=true" alt="Star history of FFmpeg GUI" width="100%">
  </picture>
</a>

## Credits

Built on [FFmpeg](https://ffmpeg.org), through [FFmpegKitNext](https://github.com/arthenica/ffmpeg-kit-next), with Jetpack Compose, Media3, sherpa-onnx, ONNX Runtime and AndroidSVG. Thanks to [CompulsiveRacoon](https://github.com/CompulsiveRacoon) and [steven-se](https://github.com/steven-se) for their ideas and code. Every library, model, font and picture, with its author and licence: **[full credits](docs/CREDITS.md)**.

## License

Copyright (c) 2026 Marco Morosi.

- **Source code:** [EUPL v1.2](LICENSE), equally valid in all the official languages of the EU.
- **APK:** [GNU GPL v3](https://www.gnu.org/licenses/gpl-3.0.html) as a whole, as Article 5 of the EUPL allows, because it contains FFmpeg with GPL libraries (x264, x265, Xvid, vid.stab) and eSpeak NG. [Details](docs/CREDITS.md#the-apk-and-its-licence).
- Each third-party component stays under its own licence.

FFmpeg GUI is provided "as is", without any warranty, to the extent permitted by law.
