#!/bin/sh
# Panel 모델 단위 시험 (Android 의존 없음 → JVM 에서 그대로 실행)
set -eu
cd "$(dirname "$0")"
JDK=${JAVA_HOME:-/workspace/toolchain/jdk-17.0.21+9}
rm -rf out
mkdir -p out com/hsh/mdir
cp ../../app/src/com/hsh/mdir/Panel.java com/hsh/mdir/
"$JDK/bin/javac" -d out com/hsh/mdir/Panel.java com/hsh/mdir/PanelTest.java 2>/dev/null || \
    "$JDK/bin/javac" -d out com/hsh/mdir/Panel.java PanelTest.java
"$JDK/bin/java" -cp out com.hsh.mdir.PanelTest
