import io

import numpy as np
import pytest
import soundfile as sf
from fastapi.testclient import TestClient

from app.main import app
from app.services import music

client = TestClient(app)


def wav(samples, rate=16000):
    buffer = io.BytesIO()
    sf.write(buffer, samples, rate, format="WAV", subtype="PCM_16")
    return buffer.getvalue()


def tone(frequency, rate=16000, seconds=1.5):
    time = np.arange(int(rate * seconds)) / rate
    return 0.5 * np.sin(2 * np.pi * frequency * time)


def post(data, note="A4"):
    return client.post("/analyze", files={"audio": ("a.wav", data, "audio/wav")},
                       data={"target_note": note})


def test_note_maths():
    assert music.note_to_frequency("A4") == 440
    assert music.note_to_frequency("C4") == pytest.approx(261.63, abs=0.01)
    assert music.frequency_to_midi(440) == 69
    assert music.frequency_to_note(261.63) == "C4"
    assert music.cents_between(430, 440) == pytest.approx(-39.8, abs=0.1)


def test_classification_stability_and_feedback():
    assert music.pitch_status(40) == "sharp"
    assert music.pitch_status(-40) == "flat"
    assert music.pitch_status(10) == "accurate"
    assert music.stability_cents(np.full(50, 440.0)) == 0
    assert "steadily" in music.feedback(0, 80)


@pytest.mark.parametrize("data", [b"", b"not audio", wav(tone(440, seconds=0.1))])
def test_bad_audio_is_rejected(data):
    assert post(data).status_code == 400


def test_bad_note_is_rejected():
    assert post(wav(tone(440)), "H9").status_code == 400


def test_silence_has_no_pitch():
    body = post(wav(np.zeros(16000))).json()
    assert body["pitch_status"] == "no_pitch"
    assert body["detected_note"] is None


@pytest.mark.parametrize("rate", [16000, 44100])
def test_real_crepe_on_flat_tone(rate):
    body = post(wav(tone(430, rate), rate)).json()
    assert body["detected_note"] == "A4"
    assert body["pitch_status"] == "flat"
    assert body["detected_frequency"] == pytest.approx(430, abs=2)
