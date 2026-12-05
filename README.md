<p align="center">
  <img src="fastlane/metadata/android/en-US/images/icon.png" width="96" alt="Vernissage icon">
</p>

# Vernissage

**Two people draw the same task, and an art critic who lives on the phone judges the pictures. No drawing leaves the device.**

[<img src="https://fdroid.gitlab.io/artwork/badge/get-it-on.png" alt="Get it on F-Droid" height="80">](https://f-droid.org/packages/dev.kaleve.vernissage)

<p align="center">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/02.png" width="240" alt="Drawing a snowman in the sauna against the clock">
  <img src="fastlane/metadata/android/en-US/images/phoneScreenshots/03.png" width="240" alt="The gallery: two pictures per task, with what the critic saw and said">
</p>

Android 13 or later, in English and German. The critic is Gemma 4 E2B, run on the phone's GPU through LiteRT-LM. No account, no ads, no analytics.

## Rules

- Each round has one task. Players draw it in turn, on time, while the others look away. The sheet fills the screen; two fingers zoom and pan. Any hung picture opens large on a tap.
- Recognition, up to 3 points: the critic gets the drawing with a ballot of the real task, three decoys (today's news first) and "none of these", and picks one, twice, the ballot reshuffled. Right both times is 3, once is 1. Asked straight whether a drawing shows the task, a small model says yes to any scribble; on a ballot, tested on the Mac, it picked right drawings 41 times out of 42 and wrong ones 0 times out of 18. When it picks wrong, the exhibit says what it took the drawing for.
- The prize, 2 points: he grades both pictures side by side, twice, with the sides swapped. The small model favours whatever hangs on the right, so his stated winner counts for nothing; the grades summed over both sides do, and only a gap of 2 or more wins.
- Lettering in a picture scores nothing and never wins the prize.
- On two phones in the same Wi-Fi (or one phone's hotspot), one hosts and runs the critic, the other joins; both draw at the same time. The host is found by mDNS and the guest needs no model. The tasks come in the host's language.
- Alone, the critic recognises and reviews each picture; up to 3 points a round.

## Tasks from the news

Once a day the app reads a public news feed and lets the critic turn the headlines into caricatures: whoever is in the news, person, party, country or club, lands in an absurd scene ("A piggy bank storming out of party headquarters in a huff"). In English the feed is BBC News (world), in German it is tagesschau.de. Headlines about war, death, violence, crime or illness are dropped by a word list before the model sees them, and the model is told to skip the rest of that kind. The headline stands under the task while drawing, with its source; the critic never sees it. Without network, an archive of 78 tasks per language takes over.

The language of the app (Android's per-app language setting works) decides everything: the feed, the archive, and the prompts the critic gets, so the verdicts come in the same language.

## Network and the model

The critic is not in the APK. On first start the app downloads `gemma-4-E2B-it-gpu.litertlm` (2.3 GB) from `huggingface.co/litert-community/gemma-4-E2B-it-litert-lm` at a pinned commit, resumable, and checks its SHA-256 before loading it. The model is Gemma 4 E2B under the Apache License 2.0. The network is used for that download, the daily headlines, and the local two-phone game; drawings never leave the local network.

## How it is built

- `core/` is plain Kotlin: the language data (archive, word-list filter, prompts), parsing the critic's answers, recognition and prize. Tested without a device.
- `ai/` holds the critic (one engine, one thread, a fresh conversation per question), the model download and the news feed.
- `net/` is the two-phone game: NsdManager to find the host, one TCP socket with a JSON object per line. The guest sends its strokes, the host sends the round's state whenever it changes, and the other drawing only once both are in.
- LiteRT-LM pulls Google's Play asset delivery libraries through LiteRT; they are excluded in `app/build.gradle.kts` because the app downloads its model itself and F-Droid takes no proprietary Play libraries. The release APK carries no Play code.
- The critic cannot run on an Android emulator (the GPU model needs OpenCL); the UI can.
- `./tools/validate.sh` runs every check. A release build is signed with the key in `~/.config/vernissage-android/`. The `staging` build type is the shrunk release able to show over the lock screen, for driving it over adb; it is never built for release.

## Licence

GPL-3.0-or-later. Third-party material is listed in [THIRD_PARTY.md](THIRD_PARTY.md) and shown in the app under Licences. The typeface is Alegreya, under the SIL Open Font License 1.1. The model is Gemma 4, Apache License 2.0, downloaded by the app and not distributed with it.
