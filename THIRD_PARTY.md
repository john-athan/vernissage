# Third-party material in Vernissage

This app is GPL-3.0-or-later. Its own source was written for this project. This
file records the material that came from elsewhere and the obligations attached
to it.

## Dependencies shipped inside the APK

An Android APK bundles its libraries, so the published artifact contains this
code and carries its notices. All of it is Apache-2.0, which is compatible with
GPL-3.0 in this direction (Apache-2.0 code may be combined into a GPL-3.0 work,
not the reverse).

The declared dependencies and everything they pull in, as resolved on the
release runtime classpath (104 coordinates, as `.github/osv.py` counts them):

| Library | License | Copyright |
| --- | --- | --- |
| com.google.ai.edge.litertlm:litertlm-android and com.google.ai.edge.litert:litert-api, litert-gpu, litert-ynnpack (with the native libraries they ship: LiteRT, the OpenCL/GL accelerator, JNI glue) | Apache-2.0 | Copyright (c) Google LLC |
| androidx.compose (ui, ui-graphics, foundation, animation, runtime) | Apache-2.0 | Copyright (c) The Android Open Source Project |
| androidx.activity:activity-compose | Apache-2.0 | Copyright (c) The Android Open Source Project |
| the AndroidX libraries those depend on (annotation, arch.core, collection, core, lifecycle, savedstate, navigationevent, window, graphics, startup, profileinstaller, tracing, versionedparcelable and others) | Apache-2.0 | Copyright (c) The Android Open Source Project |
| Kotlin standard library and kotlin-reflect, kotlinx.coroutines | Apache-2.0 | Copyright (c) JetBrains s.r.o. |
| com.google.guava:guava, failureaccess, listenablefuture | Apache-2.0 | Copyright (c) The Guava Authors |
| com.google.code.gson:gson | Apache-2.0 | Copyright (c) Google Inc. |
| com.google.errorprone:error_prone_annotations, com.google.j2objc:j2objc-annotations | Apache-2.0 | Copyright (c) The Error Prone Authors, Google Inc. |
| org.jspecify:jspecify | Apache-2.0 | Copyright (c) The JSpecify Authors |

### Proprietary Google libraries are excluded

Up to 2.4, LiteRT declared `com.google.android.play:ai-delivery` (Play asset
delivery) and through it `asset-delivery`, `core-common`,
`com.google.android.gms:play-services-basement`, `play-services-tasks` and
`androidx.work`, all only for model packs delivered by the Play Store. LiteRT 2.5
no longer does. `app/build.gradle.kts` still excludes the groups
`com.google.android.play` and `com.google.android.gms` from every configuration,
so that a later update cannot put them back unnoticed. F-Droid takes no
proprietary Play libraries, so this is a precondition of listing, not a nicety.

The LiteRT native libraries are prebuilt binaries from Maven (Google builds them
from the Apache-2.0 sources of google-ai-edge/LiteRT and LiteRT-LM); the F-Droid
build resolves the same artifacts.

## The model (not shipped)

Gemma 4 E2B, converted for LiteRT-LM by litert-community
(`litert-community/gemma-4-E2B-it-litert-lm` on Hugging Face), is licensed under the
Apache License 2.0 (checked on the model card, 2026-12-05). The app does not contain
it: on first start it downloads one file at a pinned commit and verifies its SHA-256
(`ai/ModelFile.kt`). The weights are therefore free and not bundled, so the APK
carries no non-free asset.

## Typeface

Alegreya, Copyright 2011 The Alegreya Project Authors
(https://github.com/huertatipografica/Alegreya), under the SIL Open Font License,
Version 1.1. The font file is `app/src/main/res/font/alegreya.ttf`; the licence text
is part of `app/src/main/res/raw/licenses.txt`.

## News sources

Headlines are read on the phone from public RSS feeds and shown as the source of a
task. They are not redistributed by this project and not covered by its licence.

| Language | Feed | Terms |
| --- | --- | --- |
| English | `https://feeds.bbci.co.uk/news/world/rss.xml` | BBC News feeds may be used by others with attribution ("BBC News"), no BBC logo or trademark, and the BBC may stop distribution (bbc.co.uk/news/10628494, read 2026-12-05). The app shows "BBC News" next to the headline. Its terms of use limit feeds to non-commercial use; this app is free and non-commercial. |
| German | `https://www.tagesschau.de/index~rss2.xml` | tagesschau.de: use of the content is permitted for private, non-commercial use only, publication is not (tagesschau.de/infoservices/rssfeeds, read 2026-12-05). The app fetches on the user's own device for that user and shows the headline only to the players. A commercial fork needs the ARD Publishing Portal. |

Nothing is sent to either site but the feed request itself.

## Icons and metadata

`app/src/main/res/` and `fastlane/metadata/` contain the launcher icon, screenshots
and store text produced for this project. The screenshot drawings were made for it.
