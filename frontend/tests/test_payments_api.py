import threading

import pytest
import requests
import responses
from responses import matchers

from payments_api import FINAL_STATUSES, ApiResult, PaymentsApi

BASE = "http://api.test"
KEY = "sk_test"


def payment(status, reason=None, pid="p1"):
    return {
        "id": pid,
        "amount": 100,
        "currency": "USD",
        "status": status,
        "failureReason": reason,
        "createdAt": "2026-12-06T10:00:00Z",
        "updatedAt": "2026-12-06T10:00:00Z",
    }


@pytest.fixture
def api():
    return PaymentsApi(BASE, KEY, sleep=lambda seconds: None)


@responses.activate
def test_create_sends_auth_and_idempotency_headers(api):
    responses.post(
        f"{BASE}/payments",
        json=payment("PENDING"),
        status=201,
        match=[
            matchers.header_matcher({"Authorization": f"Bearer {KEY}", "Idempotency-Key": "k1"}),
            matchers.json_params_matcher({"amount": 100, "currency": "USD"}),
        ],
    )

    result = api.create_payment(100, "USD", "k1")

    assert result.status == 201
    assert result.body["status"] == "PENDING"
    assert result.ok
    assert not result.replayed


@responses.activate
def test_replay_header_is_detected(api):
    responses.post(f"{BASE}/payments", json=payment("PENDING"), status=201,
                   headers={"Idempotent-Replayed": "true"})

    assert api.create_payment(100, "USD", "k1").replayed


@responses.activate
def test_error_response_is_returned_not_raised(api):
    responses.post(f"{BASE}/payments", status=422,
                   json={"status": 422, "error": "IDEMPOTENCY_KEY_REUSED", "message": "reused"})

    result = api.create_payment(100, "USD", "k1")

    assert not result.ok
    assert result.status == 422
    assert result.error == "IDEMPOTENCY_KEY_REUSED"


@responses.activate
def test_list_passes_filters(api):
    responses.get(f"{BASE}/payments", json={"content": [], "totalElements": 0},
                  match=[matchers.query_param_matcher({"status": "FAILED", "size": "50"})])

    assert api.list_payments(status="FAILED", size=50).ok


@responses.activate
def test_list_omits_empty_status(api):
    responses.get(f"{BASE}/payments", json={"content": []},
                  match=[matchers.query_param_matcher({"size": "20"})])

    assert api.list_payments().ok


@responses.activate
def test_health_reports_status(api):
    responses.get(f"{BASE}/actuator/health", json={"status": "UP"})

    assert api.health() == "UP"


def test_health_reports_unreachable_api():
    api = PaymentsApi("http://127.0.0.1:9", KEY, timeout=0.5)

    assert api.health() == "UNREACHABLE"


@responses.activate
def test_watch_yields_only_status_changes_until_final(api):
    for status in ["PENDING", "PENDING", "PENDING", "SUCCEEDED"]:
        responses.get(f"{BASE}/payments/p1", json=payment(status))

    changes = list(api.watch_payment("p1"))

    assert [c.payment["status"] for c in changes] == ["PENDING", "SUCCEEDED"]
    assert changes[0].elapsed_ms <= changes[1].elapsed_ms


@responses.activate
def test_watch_stops_after_timeout(api):
    responses.get(f"{BASE}/payments/p1", json=payment("PENDING"))
    clock = iter(range(0, 100))
    api = PaymentsApi(BASE, KEY, sleep=lambda s: None, monotonic=lambda: next(clock))

    changes = list(api.watch_payment("p1", timeout=5))

    assert [c.payment["status"] for c in changes] == ["PENDING"]


def test_final_statuses():
    assert FINAL_STATUSES == {"SUCCEEDED", "FAILED"}


@responses.activate
def test_concurrent_create_sends_all_requests_with_same_key(api):
    seen_keys = []
    lock = threading.Lock()

    def callback(request):
        with lock:
            seen_keys.append(request.headers["Idempotency-Key"])
            replayed = len(seen_keys) > 1
        headers = {"Idempotent-Replayed": "true"} if replayed else {}
        return 201, headers, '{"id": "p1", "status": "PENDING"}'

    responses.add_callback(responses.POST, f"{BASE}/payments", callback=callback)

    results = api.create_concurrently(5, 100, "USD", "race")

    assert len(results) == 5
    assert set(seen_keys) == {"race"}
    assert sum(r.replayed for r in results) == 4
    assert {r.body["id"] for r in results} == {"p1"}


def test_connection_errors_become_results():
    api = PaymentsApi("http://127.0.0.1:9", KEY, timeout=0.5)

    result = api.get_payment("p1")

    assert not result.ok
    assert result.status == 0
    assert result.error == "UNREACHABLE"


def test_session_is_reused():
    assert isinstance(PaymentsApi(BASE, KEY).session, requests.Session)


def test_outcome_is_payment_status_for_success():
    result = ApiResult(status=201, body=payment("PENDING"))

    assert result.outcome == "PENDING"


def test_outcome_is_error_code_for_error_response():
    result = ApiResult(status=422, body={"status": 422, "error": "IDEMPOTENCY_KEY_REUSED"})

    assert result.outcome == "IDEMPOTENCY_KEY_REUSED"


def test_outcome_for_unreachable_api():
    assert ApiResult(status=0, body=None).outcome == "UNREACHABLE"
