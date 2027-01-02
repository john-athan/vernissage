# Changelog

All notable changes to this project are documented here. Format loosely follows
[Keep a Changelog](https://keepachangelog.com/). The short per-release notes
that F-Droid shows live in `fastlane/metadata/android/*/changelogs/`.

## [Unreleased]

## [1.4] - 2027-01-02

### Changed
- The critic runs on LiteRT-LM 0.21.0 (LiteRT 2.5.0): less GPU memory, faster loading, and long answers no longer fail after ten minutes, as its release notes say
- Guava 33.8.0

## [1.3] - 2026-12-26

### Security
- Guava, which LiteRT-LM brings along, is raised to 33.7.2 (GHSA-xxph-c9ww-hj94)

## [1.2] - 2026-12-24

### Changed
- Docs: drop the F-Droid badge, which led to a 404 since the merge request was closed unmerged; minSdk is 33
- Close the critic's engine on its own thread, and stop a cancelled download from writing after a blocked read
- Two phones: bound the length of a peer's line, and close the socket when joining is cancelled or fails
- Fix Licences opening the model download without a model, the stroke under the finger vanishing at time-out, and the new-best line flipping on recomposition
- Bump the github-actions group with 2 updates (#1)
- Bump gradle-wrapper from 9.9.3 to 9.9.4 in the gradle group (#2)

## [1.1] - 2026-12-12

### Changed
- News: check the feed's HTTP status and always disconnect, so an error page is not parsed as headlines and the socket is freed
- F-Droid metadata: categories Draw and Party Game, as the schema now requires
- F-Droid metadata: submitted as fdroiddata MR 60754
- F-Droid metadata: v1.0 tagged commit and versionCode 2; store changelog for versionCode 2

## [1.0] - Unreleased

### Added
- Two players draw the same task on one phone, or on two phones in one network, or alone against the critic; Gemma 4 E2B judges on the device through LiteRT-LM
- Recognition by ballot (the real task, three decoys, "none of these", asked twice reshuffled), a prize from grades summed over both picture orders, and no points for lettering
- Tasks made once a day from news headlines (BBC News in English, tagesschau.de in German), behind a word-list filter and a prompt filter, with an archive of 78 tasks per language as fallback
- English and German, chosen by the app language; the critic's prompts and verdicts follow it
- A gallery of past rounds, pinch zoom and pan on the sheet, and licences inside the app
- The model is downloaded once, resumably, from a pinned Hugging Face commit and checked against its SHA-256
