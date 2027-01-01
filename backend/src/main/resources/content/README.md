# DeutschPath content pack

The official curriculum, loaded into the database at every API start by `ContentImporter`.

- `course.json`: the course (slug, title, description).
- `level-<cefr>-<n>.json`: a level, possibly split over several files; files of the same `cefr` are
  merged in file-name order (modules appended). Level metadata comes from the first file.
- `level-<cefr>-9.json` holds the level **exam** module, so it is always the last lesson of the level.
  Add new modules in files `-1` … `-8` (single digit: `-10` would sort before `-2`).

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
| `video` | `{ "yt": "<YouTube id>", "title": text, "by": "channel" }` (embedded in privacy mode); several allowed as a list. Required except for exams |
| `links` | "Go further" box: `[{ "url": "https://…" or {"fr","en"?,"ar"?}, "by": "site", "title": text }]`, at least one. Open each page before adding it |
| `ex` | examples: `{ "de", "fr", "en", "ar", "note"? }` |
| `vocab` | `{ "de", "art"?: der/die/das, "pl"?, "pos": NOUN/VERB/…, "fr", "en", "ar", "exDe"?, "exTr"? }` |
| `practice` | exercises (instant feedback) |
| `check` | `{ "pass": 75, "title"?: text, "q": [exercises] }` lesson check (EXAM default pass: 70) |

Lessons unlock in order: each lesson requires the previous one in the course.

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
