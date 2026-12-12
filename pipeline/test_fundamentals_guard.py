import build_snapshot as b


def test_refused_answer_never_overwrites_cache(monkeypatch):
    good = {"f": {"eps": 10.0, "mcap": 5000.0}, "fin": [], "fetched": "2026-12-01T00:00:00+00:00"}
    cache = {"AAA": dict(good), "BBB": dict(good)}

    def refuse(_ticker):
        raise b.NoCompanyData("blocked")

    monkeypatch.setattr(b, "fetch_fundamentals", refuse)
    monkeypatch.setattr(b.time, "sleep", lambda _s: None)
    b.refresh_fundamentals(["AAA", "BBB"], cache, limit=10, budget_s=60)
    assert cache["AAA"]["f"] == good["f"] and cache["BBB"]["f"] == good["f"]
    assert "tried" in cache["AAA"]


def test_stops_after_a_run_of_refusals(monkeypatch):
    calls = []

    def refuse(ticker):
        calls.append(ticker)
        raise b.NoCompanyData("blocked")

    monkeypatch.setattr(b, "fetch_fundamentals", refuse)
    monkeypatch.setattr(b.time, "sleep", lambda _s: None)
    syms = [f"S{i}" for i in range(100)]
    b.refresh_fundamentals(syms, {}, limit=100, budget_s=600)
    assert len(calls) == b.REFUSALS_BEFORE_STOPPING


def test_empty_entries_are_refetched_first():
    cache = {
        "OLD": {"f": {"eps": 1.0}, "fetched": "2026-11-01"},
        "WIPED": {"f": {}, "fetched": "2026-12-11"},
        "NEW": {"f": {"eps": 1.0}, "fetched": "2026-12-10"},
    }
    order = sorted(["NEW", "OLD", "WIPED", "MISSING"], key=lambda s: b.refresh_priority(cache.get(s)))
    assert order[:2] == ["MISSING", "WIPED"] or order[:2] == ["WIPED", "MISSING"]
    assert order[2:] == ["OLD", "NEW"]


def test_eps_from_net_profit_and_shares():
    fin = b.with_eps([{"year": 2025, "netIncome": 500.0, "shares": 20.0}, {"year": 2026, "netIncome": 1.0, "eps": 7.5, "shares": 1.0}])
    assert fin[0]["eps"] == 25.0
    assert fin[1]["eps"] == 7.5


def test_answer_without_figures_is_a_refusal(monkeypatch):
    class T:
        info = {"trailingPegRatio": None}

    import types
    fake = types.SimpleNamespace(Ticker=lambda _t: T())
    monkeypatch.setitem(__import__("sys").modules, "yfinance", fake)
    try:
        b.fetch_fundamentals("X.NS")
        raise AssertionError("expected NoCompanyData")
    except b.NoCompanyData:
        pass
