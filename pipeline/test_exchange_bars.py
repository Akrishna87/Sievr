import csv
import datetime as dt
import io
import sys
import types

import pandas as pd

import build_snapshot as b

NSE = """TradDt,BizDt,Sgmt,Src,FinInstrmTp,FinInstrmId,ISIN,TckrSymb,SctySrs,OpnPric,HghPric,LwPric,ClsPric,TtlTradgVol
2026-12-24,2026-12-24,CM,NSE,STK,2885,INE002A01018,RELIANCE,EQ,1500.0,1520.5,1490.0,1512.35,1234567
2026-12-24,2026-12-24,CM,NSE,STK,2885,INE002A01018,RELIANCE,BL,1400.0,1400.0,1400.0,1400.0,10
2026-12-24,2026-12-24,CM,NSE,STK,1,INF204KB14I2,NIFTYBEES,EQ,280.0,282.0,279.5,281.2,9999
2026-12-24,2026-12-24,FO,NSE,FUT,9,,RELIANCE,,1.0,1.0,1.0,1.0,1
"""

IDX = """Index Name,Index Date,Open Index Value,High Index Value,Low Index Value,Closing Index Value,Points Change,Change(%),Volume
Nifty 50,24-12-2026,25900.1,26010.5,25850.0,25987.65,80.2,0.31,300000000
Nifty Bank,24-12-2026,64500,64800,64300,64700.4,100,0.15,-
Nifty IT,24-12-2026,1,1,1,1,0,0,0
"""


def rows(text):
    return list(csv.DictReader(io.StringIO(text)))


def test_nse_bhavcopy_prefers_eq_series_and_skips_derivatives():
    bars = b.bars_from_bhavcopy(rows(NSE), ".NS", b.NSE_SERIES)
    assert bars["RELIANCE.NS"] == (1500.0, 1520.5, 1490.0, 1512.35, 1234567.0)
    assert bars["NIFTYBEES.NS"][3] == 281.2
    assert len(bars) == 2


def test_index_file():
    bars = b.index_bars(rows(IDX))
    assert bars["NIFTY 50"][3] == 25987.65
    assert bars["NIFTY BANK"][4] == 0.0
    assert "NIFTY 500" not in bars


def test_fill_appends_only_missing_day():
    idx = pd.to_datetime(["2026-12-22", "2026-12-23"])
    behind = pd.DataFrame({"Open": [1, 2], "High": [1, 2], "Low": [1, 2], "Close": [1.0, 2.0], "Volume": [10, 20]}, index=idx)
    current = pd.DataFrame({"Open": [3], "High": [3], "Low": [3], "Close": [3.0], "Volume": [30]}, index=pd.to_datetime(["2026-12-24"]))
    frames = {"A.NS": behind, "B.NS": current, "C.NS": behind.copy()}
    bars = {"A.NS": (5.0, 6.0, 4.0, 5.5, 100.0), "B.NS": (9.0, 9.0, 9.0, 9.0, 9.0)}
    assert b.fill_session(frames, bars, dt.date(2026, 12, 24)) == 1
    assert frames["A.NS"].index[-1].date() == dt.date(2026, 12, 24)
    assert frames["A.NS"]["Close"].iloc[-1] == 5.5
    assert frames["B.NS"]["Close"].iloc[-1] == 3.0      # Yahoo already had it: untouched
    assert len(frames["C.NS"]) == 2                     # no exchange bar: left as is


def test_filled_series_passes_the_cutoff_and_aligns():
    idx = pd.to_datetime(["2026-12-22", "2026-12-23"])
    nifty = pd.DataFrame({"Open": [1, 2], "High": [1, 2], "Low": [1, 2], "Close": [100.0, 101.0], "Volume": [0, 0]}, index=idx)
    bench = {"NIFTY 50": nifty}
    b.fill_session(bench, b.index_bars(rows(IDX)), dt.date(2026, 12, 24))
    capped = b.cap_to(bench, dt.date(2026, 12, 24))
    assert capped["NIFTY 50"].index[-1].date() == dt.date(2026, 12, 24)
    assert capped["NIFTY 50"]["Close"].iloc[-1] == 25987.65


def test_session_coverage():
    day = dt.date(2026, 12, 24)
    have = pd.DataFrame({"Close": [1.0]}, index=pd.to_datetime(["2026-12-24"]))
    behind = pd.DataFrame({"Close": [1.0]}, index=pd.to_datetime(["2026-12-23"]))
    assert b.session_coverage({"A": have, "B": behind, "C": behind, "D": behind}, day) == 0.25


def test_day_without_a_close_from_yahoo_is_filled_from_the_exchange(monkeypatch):
    idx = pd.to_datetime(["2026-12-23", "2026-12-24"])
    nan = float("nan")
    sent = pd.DataFrame({"Open": [2, nan], "High": [2, nan], "Low": [2, nan], "Close": [2.0, nan],
                         "Volume": [20, 0], "Dividends": [0, 0]}, index=idx)
    yahoo = types.SimpleNamespace(download=lambda *_a, **_k: pd.concat({"A.NS": sent}, axis=1))
    monkeypatch.setitem(sys.modules, "yfinance", yahoo)
    monkeypatch.setattr(b.time, "sleep", lambda _s: None)
    frames = b.fetch_prices(["A.NS"])
    day = dt.date(2026, 12, 24)
    assert b.session_coverage(frames, day) == 0
    assert b.fill_session(frames, {"A.NS": (5.0, 6.0, 4.0, 5.5, 100.0)}, day) == 1
    assert frames["A.NS"]["Close"].tolist() == [2.0, 5.5]
