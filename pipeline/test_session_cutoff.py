import datetime as dt

import pandas as pd

import build_snapshot as b

IST = b.IST


def at(y, m, d, h, mi=0):
    return dt.datetime(y, m, d, h, mi, tzinfo=IST)


def test_during_market_hours_today_is_not_finished():
    # 13:58 IST on Thu 11 Dec, when the bad snapshot was built: BSE's latest bhavcopy is 10 Dec.
    assert b.session_cutoff(dt.date(2026, 12, 10), at(2026, 12, 11, 13, 58)) == dt.date(2026, 12, 10)


def test_evening_after_close_takes_todays_session():
    assert b.session_cutoff(dt.date(2026, 12, 11), at(2026, 12, 11, 19, 15)) == dt.date(2026, 12, 11)


def test_without_bse_falls_back_to_the_clock():
    assert b.session_cutoff(None, at(2026, 12, 11, 10, 0)) == dt.date(2026, 12, 10)
    assert b.session_cutoff(None, at(2026, 12, 11, 17, 0)) == dt.date(2026, 12, 11)


def test_utc_clock_is_converted_to_ist():
    # 08:28 UTC is 13:58 IST: still trading.
    now = dt.datetime(2026, 12, 11, 8, 28, tzinfo=dt.timezone.utc)
    assert b.last_complete_day(now) == dt.date(2026, 12, 10)


def test_cap_drops_the_half_finished_day():
    idx = pd.to_datetime(["2026-12-09", "2026-12-10", "2026-12-11"])
    df = pd.DataFrame({"Close": [1.0, 2.0, 3.0]}, index=idx)
    out = b.cap_to({"X.NS": df, "EMPTY.NS": df.iloc[2:]}, dt.date(2026, 12, 10))
    assert list(out["X.NS"]["Close"]) == [1.0, 2.0]
    assert "EMPTY.NS" not in out


def test_skip_writes_github_output(tmp_path, monkeypatch):
    out = tmp_path / "out.txt"
    monkeypatch.setenv("GITHUB_OUTPUT", str(out))
    assert b.mark_skipped("stale") == 0
    assert "published=false" in out.read_text()
