"""Compares CREPE with the Annotated-VocalSet 'raw 1' F0 values on a small subset.

Usage: python evaluate.py /datasets [files_per_singer]
"""
import csv
import sys
from math import gcd
from pathlib import Path

import crepe
import numpy as np
import soundfile as sf
from scipy.signal import resample_poly

CONFIDENCE = 0.5   # same as the app
TOLERANCE = 50     # cents (half a semitone), common in pitch-tracking evaluation


def read_reference(path):
    times, f0 = [], []
    with open(path, newline="", encoding="utf-8-sig", errors="replace") as handle:
        rows = csv.reader(handle)
        next(rows)  # header
        for row in rows:
            if len(row) > 1 and row[0].strip():
                times.append(float(row[0]))
                f0.append(float(row[1] or 0))
    return np.array(times), np.array(f0)


def estimate(path):
    audio, rate = sf.read(path, dtype="float32", always_2d=True)
    audio = audio.mean(axis=1)
    if rate != 16000:
        divisor = gcd(rate, 16000)
        audio = resample_poly(audio, 16000 // divisor, rate // divisor).astype(np.float32)
    time, f0, confidence, _ = crepe.predict(
        audio, 16000, model_capacity="full", viterbi=True, step_size=10, verbose=0)
    return time, f0, confidence


def summarise(errors, voiced):
    return {
        "frames": len(errors),
        "coverage_percent": round(100 * len(errors) / voiced, 1),
        "mean_abs_cents": round(float(np.mean(errors)), 1),
        "median_abs_cents": round(float(np.median(errors)), 1),
        "within_50_cents_percent": round(float(100 * np.mean(errors <= TOLERANCE)), 1),
    }


def main(root, per_singer=2):
    root = Path(root)
    references = {(p.parent.name, p.stem): p
                  for p in root.rglob("*.csv") if "raw 1" in p.parts}
    singers = {}
    for wav in sorted(root.rglob("*.wav")):
        key = (wav.parent.name, wav.stem)
        singer = next((part for part in wav.parts
                       if part.startswith(("female", "male"))), None)
        if singer and key in references and not wav.name.startswith("."):
            singers.setdefault(singer, []).append((wav, references[key]))
    if not singers:
        sys.exit("No matching audio and annotation files found.")

    rows, all_errors, all_voiced = [], [], 0
    for singer, pairs in sorted(singers.items()):
        picks = np.linspace(0, len(pairs) - 1, min(per_singer, len(pairs)))
        for index in sorted({int(round(i)) for i in picks}):
            wav, reference = pairs[index]
            ref_time, ref_f0 = read_reference(reference)
            time, f0, confidence = estimate(wav)
            guess = np.interp(ref_time, time, f0)
            sure = np.interp(ref_time, time, confidence) >= CONFIDENCE
            voiced = ref_f0 > 0
            use = voiced & sure
            if not use.any():
                print("Skipped (no usable frames):", wav.name)
                continue
            errors = np.abs(1200 * np.log2(guess[use] / ref_f0[use]))
            all_errors.append(errors)
            all_voiced += int(voiced.sum())
            rows.append({"singer": singer, "file": wav.name,
                         **summarise(errors, int(voiced.sum()))})
            print(f"{len(rows):3} {wav.name}", flush=True)

    total = {"singer": "ALL", "file": f"{len(rows)} files",
             **summarise(np.concatenate(all_errors), all_voiced)}
    output = root / "evaluation_results.csv"
    with open(output, "w", newline="") as handle:
        writer = csv.DictWriter(handle, fieldnames=total.keys())
        writer.writeheader()
        writer.writerows(rows + [total])
    print("\nSingers:", len({row["singer"] for row in rows}))
    for name, value in total.items():
        print(f"{name}: {value}")
    print("Saved to", output)


if __name__ == "__main__":
    main(sys.argv[1], int(sys.argv[2]) if len(sys.argv) > 2 else 2)
