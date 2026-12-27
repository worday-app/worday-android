"""`core/data/content/words.tsv` okuma/yazma: build_asset_db.py ve check_content.py ortak kullanır.

Biçim: ilk satır başlık, sütunlar sekmeyle ayrılır; metinlerde sekme ve satır sonu bulunmaz.
"""
import os

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))  # core/data
TSV = os.path.join(ROOT, "content", "words.tsv")
COLUMNS = ["id", "english", "turkish", "definition", "ipa",
           "exampleSentence1", "exampleSentence2", "level", "type"]


def read_rows(path=TSV):
    """Satırları asset'e yazılacak sırayla (id, english, ...) tuple olarak döndürür."""
    with open(path, encoding="utf-8", newline="") as f:
        lines = f.read().split("\n")
    header = lines[0].split("\t")
    if header != COLUMNS:
        raise SystemExit(f"{path}: beklenmeyen başlık {header}")
    rows = []
    for n, line in enumerate(lines[1:], start=2):
        if not line:
            continue
        values = line.split("\t")
        if len(values) != len(COLUMNS):
            raise SystemExit(f"{path}:{n}: {len(values)} sütun var, {len(COLUMNS)} olmalı")
        rows.append((int(values[0]), *values[1:]))
    return rows


def write_rows(rows, path=TSV):
    with open(path, "w", encoding="utf-8", newline="") as f:
        f.write("\t".join(COLUMNS) + "\n")
        for row in sorted(rows, key=lambda r: r[0]):
            if any("\t" in str(v) or "\n" in str(v) for v in row):
                raise SystemExit(f"id {row[0]}: metinde sekme veya satır sonu olamaz")
            f.write("\t".join(str(v) for v in row) + "\n")
