import sys
import types

import pandas as pd
import pytest

import build_snapshot as b

INFO = {"financialCurrency": "USD", "totalRevenue": 15e9, "trailingEps": 70.0, "bookValue": 226.0, "marketCap": 4.5e12}


def fake_yahoo(monkeypatch, latest_revenue, rate=90.0):
    income = pd.DataFrame({pd.Timestamp("2026-03-31"): [latest_revenue]}, index=["Total Revenue"])
    company = types.SimpleNamespace(info=INFO, income_stmt=income, balance_sheet=None, cashflow=None)
    monkeypatch.setitem(sys.modules, "yfinance", types.SimpleNamespace(Ticker=lambda _t: company))
    monkeypatch.setattr(b, "to_inr", lambda _c: rate)


def test_company_totals_are_converted_but_per_share_figures_are_already_rupees(monkeypatch):
    fake_yahoo(monkeypatch, 14.5e9)
    rec = b.fetch_fundamentals("INFY.NS")
    assert rec["f"]["revenue"] == pytest.approx(135000)
    assert rec["f"]["eps"] == 70.0 and rec["f"]["bookValue"] == 226.0
    assert rec["fin"][0]["revenue"] == pytest.approx(130500)


def test_statements_already_in_rupees_are_not_converted_again(monkeypatch):
    fake_yahoo(monkeypatch, 1.305e12)
    assert b.fetch_fundamentals("HCLTECH.NS")["fin"][0]["revenue"] == pytest.approx(130500)


def test_no_exchange_rate_is_never_saved_as_rupees(monkeypatch):
    fake_yahoo(monkeypatch, 14.5e9, rate=float("nan"))
    with pytest.raises(b.NoCompanyData):
        b.fetch_fundamentals("INFY.NS")


def test_wrongly_converted_entries_are_refetched_first():
    good = {"f": {"pe": 15.5, "eps": 70.0, "mcap": 450000.0, "shares": 415.0}, "fetched": "2026-11-01"}
    bad = {"f": {**good["f"], "eps": 6908.0}, "fetched": "2026-12-20"}
    assert b.refresh_priority(bad) < b.refresh_priority(good)
