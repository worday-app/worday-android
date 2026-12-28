#!/usr/bin/env python3
"""
Kelime kataloğunun içerik kurallarını kontrol eder (US-41). Hata varsa listeler ve 1 ile çıkar; CI'da çalışır.

Kurallar:
  1. `assets/worday.db` içindeki katalog `content/words.tsv` ile birebir aynı (asset'i yeniden üretmeyi unutma).
  2. Türkçe karşılık küçük harfle başlar; özel isimler `content/proper_turkish.txt` içinde.
  3. Aynı İngilizce kelimenin farklı türdeki kayıtları aynı Türkçeyi taşımaz (`light` sıfat ≠ `light` isim).
     Türler gerçekten aynı Türkçeyle karşılanıyorsa (`left` sıfat/zarf/isim → "sol") kelime
     `content/same_turkish_ok.txt` içine yazılır. Bu kural gözden geçirilmiş seviyelerde zorunludur
     (REVIEWED_LEVELS); diğer seviyeler için sadece sayı verilir.
  4. Türkçe karşılık ve tanım boş değil; başta/sonda boşluk yok.

Kullanım (proje kökünden):
    python3 core/data/tools/check_content.py          # kontrol
    python3 core/data/tools/check_content.py --list   # gözden geçirilmemiş seviyelerdeki tekrarları da listele
"""
import os
import sqlite3
import sys
from collections import defaultdict

from content_tsv import COLUMNS, ROOT, read_rows

ASSET = os.path.join(ROOT, "src", "main", "assets", "worday.db")
CONTENT = os.path.join(ROOT, "content")
# Türkçe karşılıkları tek tek gözden geçirilmiş seviyeler. Bir seviye bitince buraya eklenir.
REVIEWED_LEVELS = {"A1", "A2", "B1", "B2", "C1"}

COL = {name: i for i, name in enumerate(COLUMNS)}


def read_list(name):
    path = os.path.join(CONTENT, name)
    with open(path, encoding="utf-8") as f:
        return {line.strip() for line in f if line.strip() and not line.startswith("#")}


def key(text):
    return " ".join(text.strip().replace("I", "ı").replace("İ", "i").lower().split())


def check_asset(rows):
    db = sqlite3.connect(f"file:{ASSET}?mode=ro", uri=True)
    asset = db.execute(f"SELECT {', '.join(COLUMNS)} FROM words ORDER BY id").fetchall()
    db.close()
    if asset == sorted(rows):
        return []
    diff = [r[0] for r, a in zip(sorted(rows), asset) if r != a]
    return [f"asset words.tsv ile aynı değil ({len(asset)} / {len(rows)} kayıt, ilk farklı id'ler: {diff[:5]}). "
            "Çalıştır: python3 core/data/tools/build_asset_db.py"]


def check_text(rows, proper):
    errors = []
    for r in rows:
        tr, definition = r[COL["turkish"]], r[COL["definition"]]
        label = f"{r[0]} {r[COL['english']]} ({r[COL['type']]})"
        if not tr.strip() or not definition.strip():
            errors.append(f"{label}: Türkçe karşılık veya tanım boş")
        if tr != tr.strip() or definition != definition.strip():
            errors.append(f"{label}: başta/sonda boşluk")
        if tr[:1] != tr[:1].replace("I", "ı").replace("İ", "i").lower() and tr not in proper:
            errors.append(f"{label}: '{tr}' büyük harfle başlıyor (özel isimse proper_turkish.txt'ye ekle)")
    return errors


def same_turkish_groups(rows):
    """Aynı İngilizce + farklı tür + aynı Türkçe taşıyan kayıt grupları: {english: [rows]}."""
    by_english = defaultdict(list)
    for r in rows:
        by_english[r[COL["english"]].strip().lower()].append(r)
    groups = {}
    for english, records in by_english.items():
        by_tr = defaultdict(list)
        for r in records:
            by_tr[key(r[COL["turkish"]])].append(r)
        clash = [rs for rs in by_tr.values() if len({x[COL["type"]] for x in rs}) > 1]
        if clash:
            groups[english] = [x for rs in clash for x in rs]
    return groups


def main():
    show_all = "--list" in sys.argv
    rows = read_rows()
    errors = check_asset(rows) + check_text(rows, read_list("proper_turkish.txt"))

    allowed = read_list("same_turkish_ok.txt")
    groups = same_turkish_groups(rows)
    pending = 0
    for english, records in sorted(groups.items()):
        reviewed = any(r[COL["level"]] in REVIEWED_LEVELS for r in records)
        if english in allowed:
            continue
        lines = ", ".join(f"{r[0]} {r[COL['type']]}/{r[COL['level']]}" for r in records)
        if reviewed:
            errors.append(f"'{english}' farklı türlerde aynı Türkçe: '{records[0][COL['turkish']]}' ({lines}). "
                          "Anlama göre düzelt ya da gerçekten aynıysa same_turkish_ok.txt'ye ekle")
        else:
            pending += 1
            if show_all:
                print(f"  bekliyor: {english}: '{records[0][COL['turkish']]}' ({lines})")

    for e in errors:
        print("HATA:", e)
    print(f"{len(rows)} kelime; gözden geçirilmiş seviyeler: {', '.join(sorted(REVIEWED_LEVELS))}; "
          f"diğer seviyelerde aynı Türkçeyi taşıyan {pending} kelime bekliyor; {len(errors)} hata.")
    sys.exit(1 if errors else 0)


if __name__ == "__main__":
    main()
