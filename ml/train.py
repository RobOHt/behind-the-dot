"""Train a sepsis model on 8,000 stays of hospital A and score everybody else, hour by hour.

The stays are split once, by a fixed shuffle. Nothing below ever looks at a stay
from the live part or from hospital B while training or choosing the threshold.
"""
import sys
from pathlib import Path

import numpy as np
import polars as pl
from sklearn.ensemble import HistGradientBoostingClassifier
from sklearn.metrics import roc_auc_score

D = Path(sys.argv[1])
VITALS = ["HR", "O2Sat", "Temp", "SBP", "MAP", "DBP", "Resp"]
LABS = ["BaseExcess", "HCO3", "FiO2", "pH", "PaCO2", "SaO2", "AST", "BUN", "Alkalinephos", "Calcium",
        "Chloride", "Creatinine", "Bilirubin_direct", "Glucose", "Lactate", "Magnesium", "Phosphate",
        "Potassium", "Bilirubin_total", "TroponinI", "Hct", "Hgb", "PTT", "WBC", "Fibrinogen", "Platelets"]
FIXED = ["Age", "Gender", "HospAdmTime", "ICULOS"]
TRAIN, VALID = 8000, 4000


def features(df: pl.DataFrame, labs_down=False, temp_f=False) -> pl.DataFrame:
    """What the model sees at each hour: the last value of everything, and how vitals moved in 6 hours."""
    if labs_down:
        df = df.with_columns(pl.lit(None, dtype=pl.Float32).alias(c) for c in LABS)
    if temp_f:
        df = df.with_columns(pl.col("Temp") * 1.8 + 32)
    df = df.with_columns(pl.col(VITALS + LABS).fill_nan(None))
    df = df.with_columns(pl.col(VITALS + LABS).forward_fill().over("stay"))
    return df.with_columns((pl.col(v) - pl.col(v).shift(6).over("stay")).alias(f"{v}_6h") for v in VITALS)


COLS = VITALS + LABS + FIXED + [f"{v}_6h" for v in VITALS]


def matrix(f):
    return f.select(COLS).to_numpy().astype(np.float32)


if __name__ == "__main__":
    a = pl.read_parquet(D / "site_A.parquet")
    b = pl.read_parquet(D / "site_B.parquet")
    ids = np.sort(a["stay"].unique().to_numpy())
    np.random.default_rng(2019).shuffle(ids)
    part = pl.DataFrame({"stay": ids, "part": ["train"] * TRAIN + ["valid"] * VALID + ["live"] * (len(ids) - TRAIN - VALID)})
    a = a.join(part, on="stay", how="left", maintain_order="left")
    fa = features(a)
    tr = fa.filter(pl.col("part") == "train")
    model = HistGradientBoostingClassifier(max_iter=300, learning_rate=0.05, max_leaf_nodes=24,
                                           min_samples_leaf=200, l2_regularization=5.0, random_state=0)
    model.fit(matrix(tr), tr["SepsisLabel"].to_numpy())

    def score(f):
        return pl.Series("score", model.predict_proba(matrix(f))[:, 1].astype(np.float32))

    # The two broken feeds: labs that stop arriving, and temperatures that arrive in Fahrenheit.
    keep = ["stay", "ICULOS", "SepsisLabel"]
    held_out = a.filter(pl.col("part") != "train")
    none = pl.lit(None, dtype=pl.Float32)
    fh, fb = features(held_out), features(b)
    out = [
        fh.select(keep + ["part"]).with_columns(
            pl.lit("A").alias("site"), score(fh),
            score(features(held_out, labs_down=True)).alias("score_labs_down"),
            score(features(held_out, temp_f=True)).alias("score_temp_f")),
        fb.select(keep).with_columns(
            pl.lit("live").alias("part"), pl.lit("B").alias("site"), score(fb),
            none.alias("score_labs_down"), none.alias("score_temp_f")),
    ]
    out[1] = out[1].select(out[0].columns)
    res = pl.concat(out)
    res.write_parquet(D / "scores.parquet", compression="zstd")
    for (s, p), g in res.group_by(["site", "part"]):
        print(s, p, g["stay"].n_unique(), "stays, hourly AUC", round(roc_auc_score(g["SepsisLabel"], g["score"]), 3))
