#!/bin/sh
# Panel 모델·한글 조합기·툴바 기하·앱으로 열기 규칙·스크롤·키배치·사진 넘기기 단위 시험
# (Android 의존 없음 → JVM 에서 그대로 실행)
set -eu
cd "$(dirname "$0")"
JDK=${JAVA_HOME:-/workspace/toolchain/jdk-17.0.21+9}
[ -x "$JDK/bin/javac" ] || JDK=/workspace/toolchain/jdk17
rm -rf out
mkdir -p out com/hsh/mdir
cp ../../app/src/com/hsh/mdir/Panel.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/Hangul.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/ToolBar.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/OpenRule.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/ExtRule.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/ListScroll.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/KeyLayout.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/GalleryNav.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/Slideshow.java com/hsh/mdir/
"$JDK/bin/javac" -d out com/hsh/mdir/Panel.java com/hsh/mdir/Hangul.java com/hsh/mdir/ToolBar.java \
    com/hsh/mdir/OpenRule.java com/hsh/mdir/ExtRule.java \
    com/hsh/mdir/ListScroll.java com/hsh/mdir/KeyLayout.java \
    com/hsh/mdir/GalleryNav.java com/hsh/mdir/Slideshow.java \
    com/hsh/mdir/PanelTest.java com/hsh/mdir/HangulTest.java com/hsh/mdir/ToolBarTest.java \
    com/hsh/mdir/OpenRuleTest.java com/hsh/mdir/ExtRuleTest.java \
    com/hsh/mdir/ListScrollTest.java com/hsh/mdir/KeyLayoutTest.java \
    com/hsh/mdir/GalleryNavTest.java com/hsh/mdir/SlideshowTest.java
echo "── Panel"
"$JDK/bin/java" -cp out com.hsh.mdir.PanelTest
echo "── Hangul"
"$JDK/bin/java" -cp out com.hsh.mdir.HangulTest
echo "── ToolBar"
"$JDK/bin/java" -cp out com.hsh.mdir.ToolBarTest
echo "── OpenRule"
"$JDK/bin/java" -cp out com.hsh.mdir.OpenRuleTest
echo "── ExtRule"
"$JDK/bin/java" -cp out com.hsh.mdir.ExtRuleTest
echo "── ListScroll (한 손가락 스크롤·관성)"
"$JDK/bin/java" -cp out com.hsh.mdir.ListScrollTest
echo "── KeyLayout (PgUp/PgDn 자리)"
"$JDK/bin/java" -cp out com.hsh.mdir.KeyLayoutTest
echo "── GalleryNav (사진 넘기기)"
"$JDK/bin/java" -cp out com.hsh.mdir.GalleryNavTest
echo "── Slideshow (자동 넘김)"
"$JDK/bin/java" -cp out com.hsh.mdir.SlideshowTest
