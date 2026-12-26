import pandas as pd

import build_snapshot as b


def test_payouts_keep_the_last_year_only():
    idx = pd.to_datetime(["2025-01-10", "2026-03-02", "2026-06-01", "2026-12-24"])
    df = pd.DataFrame({"Close": [1.0] * 4, "Dividends": [9.0, 5.0, None, 0.0]}, index=idx)
    assert b.payouts(df) == [[b.epoch_day("2026-03-02"), 5.0]]
    assert b.payouts(df[["Close"]]) == []
