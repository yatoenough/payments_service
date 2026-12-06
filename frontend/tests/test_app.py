from pathlib import Path

import pytest
import responses
from streamlit.testing.v1 import AppTest

APP = str(Path(__file__).parent.parent / "app.py")


@pytest.fixture
def unreachable_api(monkeypatch):
    monkeypatch.setenv("API_URL", "http://127.0.0.1:9")
    monkeypatch.setenv("DEMO_API_KEY", "sk_test")


def run_app() -> AppTest:
    return AppTest.from_file(APP, default_timeout=10).run()


def test_renders_without_errors_when_api_is_down(unreachable_api):
    at = run_app()

    assert not at.exception
    assert at.title[0].value == "Payment Service Demo"


def test_shows_api_unreachable_in_sidebar(unreachable_api):
    at = run_app()

    assert any("UNREACHABLE" in m.value for m in at.sidebar.markdown)


def test_has_a_tab_for_each_demo(unreachable_api):
    at = run_app()

    assert [t.label for t in at.tabs] == ["Create and track", "Idempotency", "Concurrency", "Live board"]


def test_settings_come_from_environment(unreachable_api):
    at = run_app()

    assert at.sidebar.text_input(key="api_url").value == "http://127.0.0.1:9"
    assert at.sidebar.text_input(key="api_key").value == "sk_test"


def test_warns_when_no_api_key(monkeypatch):
    monkeypatch.setenv("API_URL", "http://127.0.0.1:9")
    monkeypatch.delenv("DEMO_API_KEY", raising=False)

    at = run_app()

    assert not at.exception
    assert any("API key" in w.value for w in at.sidebar.warning)


@responses.activate
def test_healthy_api_is_shown_green(monkeypatch):
    monkeypatch.setenv("API_URL", "http://api.test")
    monkeypatch.setenv("DEMO_API_KEY", "sk_test")
    responses.get("http://api.test/actuator/health", json={"status": "UP"})
    responses.get("http://api.test/payments", json={"content": [], "totalElements": 0})

    at = run_app()

    assert not at.exception
    assert any(":green[**UP**]" in m.value for m in at.sidebar.markdown)
