import pytest


@pytest.fixture(autouse=True)
def temporary_data(tmp_path, monkeypatch):
    """Tests never touch the real practice history."""
    monkeypatch.setenv("DATA_DIR", str(tmp_path))
