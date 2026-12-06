"""Small client for the payment service REST API, used by the Streamlit demo."""

from __future__ import annotations

import threading
import time
from collections.abc import Callable, Iterator
from concurrent.futures import ThreadPoolExecutor
from dataclasses import dataclass, field

import requests

FINAL_STATUSES = {"SUCCEEDED", "FAILED"}


@dataclass
class ApiResult:
    status: int
    body: dict | None
    headers: dict = field(default_factory=dict)
    elapsed_ms: float = 0.0

    @property
    def ok(self) -> bool:
        return 200 <= self.status < 300

    @property
    def replayed(self) -> bool:
        return self.headers.get("Idempotent-Replayed") == "true"

    @property
    def error(self) -> str | None:
        if self.ok:
            return None
        if self.status == 0:
            return "UNREACHABLE"
        return (self.body or {}).get("error")

    @property
    def outcome(self) -> str | None:
        """Payment status for a successful call, otherwise the error code."""
        if self.ok:
            return (self.body or {}).get("status")
        return self.error


@dataclass
class StatusChange:
    elapsed_ms: float
    payment: dict


class PaymentsApi:
    def __init__(
        self,
        base_url: str,
        api_key: str,
        timeout: float = 5.0,
        sleep: Callable[[float], None] = time.sleep,
        monotonic: Callable[[], float] = time.monotonic,
    ):
        self.base_url = base_url.rstrip("/")
        self.api_key = api_key
        self.timeout = timeout
        self.session = requests.Session()
        self._sleep = sleep
        self._monotonic = monotonic

    def _headers(self, idempotency_key: str | None = None) -> dict:
        headers = {"Authorization": f"Bearer {self.api_key}"}
        if idempotency_key is not None:
            headers["Idempotency-Key"] = idempotency_key
        return headers

    def _call(self, method: str, path: str, session: requests.Session | None = None, **kwargs) -> ApiResult:
        started = time.perf_counter()
        try:
            response = (session or self.session).request(
                method, f"{self.base_url}{path}", timeout=self.timeout, **kwargs
            )
        except requests.RequestException:
            return ApiResult(status=0, body=None, elapsed_ms=(time.perf_counter() - started) * 1000)
        try:
            body = response.json()
        except ValueError:
            body = None
        return ApiResult(
            status=response.status_code,
            body=body,
            headers=dict(response.headers),
            elapsed_ms=(time.perf_counter() - started) * 1000,
        )

    def health(self) -> str:
        result = self._call("GET", "/actuator/health")
        if result.status == 0:
            return "UNREACHABLE"
        return (result.body or {}).get("status", "UNKNOWN")

    def create_payment(self, amount: int, currency: str, idempotency_key: str,
                       session: requests.Session | None = None) -> ApiResult:
        return self._call(
            "POST",
            "/payments",
            session=session,
            json={"amount": amount, "currency": currency},
            headers=self._headers(idempotency_key),
        )

    def get_payment(self, payment_id: str) -> ApiResult:
        return self._call("GET", f"/payments/{payment_id}", headers=self._headers())

    def list_payments(self, status: str | None = None, size: int = 20) -> ApiResult:
        params: dict = {"size": size}
        if status:
            params["status"] = status
        return self._call("GET", "/payments", params=params, headers=self._headers())

    def watch_payment(self, payment_id: str, interval: float = 0.1, timeout: float = 10.0) -> Iterator[StatusChange]:
        """Polls a payment and yields each status change until it is final or the timeout passes."""
        started = self._monotonic()
        last_status = None
        while True:
            elapsed = self._monotonic() - started
            result = self.get_payment(payment_id)
            if result.ok and result.body:
                status = result.body.get("status")
                if status != last_status:
                    last_status = status
                    yield StatusChange(elapsed_ms=elapsed * 1000, payment=result.body)
                if status in FINAL_STATUSES:
                    return
            if elapsed >= timeout:
                return
            self._sleep(interval)

    def create_concurrently(self, count: int, amount: int, currency: str, idempotency_key: str) -> list[ApiResult]:
        """Sends `count` identical requests at the same moment, each on its own connection."""
        barrier = threading.Barrier(count)

        def send(_: int) -> ApiResult:
            with requests.Session() as session:
                barrier.wait()
                return self.create_payment(amount, currency, idempotency_key, session=session)

        with ThreadPoolExecutor(max_workers=count) as pool:
            return list(pool.map(send, range(count)))
