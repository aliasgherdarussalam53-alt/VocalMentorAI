"""Note, cents, stability and feedback calculations (no AI here)."""
import math
import re

import numpy as np

NAMES = ["C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B"]

# Initial thresholds. Adjust them after testing with real singing.
# 25 cents is a quarter of a semitone: a practical tolerance for beginners.
ACCURATE_CENTS = 25.0
# Standard deviation of pitch above this counts as unsteady.
STABLE_CENTS = 30.0


def note_to_frequency(note: str) -> float:
    match = re.fullmatch(r"([A-G]#?)([2-6])", note)
    if not match:
        raise ValueError("Target note must look like C4 or F#3 (octaves 2 to 6).")
    midi = NAMES.index(match[1]) + (int(match[2]) + 1) * 12
    return 440.0 * 2 ** ((midi - 69) / 12)


def frequency_to_midi(frequency: float) -> float:
    if not math.isfinite(frequency) or frequency <= 0:
        raise ValueError("Frequency must be positive.")
    return 69 + 12 * math.log2(frequency / 440.0)


def frequency_to_note(frequency: float) -> str:
    midi = round(frequency_to_midi(frequency))
    return f"{NAMES[midi % 12]}{midi // 12 - 1}"


def cents_between(actual: float, target: float) -> float:
    return 1200 * math.log2(actual / target)


def pitch_status(cents: float) -> str:
    if abs(cents) <= ACCURATE_CENTS:
        return "accurate"
    return "sharp" if cents > 0 else "flat"


def stability_cents(frequencies: np.ndarray) -> float:
    return float(np.std(1200 * np.log2(frequencies / np.median(frequencies))))


def feedback(cents: float, spread: float) -> str:
    status = pitch_status(cents)
    if status == "accurate":
        text = "Your note is close to the target."
    else:
        amount = "slightly " if abs(cents) <= 50 else ""
        text = f"Your pitch is {amount}{status}."
    if spread > STABLE_CENTS:
        text += " Try holding the note more steadily."
    return text
