import pandas as pd

import build_snapshot as b


def row(sym, series, isin="INE041025011", name="EMBASSY OFFICE PARKS REIT"):
    return {"TckrSymb": sym, "SctySrs": series, "ISIN": isin, "FinInstrmNm": name, "FinInstrmTp": "STK",
            "FinInstrmId": "542602", "ClsPric": "400", "OpnPric": "399", "HghPric": "401", "LwPric": "398", "TtlTradgVol": "5"}


def test_add_trusts_by_series():
    stocks = {"TCS": {"name": "TCS"}}
    rows = [row("EMBASSY", "RR"), row("PGINVIT", "IV", "INE0GGX23010"), row("TCS", "EQ"), row("OTHER", "EQ")]
    assert b.add_trusts(stocks, rows) == 2
    assert stocks["EMBASSY"]["type"] == "REIT" and stocks["EMBASSY"]["yahooAlt"] == "EMBASSY-RR.NS"
    assert stocks["PGINVIT"]["type"] == "InvIT" and stocks["PGINVIT"]["sector"] == "InvIT"
    assert "OTHER" not in stocks


def test_keeps_the_yahoo_name_with_more_history():
    one = pd.DataFrame({"Close": [1.0]}, index=pd.to_datetime(["2026-12-24"]))
    two = pd.DataFrame({"Close": [1.0, 2.0]}, index=pd.to_datetime(["2026-12-23", "2026-12-24"]))
    universe = {"A": {"yahoo": "A.NS", "yahooAlt": "A-RR.NS"}, "B": {"yahoo": "B.NS", "yahooAlt": "B-IV.NS"}}
    b.settle_trust_tickers(universe, {"A-RR.NS": two, "B.NS": two, "B-IV.NS": one})
    assert universe["A"]["yahoo"] == "A-RR.NS" and universe["B"]["yahoo"] == "B.NS"
    assert "yahooAlt" not in universe["A"]


def test_bse_listing_adds_code_to_trust():
    stocks = {"EMBASSY": {"isin": "INE041025011", "type": "REIT", "exchanges": ["NSE"]}}
    assert b.merge_bse(stocks, [row("EMBASSY", "IF")]) == 0
    assert stocks["EMBASSY"]["bseCode"] == "542602" and "BSE" in stocks["EMBASSY"]["exchanges"]


def test_trust_bars_come_from_the_exchange():
    assert "EMBASSY.NS" in b.bars_from_bhavcopy([row("EMBASSY", "RR")], ".NS", b.NSE_SERIES)


def test_trailing_yield_counts_only_the_last_year():
    import datetime as dt

    payouts = pd.Series([6.0, 6.0, 6.0, 6.0, 9.0], index=pd.to_datetime(["2026-02-10", "2026-05-10", "2026-08-10", "2026-11-10", "2025-11-01"]))
    assert b.trailing_yield(payouts, 400.0, dt.date(2026, 12, 24)) == 6.0
    assert b.trailing_yield(payouts, 0.0, dt.date(2026, 12, 24)) is None
    assert b.trailing_yield(pd.Series(dtype=float), 400.0, dt.date(2026, 12, 24)) is None
    assert b.trailing_yield(pd.Series([500.0], index=pd.to_datetime(["2026-11-10"])), 400.0, dt.date(2026, 12, 24)) is None
