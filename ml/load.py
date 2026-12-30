"""Read the PhysioNet 2019 files (one per ICU stay) into two Parquet tables."""
import sys
from concurrent.futures import ProcessPoolExecutor
from pathlib import Path

import numpy as np
import pyarrow as pa
import pyarrow.parquet as pq

if len(sys.argv) != 3:
    sys.exit("usage: load.py <folder with training_setA and training_setB> <folder for tables>")
RAW = Path(sys.argv[1])
OUT = Path(sys.argv[2])


def read(path: Path):
    with open(path) as f:
        head = f.readline().strip().split("|")
        rows = [[float(x) for x in line.split("|")] for line in f if line.strip()]
    return int(path.stem[1:]), head, np.array(rows, dtype=np.float32)


if __name__ == "__main__":
    for site in "AB":
        files = sorted((RAW / f"training_set{site}").glob("*.psv"))
        with ProcessPoolExecutor(8) as ex:
            got = list(ex.map(read, files, chunksize=200))
        head = got[0][1]
        assert all(h == head for _, h, _ in got)
        stay = np.concatenate([np.full(len(a), pid, dtype=np.int32) for pid, _, a in got])
        data = np.concatenate([a for *_, a in got])
        table = pa.table({"stay": stay, **{h: data[:, i] for i, h in enumerate(head)}})
        pq.write_table(table, OUT / f"site_{site}.parquet", compression="zstd")
        print(site, len(files), "stays", len(stay), "hours")
