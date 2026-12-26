# Credits

Everything FFmpeg GUI is built on, and who made it. Each component stays under its own licence.

## FFmpeg

- [FFmpeg](https://ffmpeg.org) (LGPL 2.1+ / GPL 2+), through [FFmpegKitNext](https://github.com/arthenica/ffmpeg-kit-next) (GPL 3.0 with the GPL libraries), built with:
  - [x264](https://www.videolan.org/developers/x264.html), [x265](https://www.x265.org), [Xvid](https://www.xvid.com) and [vid.stab](https://github.com/georgmartius/vid.stab) (GPL 2+)
  - [LAME](https://lame.sourceforge.io), [FriBidi](https://github.com/fribidi/fribidi) and libiconv (LGPL)
  - libass, dav1d, FreeType, HarfBuzz, Fontconfig, Opus, Vorbis, Ogg, zimg, Expat, libpng and cpu_features (permissive licences)

## Libraries

- [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx) (Apache 2.0, with [eSpeak NG](https://github.com/espeak-ng/espeak-ng), GPL 3.0 or later, inside it; repacked as described in `app/src/main/assets/licenses/ffmpeg-gui/NOTICE.txt`) and [ONNX Runtime](https://onnxruntime.ai) (MIT)
- [Jetpack Compose](https://developer.android.com/compose), [AndroidX](https://developer.android.com/jetpack/androidx) and [Media3](https://developer.android.com/media/media3) (Apache 2.0)
- [AndroidSVG](https://github.com/BigBadaboom/androidsvg) by Cave Rock Software (Apache 2.0)
- [Okio](https://github.com/square/okio) by Square and [kotlinx.serialization](https://github.com/Kotlin/kotlinx.serialization) by JetBrains (Apache 2.0), used by AndroidX

Versions:

| Library | Version | Purpose |
|---|---|---|
| FFmpegKitNext (built from source) | 9.0.2 | FFmpeg engine (FFmpeg 9.0.3) |
| Jetpack Compose + Material 3 | BOM 2026.09.00 (Compose 1.12.1), Material 3 1.5.0 | UI |
| Navigation Compose | 2.9.8 | Screen navigation |
| Media3 ExoPlayer | 1.10.1 | Media preview |
| AndroidX Core Splashscreen | 1.2.0 | Splash screen |
| sherpa-onnx (with ONNX Runtime) | 1.13.8 | Speech recognition (release AAR in `app/libs`) |
| ONNX Runtime (Java API) | 1.28.0 | Subject cut-out |
| AndroidSVG | 1.4 | Opening SVG files, drawing parts of SVGs in the SVG editor |

## AI models

- [Parakeet TDT 0.6B v3](https://huggingface.co/nvidia/parakeet-tdt-0.6b-v3) by NVIDIA (CC BY 4.0), as converted to int8 ONNX by [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx), served unchanged from this project's [releases](https://github.com/marcomorosi06/FFmpegGUI/releases/tag/parakeet-onnx-1) with its licence and notice, downloaded by the user; its token list ships with the app. Its SmoothQuant build (by pantinor) was offered before; the app now deletes it from the phone
- [IS-Net](https://github.com/xuebinqin/DIS) and [U2-Net](https://github.com/xuebinqin/U-2-Net) by Xuebin Qin et al. (Apache 2.0), as converted by [rembg](https://github.com/danielgatis/rembg) (MIT)
- [BiRefNet](https://github.com/ZhengPeng7/BiRefNet) by Zheng Peng et al. (MIT), its lite general-use weights, converted to ONNX by this project (`scripts/export-birefnet.py`) and served from its [releases](https://github.com/marcomorosi06/FFmpegGUI/releases/tag/birefnet-lite-onnx-1) with its licence and notice, downloaded by the user
- [EdgeTAM](https://github.com/facebookresearch/EdgeTAM) by Meta (Apache 2.0), a [Segment Anything 2](https://github.com/facebookresearch/sam2) for phones, converted to ONNX by this project (`scripts/export-edgetam.py`; what changed is in its NOTICE) and served from its [releases](https://github.com/marcomorosi06/FFmpegGUI/releases/tag/edgetam-onnx-1), downloaded by the user
- [Opus-MT](https://github.com/Helsinki-NLP/Opus-MT) by the University of Helsinki (CC BY 4.0), as converted to ONNX by [Xenova](https://huggingface.co/Xenova), downloaded by the user
- [Bandit v2](https://github.com/kwatcharasupat/bandit-v2) by Karn N. Watcharasupat, Chih-Wei Wu and Iroro Orife (weights [CC BY-SA 4.0](https://zenodo.org/records/12701995), code Apache 2.0), its multilingual weights, converted to ONNX by this project (`scripts/export-bandit.py`; the attribution and the changes are in its NOTICE, the ONNX file is under CC BY-SA 4.0 too) and served from its [releases](https://github.com/marcomorosi06/FFmpegGUI/releases/tag/bandit-onnx-2), also in int8 (`scripts/export-bandit-int8.py`, [its release](https://github.com/marcomorosi06/FFmpegGUI/releases/tag/bandit-int8-onnx-1), the default), downloaded by the user; its spectrogram and masks are computed in the app's own Kotlin
- [Spleeter](https://github.com/deezer/spleeter) by Deezer (MIT), its five-stem model, converted to ONNX by this project (`scripts/export-spleeter.py`) and served from its [releases](https://github.com/marcomorosi06/FFmpegGUI/releases/tag/spleeter-onnx-1), downloaded by the user. Its two-stem model (as [sherpa-onnx](https://k2-fsa.github.io/sherpa/onnx/source-separation/models.html) converted it) set voices apart before; the app now deletes it from the phone
- [Kokoro-82M](https://huggingface.co/hexgrad/Kokoro-82M) by hexgrad (Apache 2.0), in the multi-language build of [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models), with [eSpeak NG](https://github.com/espeak-ng/espeak-ng)'s data (GPL 3.0), downloaded by the user
- [Piper](https://github.com/rhasspy/piper) voices (the format: MIT; each voice under its own licence, see its card), as published on [Hugging Face](https://huggingface.co/rhasspy/piper-voices) or packed by [sherpa-onnx](https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models), downloaded by the user
- [MI-GAN](https://github.com/Picsart-AI-Research/MI-GAN) by Picsart AI Research (MIT) and [LaMa](https://github.com/advimman/lama) by Samsung AI Center (Apache 2.0, ONNX by [Carve](https://huggingface.co/Carve/LaMa-ONNX)), downloaded by the user
- [YuNet](https://github.com/opencv/opencv_zoo/tree/main/models/face_detection_yunet) by Wei Wu, Hanyang Peng and Shiqi Yu (MIT), from OpenCV Zoo, unchanged: finds the faces to cover in photos and videos, and the eyes to light in videos, inside the app
- [MediaPipe Face Mesh](https://github.com/google-ai-edge/mediapipe) by Google (Apache 2.0), converted to ONNX by this project (`scripts/export-facemesh.py`), its weights unchanged: tells how a head is turned, for the light from the eyes, inside the app
- [AudioSeal](https://github.com/facebookresearch/audioseal) by Meta (MIT, the weights included), converted to ONNX by this project (`scripts/export-ai-markers.py`), and [TrustMark](https://github.com/adobe/trustmark) by Adobe (MIT, the model files included; T. Bui, S. Agarwal, J. Collomosse, ICCV 2025), Adobe's ONNX files unchanged ([redistribution confirmed](https://github.com/adobe/trustmark/issues/48)): the AI marks, served from this repository's [releases](https://github.com/marcomorosi06/FFmpegGUI/releases/tag/ai-markers-1) with their licences and NOTICE, downloaded by the user

**The AI models** are recorded one by one in [docs/MODELS.md](MODELS.md): who made each, its licence, where its files come from, the SHA-256 the app checks them against and what it was trained on, and how the licences of the models this project converts and serves itself are kept. `scripts/check-model-pins.py` checks, before every release, that the app, the record and the licences agree. It is a record, not legal advice.

## People and ideas

- [CompulsiveRacoon](https://github.com/CompulsiveRacoon), whose mockups and ideas shaped the simple shapes option ([#44](https://github.com/marcomorosi06/FFmpegGUI/issues/44)) and the video editor's steady layout and tool shelf ([#46](https://github.com/marcomorosi06/FFmpegGUI/issues/46))
- [steven-se](https://github.com/steven-se), who made the timeline read the waveforms of long recordings whole, the part on screen first ([#60](https://github.com/marcomorosi06/FFmpegGUI/pull/60))
- [anti-vocale](https://github.com/RisorseArtificiali/anti-vocale) (Apache 2.0), where the idea of on-device transcription and the way to run the model come from

## Font, vocabulary and pictures

- [Google Sans Flex](https://fonts.google.com/specimen/Google+Sans+Flex) (SIL Open Font License), in the app and, as outlines, in the README's Obtainium buttons
- Two identifiers of IPTC's [Digital Source Type](https://cv.iptc.org/newscodes/digitalsourcetype/) vocabulary (CC BY 4.0), in the AI marks of exported files
- The [Obtainium](https://github.com/ImranR98/Obtainium) logo by ImranR98 (GPL 3.0), recoloured, in the README's first Obtainium button only ([its licence](badges/LICENSE-obtainium-logo.txt))
- The photos inside the store screenshots, from [Pexels](https://www.pexels.com/license/) (free to use, no attribution required): [mountain at dawn](https://www.pexels.com/photo/snow-covered-ground-near-rocky-mountain-5970328/), [ocean wave](https://www.pexels.com/photo/ocean-waves-9229099/), [hot air balloon](https://www.pexels.com/photo/multi-colored-hot-air-balloons-2563699/), [spaghetti](https://www.pexels.com/photo/food-hand-texture-pasta-4057738/), [puppy](https://www.pexels.com/photo/adorable-puppy-running-through-autumn-leaves-34928384/), [Victoria Street](https://www.pexels.com/it-it/foto/la-pittoresca-victoria-street-di-edimburgo-in-scozia-39767336/), [gerbera](https://www.pexels.com/photo/elegant-woman-with-pink-gerbera-flower-39296598/); not part of the app ([credits](../fastlane/metadata/android/en-US/images/CREDITS.txt))

## The project's own work

The splash screen comes from [WiFi Audio Streaming for Android](https://github.com/marcomorosi06/WiFiAudioStreaming-Android), and the audio editor's spectrum from [WiFi Audio Streaming for desktop](https://github.com/marcomorosi06/WiFiAudioStreaming-Desktop), both by the same author and under the same licence (EUPL 1.2).

The video effects are made by the project's own `scripts/generate-effects.py` (the punches' 3D fist and the sound of its blow by `scripts/punch3d.py`, the math formulas by `scripts/math_effect.py` with its own stroke font, the TV break's test card and tune by `scripts/tv_break.py`) and are part of FFmpeg GUI, under its licence.

## The APK and its licence

The APK also contains FFmpeg built with GPL libraries (x264, x265, Xvid, vid.stab), eSpeak NG (GPL 3.0 or later, inside sherpa-onnx's `libsherpa-onnx-jni.so`) and other third-party components (listed above). As allowed by Article 5 of the EUPL (compatibility clause), the APK as a whole is distributed under the [GNU GPL v3](https://www.gnu.org/licenses/gpl-3.0.html). Each third-party component stays under its own licence.
