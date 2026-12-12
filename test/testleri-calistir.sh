#!/usr/bin/env bash
# DiyojenMute testlerini çalıştırır. Gerekenler: Java 21+ ve bir klasörde şu jar'lar:
#   sqlite-jdbc-3.49.1.0.jar (Paper'ın kullandığı sürüm)
#   Adventure 4.26.1 (Paper 1.21.11 ile gelen): adventure-api, adventure-key, adventure-text-minimessage,
#   adventure-text-serializer-plain, adventure-text-serializer-commons, examination-api/-string 1.3.0, option 1.1.0
#   (Paper sunucusunu bir kez çalıştırınca hepsi libraries/ klasörüne iner.)
#   ./testleri-calistir.sh /yol/jar-klasoru
set -euo pipefail
LIBS="$(cd -- "${1:?jar klasörünün yolunu verin}" && pwd -P)"
cd "$(dirname "$0")"
OUT=build-test
SEP=:
JAVA_LIBS="$LIBS"
if [[ "$OSTYPE" == msys* || "$OSTYPE" == cygwin* ]]; then
    SEP=';'
    if command -v cygpath >/dev/null; then
        JAVA_LIBS="$(cygpath -am "$LIBS")"
    else
        JAVA_LIBS="$(cd -- "$LIBS" && pwd -W)"
    fi
fi
CP="$JAVA_LIBS/*"
rm -rf "$OUT" && mkdir -p "$OUT/plugin" "$OUT/test"

# 1) Eklenti kodu, test sürümündeki Paper sınıflarına (fakes) ve gerçek Adventure'a karşı derlenir
javac --release 21 -encoding UTF-8 -cp "$CP" -d "$OUT/plugin" $(find fakes ../src/main/java -name "*.java")
# 2) Testler
javac --release 21 -encoding UTF-8 -cp "$OUT/plugin$SEP$CP" -d "$OUT/test" $(find java -name "*.java")
# 3) Çalıştır
java -Dstdout.encoding=UTF-8 -cp "$OUT/test$SEP$OUT/plugin$SEP$CP" tr.com.diyojennw.mute.TestRunner test-raporu.md
