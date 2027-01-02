# Third-Party Notices

`echo-muse` is licensed under the [MIT License](LICENSE).
`echo-muse` links third-party open-source components via Gradle (including [`nuitsjp/muse-gadget-android`](https://github.com/nuitsjp/muse-gadget-android) AARs that bundle `arm64-v8a` and `armeabi-v7a` native binaries `libmuse_opus.so` and `libmuse_wakeword.so`, and [`nuitsjp/echo-muse-custom-wake`](https://github.com/nuitsjp/echo-muse-custom-wake) which bundles `libcustom_wake_trainer.so`, `silero_vad_16k_op15.onnx`, and `negatives.bin`) governed by the licenses below.

---

## 1. `nuitsjp/muse-gadget-android`

- **Repository**: <https://github.com/nuitsjp/muse-gadget-android> (`com.github.nuitsjp.muse-gadget-android:media-rtc`, `wakeword`, and transitive `core`)
- **Used for**: Muse Gadget BLE pairing, Noise XX / Device API / Link protocol, Realtime voice & RTC video call, `sound.play` playback, `libmuse_opus.so`, and `libmuse_wakeword.so` (`arm64-v8a` and `armeabi-v7a`, bundling the Japanese and English `hey_muse_ja_en.pte` wake-word model and its training data credits in `assets/muse-gadget-android/wakeword/ATTRIBUTION.md`)
- **License**: MIT License

---

## 2. Meta `muse-gadget-sdk`

- **Repository**: <https://github.com/meta/muse-gadget-sdk>
- **Used in** (via `com.github.nuitsjp.muse-gadget-android`):
  - `libmuse_wakeword.so` (`muse_wakeword` C/C++ runner and resampler)
  - Protocol interoperability implementation in `muse-gadget-android` (`core` and `media-rtc`)
- **License**: Apache License 2.0

```text
Copyright (c) Meta Platforms, Inc. and affiliates.

Licensed under the Apache License, Version 2.0 (the "License");
you may not use this file except in compliance with the License.
You may obtain a copy of the License at

    http://www.apache.org/licenses/LICENSE-2.0

Unless required by applicable law or agreed to in writing, software
distributed under the License is distributed on an "AS IS" BASIS,
WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
See the License for the specific language governing permissions and
limitations under the License.
```

---

## 3. Xiph.Org `libopus` (1.5.2)

- **Repository**: <https://opus-codec.org/> (`https://downloads.xiph.org/releases/opus/opus-1.5.2.tar.gz`)
- **Used in**: `libmuse_opus.so` (bundled in `com.github.nuitsjp.muse-gadget-android:media-rtc`)
- **License**: BSD 3-Clause License

```text
Copyright 2001-2023 Xiph.Org, Skype Limited, Octasic,
                    Jean-Marc Valin, Timothy B. Terriberry,
                    CSIRO, Gregory Maxwell, Mark Borgerding,
                    Erik de Castro Lopo, Mozilla, Amazon

Redistribution and use in source and binary forms, with or without
modification, are permitted provided that the following conditions
are met:

- Redistributions of source code must retain the above copyright
notice, this list of conditions and the following disclaimer.

- Redistributions in binary form must reproduce the above copyright
notice, this list of conditions and the following disclaimer in the
documentation and/or other materials provided with the distribution.

- Neither the name of Internet Society, IETF or IETF Trust, nor the
names of specific contributors, may be used to endorse or promote
products derived from this software without specific prior written
permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS
``AS IS'' AND ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT
LIMITED TO, THE IMPLIED WARRANTIES OF MERCHANTABILITY AND FITNESS FOR
A PARTICULAR PURPOSE ARE DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT OWNER
OR CONTRIBUTORS BE LIABLE FOR ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL,
EXEMPLARY, OR CONSEQUENTIAL DAMAGES (INCLUDING, BUT NOT LIMITED TO,
PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES; LOSS OF USE, DATA, OR
PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON ANY THEORY OF
LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT (INCLUDING
NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.

Opus is subject to the royalty-free patent licenses which are
specified at:

Xiph.Org Foundation:
https://datatracker.ietf.org/ipr/1524/

Microsoft Corporation:
https://datatracker.ietf.org/ipr/1914/

Broadcom Corporation:
https://datatracker.ietf.org/ipr/1526/
```

---

## 4. PyTorch `ExecuTorch`

- **Repository**: <https://github.com/pytorch/executorch> (via ESP Component Registry `pytorch/executorch`)
- **Used in**: `libmuse_wakeword.so` (bundled in `com.github.nuitsjp.muse-gadget-android:wakeword`, including FlatBuffers headers under Apache License 2.0)
- **License**: BSD 3-Clause License

```text
BSD License

For "ExecuTorch" software

Copyright (c) Meta Platforms, Inc. and affiliates.
Copyright 2023 Arm Limited and/or its affiliates.
Copyright (c) Qualcomm Innovation Center, Inc.
Copyright (c) 2023 Apple Inc.
Copyright (c) 2024 MediaTek Inc.
Copyright (c) 2023 NXP
Copyright (c) 2025 Samsung Electronics Co. LTD
Copyright (c) Intel Corporation

Redistribution and use in source and binary forms, with or without modification,
are permitted provided that the following conditions are met:

 * Redistributions of source code must retain the above copyright notice, this
   list of conditions and the following disclaimer.

 * Redistributions in binary form must reproduce the above copyright notice,
   this list of conditions and the following disclaimer in the documentation
   and/or other materials provided with the distribution.

 * Neither the name Meta nor the names of its contributors may be used to
   endorse or promote products derived from this software without specific
   prior written permission.

THIS SOFTWARE IS PROVIDED BY THE COPYRIGHT HOLDERS AND CONTRIBUTORS "AS IS" AND
ANY EXPRESS OR IMPLIED WARRANTIES, INCLUDING, BUT NOT LIMITED TO, THE IMPLIED
WARRANTIES OF MERCHANTABILITY AND FITNESS FOR A PARTICULAR PURPOSE ARE
DISCLAIMED. IN NO EVENT SHALL THE COPYRIGHT HOLDER OR CONTRIBUTORS BE LIABLE FOR
ANY DIRECT, INDIRECT, INCIDENTAL, SPECIAL, EXEMPLARY, OR CONSEQUENTIAL DAMAGES
(INCLUDING, BUT NOT LIMITED TO, PROCUREMENT OF SUBSTITUTE GOODS OR SERVICES;
LOSS OF USE, DATA, OR PROFITS; OR BUSINESS INTERRUPTION) HOWEVER CAUSED AND ON
ANY THEORY OF LIABILITY, WHETHER IN CONTRACT, STRICT LIABILITY, OR TORT
(INCLUDING NEGLIGENCE OR OTHERWISE) ARISING IN ANY WAY OUT OF THE USE OF THIS
SOFTWARE, EVEN IF ADVISED OF THE POSSIBILITY OF SUCH DAMAGE.
```

---

## 5. Espressif `esp-nn` (1.5.0) & ESPHome `esp-micro-speech-features` (1.2.3)

- **Repositories**:
  - <https://github.com/espressif/esp-nn> (Copyright 2020-2024 Espressif Systems (Shanghai) CO LTD)
  - <https://github.com/esphome/esp-micro-speech-features> (Copyright The TensorFlow Authors / ESPHome)
- **Used in**: `libmuse_wakeword.so` (bundled in `com.github.nuitsjp.muse-gadget-android:wakeword`)
- **License**: Apache License 2.0 (<http://www.apache.org/licenses/LICENSE-2.0>)

---

## 6. `nuitsjp/echo-muse-custom-wake`

- **Repository**: <https://github.com/nuitsjp/echo-muse-custom-wake> (`com.github.nuitsjp:echo-muse-custom-wake`)
- **Used for**: Headless on-device custom wake-word engine (feature extraction, waveform augmentation, C++17 ARM NEON ensemble trainer `libcustom_wake_trainer.so` for `armeabi-v7a` and `arm64-v8a`, streaming inference with lazy Silero VAD speech-presence verification, `negatives.bin` quantized background/typing/impact embeddings, and draft-safe profile store)
- **License**: MIT License (bundled `silero_vad_16k_op15.onnx` and quantized embeddings in `negatives.bin` are governed by the MIT, CC BY 4.0, and CC0 1.0 notices listed in section 8 and `assets/echo-muse-custom-wake/THIRD_PARTY_NOTICES.md`)

---

## 7. Runtime Maven Dependencies (Fetched via Gradle)

- **Kotlin Coroutines** (`org.jetbrains.kotlinx:kotlinx-coroutines-*`) — Apache License 2.0
- **Gson** (`com.google.code.gson:gson`) — Apache License 2.0
- **OkHttp** (`com.squareup.okhttp3:okhttp`, transitive via `muse-gadget-android:core`) — Apache License 2.0
- **Bouncy Castle Provider** (`org.bouncycastle:bcprov-jdk18on`, transitive via `muse-gadget-android:core`) — MIT License
- **ONNX Runtime Android 1.24.3** (`com.microsoft.onnxruntime:onnxruntime-android`, transitive via `echo-muse-custom-wake`), Copyright (c) Microsoft Corporation — [MIT License](https://github.com/microsoft/onnxruntime/blob/v1.24.3/LICENSE) and [third-party notices](https://github.com/microsoft/onnxruntime/blob/v1.24.3/ThirdPartyNotices.txt)

---

## 8. Custom wake word assets

- **openWakeWord v0.5.1**, David Scripka and contributors — [release assets](https://github.com/dscripka/openWakeWord/releases/tag/v0.5.1). The app build (`:app:prepareWakeAssets`) fetches `melspectrogram.onnx` and `embedding_model.onnx` unchanged, verifies their SHA-256 digests, and bundles them into the app APK for offline feature extraction (they are not bundled in the `echo-muse-custom-wake` library AAR). The [upstream license section](https://github.com/dscripka/openWakeWord#license) lists [CC BY-NC-SA 4.0](https://creativecommons.org/licenses/by-nc-sa/4.0/) for pretrained models. The [specific terms for these two files](https://github.com/dscripka/openWakeWord/issues/348) are under discussion. Do not assume commercial redistribution rights. The classifier is trained locally on the device from the user's examples.
- **Silero VAD (`v6.3` — `silero_vad_16k_op15.onnx`)**, Copyright (c) 2020-present Silero Team — [MIT License](https://github.com/snakers4/silero-vad/blob/v6.3/LICENSE) (<https://github.com/snakers4/silero-vad>). Bundled in `com.github.nuitsjp:echo-muse-custom-wake` (`assets/wake/silero_vad_16k_op15.onnx`) for offline 16 kHz speech-presence verification.
- **Google FLEURS (`ja_jp` and `en_us` dev subsets)**, Copyright Google LLC — [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) (<https://huggingface.co/datasets/google/fleurs>); **DEMAND: a database of multichannel acoustic noise in diverse environments (`DLIVING`, `DKITCHEN`, and `OOFFICE` 16 kHz subsets)**, Joachim Thiemann, Nobutaka Ito, and Emmanuel Vincent — [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/) (<https://zenodo.org/records/1227121>); **Mechvibes Built-in Sound Packs** ("Keyboard sounds from Mechvibes (https://mechvibes.com)", Copyright (c) Hải Nguyễn — [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/), <https://github.com/hainguyents13/mechvibes/tree/main/soundpacks>); **Keystroke-Datasets** (Copyright (c) 2023 Josh — [MIT License](https://github.com/JBFH-Dev/Keystroke-Datasets/blob/main/LICENSE), <https://github.com/JBFH-Dev/Keystroke-Datasets>); **Wikimedia Commons CC BY 4.0 Audio** (`WWS MacintoshSE30typing.ogg` by Work With Sounds / Torsten Nilsson and `Clicking` / `Hollow log knocking` / `Open drawer` / `Close door` by Gravity Sound — [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/)); and **CC0 1.0 / Public Domain** typing, click, and tabletop-impact recordings (see `assets/echo-muse-custom-wake/THIRD_PARTY_NOTICES.md` for full attributions). `com.github.nuitsjp:echo-muse-custom-wake` bundles `assets/wake/negatives.bin`, containing quantized 96-dimensional embeddings derived from these sources combined with synthetic room noise features for local on-device negative training and validation. No original audio waveforms are included.
