from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from pydantic import BaseModel

from app.services import music, pitch_analyzer
from app.services.audio_processor import MAX_BYTES, AudioError, load_wav

app = FastAPI(title="VocalMentor AI API", version="0.2.0")


class Analysis(BaseModel):
    target_note: str
    target_frequency: float
    detected_note: str | None = None
    detected_frequency: float | None = None
    pitch_error_cents: float | None = None
    pitch_status: str
    stability: str | None = None
    stability_cents: float | None = None
    feedback: str
    voiced_frames: int
    pitch_trace: list[float] = []
    analysis_source: str


@app.get("/health")
def health() -> dict[str, str]:
    """Tells the caller that the server is running."""
    return {"status": "ok"}


@app.post("/analyze", response_model=Analysis)
def analyze(audio: UploadFile = File(...), target_note: str = Form(...)):
    try:
        music.note_to_frequency(target_note)
        samples = load_wav(audio.file.read(MAX_BYTES + 1))
    except (AudioError, ValueError) as error:
        raise HTTPException(status_code=400, detail=str(error)) from error
    return pitch_analyzer.analyze(samples, target_note)
