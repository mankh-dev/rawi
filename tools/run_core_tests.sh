#!/usr/bin/env bash
# يجمّع نواة المنطق (بدون أندرويد) ويشغّل اختباراتها على JVM.
# المتطلبات: JDK 17+ مع jdk.compiler، kotlinc، ومصدر org.json (stleary/JSON-java).
set -e
KT_LIB="$(dirname "$(which kotlinc)")/../lib/kotlin-stdlib.jar"
OUT=/tmp/rawi-core; mkdir -p $OUT/json $OUT/core $OUT/test
java -m jdk.compiler/com.sun.tools.javac.Main -nowarn -d $OUT/json $(find "$1" -name '*.java')
kotlinc app/src/main/java/com/rawi/core/Core.kt -cp $OUT/json -d $OUT/core 2>/dev/null
kotlinc core-test/CoreTest.kt -cp $OUT/json:$OUT/core -d $OUT/test 2>/dev/null
java -cp $OUT/test:$OUT/core:$OUT/json:$KT_LIB CoreTestKt
