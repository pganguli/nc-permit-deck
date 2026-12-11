# NC Permit Deck

Anki-style spaced-repetition flashcards, timed mock exams, and weak-topic analytics grounded in the
North Carolina Driver's Handbook. Jetpack Compose + Room, fully offline.

## Features

- **Flashcards** scheduled with FSRS-4.5 (Anki's algorithm, default weights), a daily new-card
  limit, mixed topics, and an optional test date that keeps reviews before test day.
- **Practice knowledge test** (25 questions across all topics, shuffled options, test-style:
  navigate, flag, change answers, feedback after submitting) and a separate **practice signs test**.
- **Weak-topic drills** with instant explanations; readiness is the average of your last 3
  practice tests. Exam accuracy is tracked separately from flashcard self-ratings.
- **Export to Anki** (.apkg) from the Progress tab; re-exporting updates notes instead of duplicating.
- Light and dark themes; colors meet WCAG AA contrast.

## Project layout

```
app/src/main/java/com/example/
  data/          Room entities/DAO + migrations, repository, settings, Anki export, question bank
  domain/        Pure logic: FSRS scheduler, exam/signs-test generation, mastery/weak-topic rules
  model/         Enums and value types (categories, signs, ratings)
  ui/            Compose theme, navigation shell, screens, ViewModels
```

## Build & test

Requires JDK 21 and an Android SDK with platform `android-36.1`.

```sh
./gradlew testDebugUnitTest   # JVM unit + Robolectric tests
./gradlew lintDebug
```

Room schemas are exported to `app/schemas/` and checked in; `MigrationTest` verifies upgrades
keep user progress. When changing an entity, bump the database version and add a `Migration`.

Question content lives in `data/SeedChapters*.kt`. `PermitDomainTest` enforces the authoring
rules (page citations, no answer-length cue, no sign descriptions in sign questions).

### Signing

`app/build.gradle.kts` signs debug builds with `./debug.keystore` and release builds with
`./my-upload-key.jks` (`STORE_PASSWORD` / `KEY_PASSWORD` env vars). To build locally without them, either generate
a debug keystore:

```sh
keytool -genkeypair -keystore debug.keystore -storepass android -alias androiddebugkey \
  -keypass android -keyalg RSA -validity 10000 -dname "CN=Android Debug,O=Android,C=US"
```

or remove the `signingConfig = signingConfigs.getByName("debugConfig")` line.
