"""Reads and validates an uploaded WAV file."""
import io
from math import gcd

import numpy as np
import soundfile as sf
from scipy.signal import resample_poly

SAMPLE_RATE = 16000
MAX_BYTES = 2 * 1024 * 1024
MIN_SECONDS = 0.5
MAX_SECONDS = 16.0


class AudioError(ValueError):
    pass


def load_wav(data: bytes) -> np.ndarray:
    if not data:
        raise AudioError("The audio file is empty.")
    if len(data) > MAX_BYTES:
        raise AudioError("The audio file is too large (2 MB maximum).")
    try:
        with sf.SoundFile(io.BytesIO(data)) as wav:
            if wav.format != "WAV":
                raise AudioError("Only WAV files are supported.")
            rate = wav.samplerate
            if not 8000 <= rate <= 48000:
                raise AudioError("The sample rate must be 8000 to 48000 Hz.")
            seconds = wav.frames / rate
            if not MIN_SECONDS <= seconds <= MAX_SECONDS:
                raise AudioError("Record between 0.5 and 15 seconds.")
            samples = wav.read(dtype="float32", always_2d=True)
    except sf.LibsndfileError as error:
        raise AudioError("The file is not a readable WAV file.") from error

    mono = samples.mean(axis=1)
    if rate != SAMPLE_RATE:
        divisor = gcd(rate, SAMPLE_RATE)
        mono = resample_poly(mono, SAMPLE_RATE // divisor, rate // divisor)
    return mono.astype(np.float32)
