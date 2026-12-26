"""Smoke test: proves CREPE loads and runs. NOT a singing accuracy test."""
import crepe
import numpy as np

SAMPLE_RATE = 16000
time = np.arange(SAMPLE_RATE * 2) / SAMPLE_RATE
tone = (0.5 * np.sin(2 * np.pi * 440.0 * time)).astype(np.float32)

_, frequency, confidence, _ = crepe.predict(
    tone, SAMPLE_RATE, model_capacity="full", viterbi=True, verbose=0
)
print(f"Expected 440.0 Hz, CREPE says {np.median(frequency[confidence > 0.5]):.2f} Hz")
