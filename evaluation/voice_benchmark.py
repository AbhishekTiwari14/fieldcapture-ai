"""Compare Vosk models on the same labeled WAV clips using Python 3.11.

Manifest entries have `wav` (relative to the manifest) and `reference` keys.
Keep consented recordings and output files outside the repository.
"""

import argparse
import audioop
import json
import re
import statistics
import time
from pathlib import Path

import numpy as np
import soundfile as sf
from vosk import KaldiRecognizer, Model, SetLogLevel


RATE = 16_000
CHUNK_BYTES = 3_200


def load_pcm(path):
    samples, rate = sf.read(path, dtype="float32", always_2d=True)
    mono = np.clip(samples.mean(axis=1), -1.0, 32767 / 32768)
    data = np.rint(mono * 32768).astype("<i2").tobytes()
    if rate != RATE:
        data, _ = audioop.ratecv(data, 2, 1, rate, RATE, None)
    return data


def decode(model, pcm, grammar=None):
    recognizer = KaldiRecognizer(model, RATE) if grammar is None else KaldiRecognizer(model, RATE, json.dumps(grammar))
    text = []
    for offset in range(0, len(pcm), CHUNK_BYTES):
        if recognizer.AcceptWaveform(pcm[offset:offset + CHUNK_BYTES]):
            text.append(json.loads(recognizer.Result())["text"])
    text.append(json.loads(recognizer.FinalResult())["text"])
    return " ".join(part for part in text if part)


def words(text):
    return re.findall(r"[a-z0-9]+(?:'[a-z]+)?", text.lower())


def word_errors(expected, heard):
    row = list(range(len(heard) + 1))
    for index, expected_word in enumerate(expected, 1):
        next_row = [index]
        for column, actual_word in enumerate(heard, 1):
            next_row.append(min(next_row[-1] + 1, row[column] + 1,
                                row[column - 1] + (expected_word != actual_word)))
        row = next_row
    return row[-1]


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("manifest", type=Path)
    parser.add_argument("models", type=Path, nargs="+")
    args = parser.parse_args()
    SetLogLevel(-1)
    items = json.loads(args.manifest.read_text(encoding="utf-8-sig"))
    if not items:
        parser.error("The manifest must contain at least one labeled WAV")
    clips = [(item, load_pcm(args.manifest.parent / item["wav"])) for item in items]
    summary = []
    for path in args.models:
        start = time.perf_counter()
        model = Model(str(path))
        load_ms = (time.perf_counter() - start) * 1000
        rows = []
        for item, pcm in clips:
            start = time.perf_counter()
            text = decode(model, pcm)
            elapsed = time.perf_counter() - start
            reference = words(item["reference"])
            rows.append({"wav": item["wav"], "text": text, "reference_words": len(reference),
                         "errors": word_errors(reference, words(text)), "decode_ms": round(elapsed * 1000, 1)})
        summary.append({"model": path.name, "load_ms": round(load_ms, 1), "clips": len(rows),
                        "exact": sum(row["errors"] == 0 for row in rows),
                        "word_errors": sum(row["errors"] for row in rows),
                        "reference_words": sum(row["reference_words"] for row in rows),
                        "median_decode_ms": statistics.median(row["decode_ms"] for row in rows), "items": rows})
        del model
    print(json.dumps(summary, indent=2))


if __name__ == "__main__":
    main()
