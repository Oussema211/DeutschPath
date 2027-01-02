"""Creates the German audio of every listening clip in backend/src/main/resources/content: lesson
passages (extra-*.json and the theme lessons in level-*.json) and mock exams (mock-*.json).

Free and offline (Piper speech, CC0 voice "thorsten"). Women speak with the same voice raised in
pitch: the free female voices (kerstin, eva_k, ramona) were clearly harder to understand when
checked with speech recognition. Piper's "Missing phoneme U+0327" warning is harmless; do not
"fix" it by composing the character, that makes the speech worse.
  python -m venv .venv && .venv/Scripts/pip install piper-tts lameenc
  Download de_DE-thorsten-medium.onnx and its .onnx.json file from
  https://huggingface.co/rhasspy/piper-voices (folder de/de_DE) into a folder, then:
  .venv/Scripts/python tools/audio/make_audio.py <voices folder>

File names contain a hash of the text and voices: a changed text gets a new file, written back to
"audio" in the JSON, and the old file is removed.
"""
import glob, hashlib, json, os, re, sys
from concurrent.futures import ProcessPoolExecutor

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
CONTENT = os.path.join(ROOT, "backend", "src", "main", "resources", "content")
PUBLIC = os.path.join(ROOT, "frontend", "public")
MODEL = "de_DE-thorsten-medium.onnx"
# A second man (d) or woman (h) in the same conversation.
PITCH = {"m": 1.0, "f": 1.25, "d": 0.92, "h": 1.15}
RATE = 22050
VERSION = "2"  # change it to make every clip again
PACE = {"A0": 1.3, "A1": 1.2, "A2": 1.1, "B1": 1.03, "B2": 1.0}  # > 1 is slower
model = None


def lines(passage):
    """[(voice, spoken text)]: "Name: text" lines use the voice of that name."""
    voices = passage["voices"]
    for line in passage["text"].split("\n"):
        name, sep, said = line.partition(": ")
        if sep and name in voices:
            yield voices[name], said
        elif line.strip():
            yield voices.get("", "m"), line


def make(job):
    folder, cefr, passage, target = job
    global model
    import lameenc, numpy as np
    from piper import PiperVoice
    from piper.config import SynthesisConfig

    model = model or PiperVoice.load(os.path.join(folder, MODEL))
    parts = []
    for voice, said in lines(passage):
        # Spoken slower, then played faster: higher pitch at the same pace.
        for c in model.synthesize(said, SynthesisConfig(length_scale=PACE[cefr] * PITCH[voice])):
            a = np.frombuffer(c.audio_int16_bytes, np.int16).astype(np.float32)
            sr = model.config.sample_rate * PITCH[voice]
            if sr != RATE:
                a = np.interp(np.arange(0, len(a), sr / RATE), np.arange(len(a)), a)
            parts += [a, np.zeros(int(RATE * 0.25), np.float32)]
        parts.append(np.zeros(int(RATE * 0.35), np.float32))
    enc = lameenc.Encoder()
    enc.set_bit_rate(40); enc.set_in_sample_rate(RATE); enc.set_channels(1); enc.set_quality(2); enc.silence()
    data = enc.encode(np.concatenate(parts).astype(np.int16).tobytes()) + enc.flush()
    os.makedirs(os.path.dirname(target), exist_ok=True)
    with open(target, "wb") as f:
        f.write(data)
    return len(data)


def clips(pack):
    """(file name without number, [passages]) for every lesson or exam part with audio."""
    if "parts" in pack.get("modules", [{}])[0]:  # mock exam
        for m in pack["modules"]:
            yield pack["slug"], [b for p in m["parts"] for b in p.get("blocks", []) if b.get("voices")]
        return
    lessons = list(pack.get("lessons", {}).items()) + [
        (m["slug"] + "/" + l["slug"], l) for m in pack.get("modules", []) for l in m["lessons"]]
    for key, lesson in lessons:
        yield key.split("/")[1], [p for p in lesson.get("passages", []) if p["kind"] == "LISTENING"]


def main():
    folder = sys.argv[1]
    jobs, keep = [], set()
    for path in sorted(sum((glob.glob(os.path.join(CONTENT, n)) for n in ("extra-*.json", "level-*x.json", "mock-*.json")), [])):
        pack = json.load(open(path, encoding="utf-8"))
        for name, passages in clips(pack):
            slug = re.sub(r"[^a-z0-9]+", "-", name)
            for n, p in enumerate(passages, 1):
                digest = hashlib.sha256((p["text"] + json.dumps(p["voices"], sort_keys=True) + pack["cefr"] + VERSION).encode()).hexdigest()[:8]
                p["audio"] = f"/audio/{pack['cefr'].lower()}/{slug}-{n}-{digest}.mp3"
                target = os.path.join(PUBLIC, *p["audio"].strip("/").split("/"))
                keep.add(os.path.normpath(target))
                if not os.path.exists(target):
                    jobs.append((folder, pack["cefr"], p, target))
        with open(path, "w", encoding="utf-8", newline="\n") as f:
            json.dump(pack, f, ensure_ascii=False, indent=1)
            f.write("\n")
    with ProcessPoolExecutor(max_workers=3) as pool:
        total = sum(pool.map(make, jobs))
    for old in glob.glob(os.path.join(PUBLIC, "audio", "*", "*.mp3")):
        if os.path.normpath(old) not in keep:
            os.remove(old)
    print(f"{len(jobs)} clips made ({total // 1024} KB), {len(keep)} in use")


if __name__ == "__main__":
    main()
