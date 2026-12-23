# License notices

HyperToolsPro is an independent open-source project distributed under the [GNU General Public License, version 3](LICENSE). It incorporates code from the author's earlier HyperTools project and from the independent open-source projects listed below. HyperIsland is a separate third-party project and is not part of the HyperToolsPro authorship; its code is used only under its own license and with the attribution below. The [MIT copyright and permission notice](LICENSE-MIT) applies to code previously distributed under MIT.

## HyperIsland

Parts of the island notification and dispatch implementation and the release-notes Markdown renderer are adapted from or interoperate with [HyperIsland](https://github.com/1812z/HyperIsland), an independent open-source project by 1812z and its contributors, licensed under GPL-3.0. HyperIsland's own license and notices remain in force; this project does not claim authorship of HyperIsland.

## HyperIsland ToolKit

The app uses the [HyperIsland ToolKit](https://github.com/D4vidDf/HyperIsland-ToolKit) library (`io.github.d4viddf:hyperisland_kit`, 0.4.5) by D4vidDf, licensed under the Apache License 2.0. The license text is bundled at `android/app/src/main/assets/HyperIslandToolKit-LICENSE.txt`; the attribution notice is at `android/app/src/main/assets/HyperIslandToolKit-NOTICE.txt`.

## HyperTweak three-island implementation

The code under `android/app/src/main/kotlin/io/github/hypertoolspro/xposed/hook/SystemUI/behavior/threeisland/` incorporates GPLv3 code by TakeKazeX and HyperTweak contributors. [HyperTweak source at commit a5eaeef65bf85b6be8956503be787b240edd44d6](https://github.com/TakeKazeX/HyperTweak/tree/a5eaeef65bf85b6be8956503be787b240edd44d6/app/src/main/kotlin/com/takekazex/hypertweak/hook/rules/systemui/island).

The upstream HyperTools project adapted this code on 2026-12-05 to use its plugin loader, configuration, hook lifecycle and material handling. HyperToolsPro carries that adaptation; the port enables three-island scheduling with native circular side slots.

## HyperSpectrum

See the [HyperSpectrum notice](android/app/src/main/assets/HyperSpectrum-NOTICE.txt) and [Apache License 2.0](android/app/src/main/assets/HyperSpectrum-LICENSE.txt).

## HyperLyric status-bar integration

The legacy status-bar / combined-status integration includes code derived from [HyperLyric](https://github.com/limczhh/HyperLyric) by limczhh and contributors, licensed under GPL-3.0. The combined work remains under GPL-3.0 and this notice is retained.

## 状态栏与手势栏（legacy engine）与 HyperBar

The merged module contains the legacy status-bar / gesture-bar engine, status-icon integration and Web/Compose bridge from "状态栏与手势栏" 2.5.6. The capsule / moon-arc / iOS 26 status-icon appearance comes from [HyperBar](https://github.com/linainailiao-dev/HyperBar) by linainailiao-dev and contributors (GPL-3.0). See [HYPERBAR_LICENSE.txt](HYPERBAR_LICENSE.txt) and [the bundled asset](android/app/src/main/assets/HYPERBAR_LICENSE.txt).

## Screen recorder frame pacing and 120fps option

The frame pacing and high-frame-rate option for the Xiaomi screen recorder are based on the approach of [FluffyDiscord/miui-screen-recorder-fps-unlock](https://github.com/FluffyDiscord/miui-screen-recorder-fps-unlock) by FluffyDiscord and contributors, licensed under GPL-3.0. That project documents the stock recorder's fixed render timer and SurfaceTexture timestamp issues. This module adapts the approach at runtime through LSPosed hooks while keeping its existing recording-island integration.

## Built-in pet: SalaryCat / 月薪喵

The built-in 月薪喵 pet uses the "salary-cat--zuochunjie" Codex Pet package by [Zuochunjie](https://github.com/Zuochunjie), from the [Awesome Codex Pet gallery](https://github.com/legeling/awesome-codex-pet/tree/main/pets/salary-cat--zuochunjie). The adapted artwork is licensed under [CC BY-NC 4.0](https://creativecommons.org/licenses/by-nc/4.0/) and is bundled for non-commercial use only. The original character and source artwork are by [Einswen/SalaryCat](https://github.com/Einswen/SalaryCat) under Apache-2.0. The notice, source metadata and both license texts are bundled under `android/app/src/main/assets/pets/salary-cat--zuochunjie/`. The packaged pet data is unmodified.
