# Changelog

All notable changes to this project are documented here. Format loosely follows
[Keep a Changelog](https://keepachangelog.com/). The short per-release notes
that F-Droid shows live in `fastlane/metadata/android/*/changelogs/`.

## [Unreleased]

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
