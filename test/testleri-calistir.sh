#!/usr/bin/env bash
# DiyojenMute testlerini çalıştırır. Gerekenler: Java 21+, sqlite-jdbc jar'ı (Paper'ın kullandığı 3.49.1.0).
#   ./testleri-calistir.sh /yol/sqlite-jdbc-3.49.1.0.jar
# İndirme: https://github.com/xerial/sqlite-jdbc/releases/download/3.49.1.0/sqlite-jdbc-3.49.1.0.jar
set -euo pipefail
cd "$(dirname "$0")"
SQLITE="${1:?sqlite-jdbc jar yolunu verin}"
OUT=build-test
rm -rf "$OUT" && mkdir -p "$OUT/plugin" "$OUT/test"

# 1) Eklenti kodu, test sürümündeki Paper sınıflarına karşı derlenir
javac --release 21 -encoding UTF-8 -d "$OUT/plugin" $(find fakes ../src/main/java -name "*.java")
# 2) Testler
javac --release 21 -encoding UTF-8 -cp "$OUT/plugin" -d "$OUT/test" $(find java -name "*.java")
# 3) Çalıştır
java -Dstdout.encoding=UTF-8 -cp "$OUT/test:$OUT/plugin:$SQLITE" com.diyojen.mute.TestRunner test-raporu.md
