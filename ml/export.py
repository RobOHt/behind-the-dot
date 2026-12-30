"""Turn the scored stays into the files the API loads.

data/stays.csv.gz   one row per ICU stay that was not used for training
data/scores.csv.gz  the hourly scores of the stays that appear on the dashboard

The calendar is invented (the source has none). Everything else is as recorded.
"""
import gzip
import sys
from pathlib import Path

import numpy as np
import polars as pl

SRC, OUT = Path(sys.argv[1]), Path(sys.argv[2])
WEEKS, PER_WEEK, CHANGE = 52, 160, 27  # the change starts in week 27
THRESHOLD = 0.06  # the same as in Pool.java

s = pl.read_parquet(SRC / "scores.parquet")
# SepsisLabel turns 1 six hours before the clinical onset.
onset = s.filter(pl.col("SepsisLabel") == 1).group_by("stay").agg((pl.col("ICULOS").min() + 6).cast(pl.Int32).alias("onset"))
s = s.join(onset, on="stay", how="left", maintain_order="left")
before = pl.col("onset").is_null() | (pl.col("ICULOS") < pl.col("onset"))
stays = (
    s.group_by(["site", "part", "stay"], maintain_order=True)
    .agg(
        pl.col("ICULOS").max().cast(pl.Int32).alias("hours"),
        pl.col("onset").first(),
        pl.col("score").filter(before).max().alias("peak"),
        pl.col("score_labs_down").filter(before).max().alias("peak_labs_down"),
        pl.col("score_temp_f").filter(before).max().alias("peak_temp_f"),
        pl.col("ICULOS").filter(before & (pl.col("score").round(4) >= THRESHOLD)).min().cast(pl.Int32).alias("first_flag"),
        (pl.col("SepsisLabel").sort_by("ICULOS").first() == 1).alias("labelled_from_start"),
    )
    .sort(["site", "part", "stay"])
)
with gzip.GzipFile(OUT / "stays.csv.gz", "wb", mtime=0) as f:
    f.write(stays.write_csv(float_precision=4).encode())

rng = np.random.default_rng(2026)
live_a = stays.filter((pl.col("part") == "live") & (pl.col("site") == "A"))["stay"].to_numpy()
site_b = stays.filter(pl.col("site") == "B")["stay"].to_numpy()
order = rng.permutation(live_a)[: WEEKS * PER_WEEK]
second = rng.permutation(site_b)[: (WEEKS - CHANGE + 1) * PER_WEEK]
minute = np.sort(rng.integers(0, 7 * 24 * 60, (WEEKS, PER_WEEK)), axis=1).ravel()
week = np.repeat(np.arange(WEEKS), PER_WEEK)
first_half = (CHANGE - 1) * PER_WEEK
cohorts = {
    1: stays.filter(pl.col("part") == "valid")["stay"].to_numpy(),
    2: order,
    3: np.concatenate([order[:first_half], second]),
    4: order,
    5: order,
}
rows, n = [], 0
for cohort, ids in cohorts.items():
    k = len(ids)
    v = np.arange(k)
    rows.append(pl.DataFrame({
        "id": np.arange(n + 1, n + k + 1), "cohort": np.full(k, cohort), "stay": ids.astype(np.int32),
        "minute": (week * 7 * 1440 + minute)[:k] if cohort > 1 else (v // PER_WEEK) * 7 * 1440 + (v % PER_WEEK) * 63,
        "feed": np.where((cohort >= 4) & (v >= first_half), cohort, 0),
    }))
    n += k
cal = pl.concat(rows).join(stays.select("stay", "site", "hours", "onset"), on="stay", how="left", maintain_order="left")
with gzip.GzipFile(OUT / "calendar.csv.gz", "wb", mtime=0) as f:
    f.write(cal.write_csv().encode())
hourly = cal.select("id", "stay", "feed").join(
    s.select("stay", "ICULOS", "score", "score_labs_down", "score_temp_f"), on="stay", how="left", maintain_order="left")
hourly = hourly.select(
    "id", pl.col("ICULOS").cast(pl.Int32).alias("hour"),
    pl.when(pl.col("feed") == 4).then("score_labs_down").when(pl.col("feed") == 5).then("score_temp_f").otherwise("score").alias("score"))
assert hourly["score"].null_count() == 0
with gzip.GzipFile(OUT / "scores.csv.gz", "wb", mtime=0) as f:
    f.write(hourly.write_csv(float_precision=4).encode())
print(len(stays), "stays,", len(cal), "on the calendar,", len(hourly), "hourly scores")
