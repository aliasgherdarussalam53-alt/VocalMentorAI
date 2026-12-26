import logging

from fastapi import FastAPI, File, Form, HTTPException, UploadFile
from pydantic import BaseModel

from app.database.sessions import SqliteSessionStore
from app.services import music, pitch_analyzer
from app.services.audio_processor import MAX_BYTES, AudioError, load_wav

app = FastAPI(title="VocalMentor AI API", version="0.3.0")


def get_store() -> SqliteSessionStore:
    return SqliteSessionStore()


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
    session_id: str | None = None
    created_at: str | None = None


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
    result = pitch_analyzer.analyze(samples, target_note)
    if result["pitch_status"] == "no_pitch":
        return result
    try:
        return get_store().save(result)
    except Exception:
        logging.exception("Could not save the practice session")
        return result


@app.get("/sessions", response_model=list[Analysis])
def list_sessions():
    return get_store().list()


@app.get("/sessions/{session_id}", response_model=Analysis)
def get_session(session_id: str):
    session = get_store().get(session_id)
    if session is None:
        raise HTTPException(status_code=404, detail="Session not found.")
    return session
