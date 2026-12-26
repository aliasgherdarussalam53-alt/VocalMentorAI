from fastapi.testclient import TestClient

from app.main import app
from tests.test_analyze import post, tone, wav

client = TestClient(app)


def test_analysis_is_saved_and_can_be_read():
    assert client.get("/sessions").json() == []
    created = post(wav(tone(440))).json()
    assert created["session_id"]
    assert client.get("/sessions").json()[0]["session_id"] == created["session_id"]
    assert client.get(f"/sessions/{created['session_id']}").json()["target_note"] == "A4"


def test_unknown_session():
    assert client.get("/sessions/nothing").status_code == 404
