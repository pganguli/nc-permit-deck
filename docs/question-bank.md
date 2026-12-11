# Question bank format

Each jurisdiction's questions live in one JSON file under `app/src/main/assets/banks/`, named
after the bank id (`us-nc.json`). The file is plain text so changes can be reviewed line by line
in a pull request. [`question-bank.schema.json`](question-bank.schema.json) describes the format.
Editors that support JSON Schema, such as VS Code, validate the file as you type through its
`$schema` key.

The app currently ships one bank, North Carolina (`us-nc`), and loads it on startup.

## File layout

```jsonc
{
  "$schema": "../../../../../docs/question-bank.schema.json",
  "formatVersion": 1,            // format of this file; the app rejects versions it doesn't know
  "id": "us-nc",                 // permanent: prefixes every stored question id
  "name": "North Carolina",
  "language": "en-US",
  "version": "2026.12.0",        // bump when content changes
  "source": {
    "title": "North Carolina Driver Handbook",
    "publisher": "North Carolina Division of Motor Vehicles",
    "edition": "Revised December 2026",
    "url": "https://…/nc-driver-handbook.pdf"
  },
  "exam": {
    "questionCount": 25,         // size of a full practice test
    "passPercent": 80,           // practice target shown and graded against
    "timeLimitMinutes": 30,
    "signsTest": {               // omit if the jurisdiction has no sign-recognition test
      "category": "signs_markings",
      "source": "Ch. 5 — Traffic Signs (pp. 83–87)"
    }
  },
  "categories": [
    { "id": "licensing_gdl", "title": "Licensing & GDL", "shortTitle": "Licensing",
      "source": "Ch. 1: Your License", "summary": "Permit tests, Level 1–3 GDL rules, …" }
  ],
  "keyFacts": ["BAC (Ch. 2, pp. 31–33): 0.08 adults · …"],
  "signs": {
    "STOP_OCTAGON": { "meaning": "Come to a complete stop … (Ch. 5, p. 83).",
                      "shortMeaning": "Stop completely" }
  },
  "questions": [
    {
      "id": "lic_01",
      "category": "licensing_gdl",
      "source": "Ch. 1 — Level 1 Limited Learner Permit (p. 12)",
      "flashcard": { "front": "Minimum age for a Level 1 permit?", "back": "15 …" },
      "question": "What is the minimum age to apply for a Level 1 Limited Learner Permit?",
      "options": ["14 years and 6 months", "15 years old", "15 years and 6 months", "16 years old"],
      "answer": 1,               // zero-based index into options
      "explanation": "To obtain a Level 1 Limited Learner Permit you must be …",
      "sign": "STOP_OCTAGON"     // optional: draw this sign with the question
    }
  ]
}
```

- **Options** must be exactly four distinct strings. The app shuffles them each time a question
  is shown, so their order in the file doesn't matter.
- **Signs** use the drawings built into the app (`TrafficSignType`); the schema lists the valid
  names. The bank supplies only the wording, because meanings and page citations differ by state.
  The practice signs test uses every sign in `signs`, so a bank needs at least four for it.

## Rules that keep learners' progress safe

Learner progress is keyed by `<bank id>/<question id>`, for example `us-nc/lic_01`:

- **Never change a bank's `id`.**
- **Never reuse or renumber a question id.** To retire a question, delete it. To fix one, edit it
  in place. A new question gets a new id.
- **Category ids are stored in exam history.** Renaming one makes past drills show a generic
  "topic" label. Titles can change freely.

## Source handbook

The NC bank is checked against the **North Carolina Driver Handbook, Revised December 2026**
(108 pages), from the URL in `source.url`. Page numbers in citations are the handbook's printed
page numbers; in a PDF viewer, add 2 (printed page 12 is PDF page 14).

The PDF isn't kept in this repository. NCDMV replaces the file at that URL when it publishes a
new edition, so confirm you have the same copy before reviewing questions against it:

```sh
sha256sum nc-driver-handbook.pdf
# d41d0f215b83037522771640754e57e929efbf7be596b8b98fed611e3729d796
```

If the checksum differs, it's a different edition: re-check the questions against it and update
`source.edition`, `version`, and the checksum here.

## Writing good questions

`PermitDomainTest` enforces these rules for the NC bank:

- Cite the handbook page in `source`, for example `(p. 12)` or `(pp. 47, 53)`.
- Don't let length give the answer away. The correct option may be strictly the longest in at
  most 30% of questions. Make wrong options plausible and similar in length.
- Sign questions mustn't name the sign's shape or color, since the sign is drawn on screen.
- Keep each flashcard to a single fact.
- Don't write the handbook edition into explanations; it belongs in `source.edition`.

## Adding a state

1. Copy `us-nc.json` to `us-xx.json` and set `id` to `us-xx`. Rewrite `name`, `source`, and `exam`
   from that state's handbook, then replace every category, key fact, sign meaning, and question.
2. Run `./gradlew testDebugUnitTest`. `QuestionBankTest` parses every bundled bank and lists any
   problems: duplicate ids, unknown categories, bad answer indexes, empty fields, and so on.

The data layer is ready for several banks: question ids and exam history are scoped per bank,
and resetting progress affects only the current bank. Two pieces don't exist yet:

- **Choosing a bank in the app.** `MainActivity` always loads `QuestionBanks.DEFAULT_BANK_ID`. A
  picker would store the chosen id in settings and rebuild the repository.
- **Importing community banks at runtime.** `QuestionBanks.parse` already validates any JSON
  text, so an importer would read a file the learner picks, parse it, and store it in app storage.
