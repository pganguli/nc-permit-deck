# NC Permit Deck

Anki-style spaced-repetition flashcards, timed mock exams, and weak-topic analytics grounded in the
North Carolina Driver's Handbook. Jetpack Compose + Room, fully offline.

## Features

- **Flashcards** scheduled with FSRS-4.5 (Anki's algorithm, default weights), a daily new-card
  limit (with "study ahead" to unlock more), mixed topics, and an optional test date that keeps
  reviews before test day.
- **Practice knowledge test** (25 questions across all topics for NC, shuffled options, test-style:
  navigate, flag, change answers, feedback after submitting) and a separate **practice signs test**.
- **Weak-topic drills** with instant explanations; readiness is the average of your last 3
  practice tests. Exam accuracy is tracked separately from flashcard self-ratings.
- **Export to Anki** (.apkg) from the Progress tab; re-exporting updates notes instead of duplicating.
- Light and dark themes; colors meet WCAG AA contrast.

## Project layout

```
app/src/main/java/com/example/
  data/          Room entities/DAO + migrations, repository, settings, Anki export
  data/bank/     Question bank model, JSON loader, and validator
  domain/        Pure logic: FSRS scheduler, exam/signs-test generation, mastery/weak-topic rules
  model/         Value types (categories, drawable signs, ratings, exam modes)
  ui/            Compose theme, navigation shell, screens, ViewModels
app/src/main/assets/banks/   Question banks, one JSON file per jurisdiction (us-nc.json)
docs/                        Question bank format and JSON Schema
art/icon/                    Launcher icon source; `python3 art/icon/build_icons.py` regenerates it
fastlane/metadata/           Play Store listing text and screenshots
```

## Build & test

Requires JDK 21 and an Android SDK with platform `android-36.1`.

```sh
./gradlew testDebugUnitTest   # JVM unit + Robolectric tests
./gradlew lintDebug
```

Room schemas are exported to `app/schemas/` and checked in; `MigrationTest` verifies upgrades
keep user progress. When changing an entity, bump the database version and add a `Migration`.

Questions live in `app/src/main/assets/banks/us-nc.json`; the format, including how to add another
state, is in [docs/question-bank.md](docs/question-bank.md). `QuestionBankTest` validates every
bundled bank, and `PermitDomainTest` enforces the NC authoring rules (page citations, no
answer-length cue, no sign descriptions in sign questions).

### Signing

`app/build.gradle.kts` signs debug builds with `./debug.keystore` and release builds with
`./my-upload-key.jks` (`STORE_PASSWORD` / `KEY_PASSWORD` env vars). To build locally without them, either generate
a debug keystore:

```sh
keytool -genkeypair -keystore debug.keystore -storepass android -alias androiddebugkey \
  -keypass android -keyalg RSA -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
```

or remove the `signingConfig = signingConfigs.getByName("debugConfig")` line.

### Release builds

The Play upload key is `./my-upload-key.jks`, with its passwords in `./release-signing.env`. Both
are git-ignored; keep backups of both somewhere other than this machine. To build the bundle for
Play:

```sh
set -a; . ./release-signing.env; set +a
./gradlew bundleRelease   # app/build/outputs/bundle/release/app-release.aab
```

Raise `versionCode` in `app/build.gradle.kts` before every upload after the first.

## License

MIT; see [LICENSE](LICENSE). NC Permit Deck is an independent study aid, not affiliated with or
endorsed by the North Carolina Division of Motor Vehicles (NCDMV) or NCDOT.
