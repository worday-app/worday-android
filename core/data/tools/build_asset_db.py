#!/usr/bin/env python3
"""
assets/worday.db'yi Room'un dışa aktardığı şemaya göre yeniden üretir.

Neden: Room, createFromAsset ile kopyalanan veritabanını açarken şemayı ve sürümü
(user_version) kontrol eder. Asset'in şeması entity'lerle birebir aynı olmalı;
aksi halde uygulama ilk açılışta çöker. Bu betik şemayı elle yazmak yerine
schemas/<db>/<sürüm>.json içindeki createSql ifadelerini kullanır.

Kullanım (proje kökünden):
    ./gradlew :core:data:kspDebugKotlin        # şema JSON'unu güncelle
    python3 core/data/tools/build_asset_db.py   # asset'i yeniden üret

Kaynak: mevcut asset'teki `words` tablosunun içerik sütunları. Sadece katalog
taşınır; kullanıcı tabloları (word_progress, user_progress, daily_sessions) boş kalır.
"""
import json
import os
import shutil
import sqlite3
import sys
import tempfile

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))  # core/data
SCHEMA_DIR = os.path.join(ROOT, "schemas", "com.wordayapp.worday.data.local.database.WordayDatabase")
ASSET = os.path.join(ROOT, "src", "main", "assets", "worday.db")
CONTENT_COLUMNS = ["id", "english", "turkish", "definition", "ipa",
                   "exampleSentence1", "exampleSentence2", "level", "type"]


def latest_schema():
    versions = sorted(int(f[:-5]) for f in os.listdir(SCHEMA_DIR) if f.endswith(".json"))
    with open(os.path.join(SCHEMA_DIR, f"{versions[-1]}.json"), encoding="utf-8") as f:
        return json.load(f)["database"]


def main():
    schema = latest_schema()
    version = schema["version"]

    src = sqlite3.connect(f"file:{ASSET}?mode=ro", uri=True)
    cols = ", ".join(CONTENT_COLUMNS)
    rows = src.execute(f"SELECT {cols} FROM words ORDER BY id").fetchall()
    src.close()
    if not rows:
        sys.exit("Kaynak asset'te kelime yok; durduruldu.")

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
