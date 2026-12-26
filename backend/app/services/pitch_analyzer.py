"""Runs the pretrained CREPE CNN and summarises its output."""
import threading

import crepe
import numpy as np

from app.services import music
from app.services.audio_processor import SAMPLE_RATE

CONFIDENCE_THRESHOLD = 0.5
MIN_VOICED_FRAMES = 30  # 30 frames of 10 ms = 0.3 seconds
_lock = threading.Lock()


def analyze(audio: np.ndarray, target_note: str) -> dict:
    target = music.note_to_frequency(target_note)
    voiced = np.array([])
    if np.max(np.abs(audio)) >= 0.01:  # skip near-silent recordings
        with _lock:
            _, frequency, confidence, _ = crepe.predict(
                audio, SAMPLE_RATE, model_capacity="full",
                viterbi=True, step_size=10, verbose=0,
            )
        voiced = frequency[confidence >= CONFIDENCE_THRESHOLD]

    result = {
        "target_note": target_note,
        "target_frequency": round(target, 2),
        "voiced_frames": int(len(voiced)),
        "analysis_source": "crepe",
    }
    if len(voiced) < MIN_VOICED_FRAMES:
        result["pitch_status"] = "no_pitch"
        result["feedback"] = "Not enough reliable voiced audio was detected."
        return result

    detected = float(np.median(voiced))
    cents = music.cents_between(detected, target)
    spread = music.stability_cents(voiced)
    result.update(
        detected_note=music.frequency_to_note(detected),
        detected_frequency=round(detected, 2),
        pitch_error_cents=round(cents, 1),
        pitch_status=music.pitch_status(cents),
        stability="stable" if spread <= music.STABLE_CENTS else "unsteady",
        stability_cents=round(spread, 1),
        feedback=music.feedback(cents, spread),
        pitch_trace=[round(float(f), 1) for f in voiced[::5]],
    )
    return result
