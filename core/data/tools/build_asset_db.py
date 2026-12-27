#!/usr/bin/env python3
"""
assets/worday.db'yi Room'un dışa aktardığı şemaya göre yeniden üretir.

Neden: Room, createFromAsset ile kopyalanan veritabanını açarken şemayı ve sürümü
(user_version) kontrol eder. Asset'in şeması entity'lerle birebir aynı olmalı;
aksi halde uygulama ilk açılışta çöker. Bu betik şemayı elle yazmak yerine
schemas/<db>/<sürüm>.json içindeki createSql ifadelerini kullanır.

Kullanım (proje kökünden):
    ./gradlew :core:data:kspDebugKotlin         # şema JSON'unu güncelle (şema değiştiyse)
    python3 core/data/tools/build_asset_db.py    # asset'i yeniden üret
    python3 core/data/tools/check_content.py     # içerik kurallarını ve asset ↔ TSV uyumunu kontrol et

Kaynak: `core/data/content/words.tsv` (katalogun tek doğru kaynağı; düzeltmeler burada yapılır,
PR'da satır satır görünür). Sadece katalog taşınır; kullanıcı tabloları boş kalır.
Kelime id'leri asla değişmez ve silinmez: kullanıcı ilerlemesi (`word_progress`) id ile bağlıdır.

Katalog değiştiyse mevcut kurulumlara ulaşması için şema sürümü artırılır ve
`CatalogRefreshMigration` eklenir (bkz. ADR-004 "İçerik güncelleme yolu").
"""
import json
import os
import shutil
import sqlite3
import sys
import tempfile

from content_tsv import COLUMNS as CONTENT_COLUMNS, read_rows

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))  # core/data
SCHEMA_DIR = os.path.join(ROOT, "schemas", "com.wordayapp.worday.data.local.database.WordayDatabase")
ASSET = os.path.join(ROOT, "src", "main", "assets", "worday.db")


def latest_schema():
    versions = sorted(int(f[:-5]) for f in os.listdir(SCHEMA_DIR) if f.endswith(".json"))
    with open(os.path.join(SCHEMA_DIR, f"{versions[-1]}.json"), encoding="utf-8") as f:
        return json.load(f)["database"]


def main():
    schema = latest_schema()
    version = schema["version"]

    cols = ", ".join(CONTENT_COLUMNS)
    rows = read_rows()
    if not rows:
        sys.exit("words.tsv boş; durduruldu.")

    fd, tmp = tempfile.mkstemp(suffix=".db")
    os.close(fd)
    os.remove(tmp)
    db = sqlite3.connect(tmp)
    for entity in schema["entities"]:
        table = entity["tableName"]
        db.execute(entity["createSql"].replace("${TABLE_NAME}", table))
        for index in entity.get("indices", []):
            db.execute(index["createSql"].replace("${TABLE_NAME}", table))
    for query in schema["setupQueries"]:
        db.execute(query)

    placeholders = ", ".join("?" for _ in CONTENT_COLUMNS)
    db.executemany(f"INSERT INTO words ({cols}) VALUES ({placeholders})", rows)
    db.execute(f"PRAGMA user_version = {version}")
    db.commit()
    db.execute("VACUUM")
    db.close()

    shutil.move(tmp, ASSET)
    print(f"{ASSET}: şema v{version}, {len(rows)} kelime, hash {schema['identityHash']}")


if __name__ == "__main__":
    main()
