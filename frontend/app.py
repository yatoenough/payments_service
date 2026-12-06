"""Streamlit demo for the payment service: create payments, watch them settle, and try idempotency."""

import os
import uuid
from collections import Counter

import pandas as pd
import streamlit as st

from payments_api import FINAL_STATUSES, ApiResult, PaymentsApi

CURRENCIES = ["USD", "EUR", "GBP", "PLN", "UAH", "JPY"]
STATUS_COLORS = {"PENDING": "orange", "SUCCEEDED": "green", "FAILED": "red", "UP": "green"}
CELL_COLORS = {"PENDING": "#b8860b", "SUCCEEDED": "#2e8b57", "FAILED": "#c0392b"}

st.set_page_config(page_title="Payment Service Demo", layout="wide")


def status_badge(status: str | None) -> str:
    return f":{STATUS_COLORS.get(status or '', 'gray')}[**{status}**]"


def short(payment_id: str | None) -> str:
    return (payment_id or "")[:8]


def show_result(result: ApiResult) -> None:
    replay = "  |  `Idempotent-Replayed: true`" if result.replayed else ""
    st.markdown(f"HTTP **{result.status or 'n/a'}** in {result.elapsed_ms:.0f} ms{replay}")
    if result.status == 0:
        st.error("The API is unreachable. Check the API URL in the sidebar.")
    elif not result.ok:
        body = result.body or {}
        st.error(f"{body.get('error', 'ERROR')}: {body.get('message', '')}")
    if result.body is not None:
        with st.expander("Response body"):
            st.json(result.body)


# ---------------------------------------------------------------- sidebar

with st.sidebar:
    st.header("Settings")
    api_url = st.text_input("API URL", value=os.environ.get("API_URL", "http://localhost:8080"), key="api_url")
    api_key = st.text_input("API key", value=os.environ.get("DEMO_API_KEY", ""), type="password", key="api_key")
    api = PaymentsApi(api_url, api_key, timeout=3)

    health = api.health()
    st.markdown(f"API health: {status_badge(health) if health == 'UP' else f':red[**{health}**]'}")
    if not api_key:
        st.warning("Set an API key (the DEMO_API_KEY of the service) to use the demo.")
    st.caption(
        "Every request is authenticated with `Authorization: Bearer <key>`. "
        "You only see payments of the client that owns the key."
    )

st.title("Payment Service Demo")
st.caption(
    "Payments are created as PENDING and charged in the background by a simulated processor "
    "with random latency and occasional declines."
)

create_tab, idempotency_tab, concurrency_tab, board_tab = st.tabs(
    ["Create and track", "Idempotency", "Concurrency", "Live board"]
)

# ---------------------------------------------------------------- create and track

with create_tab:
    st.subheader("Create a payment and watch its status change")
    st.markdown(
        "`POST /payments` returns immediately with status PENDING. After the transaction commits, a worker "
        "charges the payment and moves it to SUCCEEDED or FAILED. This page polls `GET /payments/{id}` "
        "and records every status change."
    )
    with st.form("create"):
        left, right = st.columns(2)
        amount = left.number_input("Amount (minor units)", min_value=1, value=1000, step=100)
        currency = right.selectbox("Currency", CURRENCIES)
        submitted = st.form_submit_button("Create payment", type="primary")

    if submitted:
        result = api.create_payment(int(amount), currency, str(uuid.uuid4()))
        show_result(result)
        if result.ok:
            payment_id = result.body["id"]
            changes = []
            with st.status("Waiting for the processor...", expanded=True) as box:
                for change in api.watch_payment(payment_id, interval=0.1, timeout=15):
                    payment = change.payment
                    reason = f" ({payment['failureReason']})" if payment.get("failureReason") else ""
                    line = f"+{change.elapsed_ms:,.0f} ms  {status_badge(payment['status'])}{reason}"
                    changes.append(line)
                    st.markdown(line)
                final = payment["status"]
                if final in FINAL_STATUSES:
                    box.update(label=f"Payment {short(payment_id)} {final}",
                               state="complete" if final == "SUCCEEDED" else "error")
                else:
                    box.update(label="Still pending, the recovery job will pick it up", state="running")
            st.session_state["last_tracked"] = {"id": payment_id, "final": final, "changes": changes}
    elif "last_tracked" in st.session_state:
        tracked = st.session_state["last_tracked"]
        st.markdown(f"Last tracked payment `{short(tracked['id'])}`: {status_badge(tracked['final'])}")
        for line in tracked["changes"]:
            st.markdown(line)

# ---------------------------------------------------------------- idempotency

with idempotency_tab:
    st.subheader("Retry safely with an Idempotency-Key")
    st.markdown(
        "- First request with a key creates a payment (**201**).\n"
        "- The same key and payload again returns the original response with `Idempotent-Replayed: true`. "
        "No second payment is created.\n"
        "- The same key with a different payload is rejected with **422** `IDEMPOTENCY_KEY_REUSED`."
    )

    def new_key() -> None:
        st.session_state["idem_key"] = f"demo-{uuid.uuid4().hex[:8]}"

    if "idem_key" not in st.session_state:
        new_key()
    st.session_state.setdefault("idem_history", [])

    key_col, amount_col, currency_col = st.columns([2, 1, 1])
    idem_key = key_col.text_input("Idempotency-Key", key="idem_key")
    idem_amount = amount_col.number_input("Amount", min_value=1, value=500, step=100, key="idem_amount")
    idem_currency = currency_col.selectbox("Currency", CURRENCIES, key="idem_currency")

    send_col, change_col, new_col, clear_col = st.columns(4)
    send = send_col.button("Send request", type="primary")
    send_changed = change_col.button("Send with a different amount")
    new_col.button("New key", on_click=new_key)
    if clear_col.button("Clear history"):
        st.session_state["idem_history"] = []

    if send or send_changed:
        amount_sent = int(idem_amount) + (1 if send_changed else 0)
        result = api.create_payment(amount_sent, idem_currency, idem_key)
        body = result.body or {}
        st.session_state["idem_history"].append({
            "attempt": len(st.session_state["idem_history"]) + 1,
            "key": idem_key,
            "amount": amount_sent,
            "http": result.status,
            "replayed": result.replayed,
            "payment": short(body.get("id")),
            "outcome": result.outcome,
        })
        show_result(result)

    if st.session_state["idem_history"]:
        st.dataframe(pd.DataFrame(st.session_state["idem_history"]), hide_index=True, width="stretch")

# ---------------------------------------------------------------- concurrency

with concurrency_tab:
    st.subheader("Simultaneous duplicates create exactly one payment")
    st.markdown(
        "Sends N identical requests with the same Idempotency-Key at the same moment, each on its own "
        "connection. The database lets one of them create the payment; the others wait for it and get the replay."
    )
    count_col, amount_col = st.columns(2)
    count = count_col.slider("Simultaneous requests", min_value=2, max_value=30, value=10)
    race_amount = amount_col.number_input("Amount", min_value=1, value=700, step=100, key="race_amount")

    if st.button("Fire requests", type="primary"):
        results = api.create_concurrently(count, int(race_amount), "USD", f"race-{uuid.uuid4().hex[:8]}")
        ids = {(r.body or {}).get("id") for r in results if r.ok}
        statuses = Counter(r.status for r in results)

        sent, distinct, replays, codes = st.columns(4)
        sent.metric("Requests sent", len(results))
        distinct.metric("Payments created", len(ids))
        replays.metric("Replayed responses", sum(r.replayed for r in results))
        codes.metric("HTTP statuses", ", ".join(f"{code} x{n}" for code, n in sorted(statuses.items())))

        if len(ids) == 1 and all(r.ok for r in results):
            st.success(f"All {len(results)} requests returned the same payment `{short(next(iter(ids)))}`.")
        elif any(r.status == 0 for r in results):
            st.error("The API is unreachable. Check the API URL in the sidebar.")
        else:
            st.warning("Unexpected result, see the table below.")

        st.dataframe(pd.DataFrame([{
            "request": i + 1,
            "http": r.status,
            "replayed": r.replayed,
            "payment": short((r.body or {}).get("id")),
            "latency ms": round(r.elapsed_ms),
        } for i, r in enumerate(results)]), hide_index=True, width="stretch")

# ---------------------------------------------------------------- live board

with board_tab:
    st.subheader("Watch payments settle in real time")
    st.markdown("Create a batch of payments and watch them move from PENDING to SUCCEEDED or FAILED.")

    batch_col, refresh_col = st.columns(2)
    batch_size = batch_col.number_input("Batch size", min_value=1, max_value=50, value=10)
    auto_refresh = refresh_col.toggle("Auto-refresh every second", value=True)

    if st.button("Create batch", type="primary"):
        created = [api.create_payment(int(batch_size) * 100 + i, "USD", str(uuid.uuid4())) for i in range(batch_size)]
        st.session_state["batch_ids"] = {r.body["id"] for r in created if r.ok}
        failed_requests = sum(not r.ok for r in created)
        if failed_requests:
            st.error(f"{failed_requests} of {len(created)} requests failed.")

    def render_board() -> None:
        result = api.list_payments(size=50)
        if not result.ok:
            show_result(result)
            return
        payments = result.body.get("content", [])
        batch_ids = st.session_state.get("batch_ids", set())

        if batch_ids:
            batch = [p for p in payments if p["id"] in batch_ids]
            done = sum(p["status"] in FINAL_STATUSES for p in batch)
            st.progress(done / len(batch_ids), text=f"Batch: {done} of {len(batch_ids)} settled")

        counts = Counter(p["status"] for p in payments)
        pending, succeeded, failed = st.columns(3)
        pending.metric("Pending", counts["PENDING"])
        succeeded.metric("Succeeded", counts["SUCCEEDED"])
        failed.metric("Failed", counts["FAILED"])

        if not payments:
            st.info("No payments yet.")
            return
        frame = pd.DataFrame([{
            "payment": short(p["id"]),
            "in batch": p["id"] in batch_ids,
            "amount": p["amount"],
            "currency": p["currency"],
            "status": p["status"],
            "failure reason": p.get("failureReason") or "",
            "created": p["createdAt"],
            "updated": p["updatedAt"],
        } for p in payments])
        styled = frame.style.map(lambda s: f"color: {CELL_COLORS.get(s, 'inherit')}; font-weight: bold",
                                 subset=["status"])
        st.dataframe(styled, hide_index=True, width="stretch")
        st.caption(f"Latest {len(payments)} of {result.body.get('totalElements', len(payments))} payments.")

    st.fragment(run_every=1.0 if auto_refresh else None)(render_board)()
