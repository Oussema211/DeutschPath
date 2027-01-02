# DeutschPath content pack

The official curriculum, loaded into the database at every API start by `ContentImporter`.

- `course.json`: the course (slug, title, description).
- `level-<cefr>-<n>.json`: a level, possibly split over several files; files of the same `cefr` are
  merged in file-name order (modules appended). Level metadata comes from the first file.
- `level-<cefr>-9.json` holds the level **exam** module, so it is always the last lesson of the level.
  Add new modules in files `-1` … `-8` (single digit: `-10` would sort before `-2`).
- `level-b1-<2|4|6|8>x.json`, `level-b2-…x.json`: vocabulary themes (40 lessons, about 47 words each, one
  dialogue and one article). `x` places the file right after `-2`, `-4`, … so themes and grammar alternate.
- `mock-<exam>.json`: mock exams, see below. They are read from the file, not imported into the database.

**Never rename a `slug`** of a published module or lesson: the row ids are derived from the slug path,
so a new slug creates a new lesson and students lose the progress attached to the old one. Fixing a
title, text or exercise is always safe (the lesson is updated in place).

## Localized text

Any text field is either a plain string (same in every language) or
`{"fr": "…", "en": "…", "ar": "…"}`. French is required; English and Tunisian Derja (`ar`, Arabic
script) are shown to students who chose those languages, with French as the fallback.

## Level file

```json
{
  "cefr": "A0", "position": 1,
  "title": {...}, "description": {...},
  "modules": [
    { "slug": "sons-et-lettres", "title": {...}, "description": {...},
      "lessons": [ LESSON, ... ] }
  ]
}
```

## Lesson

| Field | Meaning |
|---|---|
| `slug` | stable identifier (never change it) |
| `kind` | `LESSON` (default) or `EXAM` (level exam: passing it issues the certificate) |
| `title`, `summary` | localized |
| `min` | estimated minutes |
| `explain` | localized Markdown explanation (`## headings`, lists, tables, **bold** for German) |
| `obj` | objectives: `{ "skill": "GRAMMAR|VOCABULARY|LISTENING|READING|WRITING|SPEAKING", "d": text }` |
| `video` | `{ "yt": "<YouTube id>", "title": text, "by": "channel" }` (embedded in privacy mode); several allowed as a list. Required except for exams and lessons with their own `passages` |
| `passages` | listening and reading texts inside the lesson, same fields as in `extra-<cefr>.json` below |
| `links` | "Go further" box: `[{ "url": "https://…" or {"fr","en"?,"ar"?}, "by": "site", "title": text }]`, at least one. Open each page before adding it |
| `ex` | examples: `{ "de", "fr", "en", "ar", "note"? }` |
| `vocab` | `{ "de", "art"?: der/die/das, "pl"?, "pos": NOUN/VERB/…, "fr", "en", "ar", "exDe"?, "exTr"? }` |
| `practice` | exercises (instant feedback) |
| `check` | `{ "pass": 75, "title"?: text, "q": [exercises] }` lesson check (EXAM default pass: 70) |

Lessons unlock in order: each lesson requires the previous one in the course.

## Texts, listening and extra words: `extra-<cefr>.json`

`{ "cefr": "A1", "lessons": { "<module slug>/<lesson slug>": { "passages": [...], "vocab": [...] } } }`.
The importer merges them into the lesson: the questions become practice questions (in an EXAM lesson:
part of the exam) and the words follow the lesson's own words.

| Passage field | Meaning |
|---|---|
| `kind` | `LISTENING` (the student hears it) or `READING` |
| `title` | localized |
| `text` | German; in a dialogue one `Name: …` line per speaker |
| `voices` | LISTENING: `{ "Name": "m" or "f" }` (`d` and `h`: a second man or woman), or `{ "": "m" }` for one speaker |
| `audio` | LISTENING: written by the audio tool, never by hand |
| `q` | exercises on this text |

After changing or adding a listening text, run `tools/audio/make_audio.py` (free, offline; see the top
of the file): it makes the missing MP3s in `frontend/public/audio` and updates `audio`. Without that
the clip would not match its transcript. `ContentPackTest` fails when a clip is missing.

## Mock exams: `mock-<exam>.json`

Original DeutschPath texts in the format of the Goethe B1 and B2 exams (same parts, number of questions and
minutes). Never copy an official paper, and never call these exams official in the app.

`{ "slug", "cefr", "title", "modules": [{ "skill": "LESEN|HOEREN|SCHREIBEN|SPRECHEN", "minutes", "parts": [...] }] }`

| Part field | Meaning |
|---|---|
| `title`, `instructions` | German, as in the exam |
| `blocks` | texts or clips: `title`, `text` (transcript of a clip), `voices`, `audio` (written by the tool) |
| `plays` | listening: how often a clip may be played |
| `options` | answers shared by all questions of the part (Richtig/Falsch, people, adverts) |
| `questions` | `question`, `block` (index), own `options`?, `answer` (key), `evidence` (exact quote) |
| `points`, `words` / `seconds`, `model` | writing / speaking: points of 100, expected length, model answer |

Questions are counted by position: to change a published exam beyond a typo, add a new file instead, so that
earlier results still match.

## Exercises

Common fields: `t` (type), `q` (question, localized), `why` (explanation shown after answering,
localized), `skill`, `obj` (1-based objective index), `tag` (error tag), `hint` (instructions),
`pts` (points, default 1).

| `t` | Extra fields |
|---|---|
| `mc` | `opts`: list of options (strings or localized), `ok`: index of the right one |
| `tf` | `ok`: true / false (labels Vrai/Faux are generated) |
| `fill` | write `___` in `q` for each blank; `ans`: one list of accepted answers per blank |
| `order` | `words`: the words in the CORRECT order (shuffled for the student) |
| `match` | `pairs`: `[[left, right], ...]` |
| `tr` | `ans`: accepted translations (an AI accepts close variants when configured) |
| `short` | free answer graded by AI: `rubric` and/or `sample` |

Keep the same number of `___` in every language of a `fill` question.
