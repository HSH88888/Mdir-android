#!/bin/sh
# Panel 모델·한글 조합기·툴바 기하·앱으로 열기 규칙·스크롤·키배치·사진 넘기기·사진 회전·
# 사진 뷰어 2줄 바·동영상 제어 바·동영상 제어·화면 끌기(소리·밝기)·아래 [파일 정보] 높이·확장자 연결·아이콘 격자·
# 미디어 종류(사진·음악·영상)·MediaStore 목록·[버튼 설정]·폴더 개수·용량 단위 시험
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
cp ../../app/src/com/hsh/mdir/MediaRule.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/PhotoFit.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/PhotoBars.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/PlayerBars.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/PlayerState.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/PlayerGesture.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/VideoFit.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/ExtLink.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/IconGrid.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/InfoText.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/SimpleColumns.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/MediaScan.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/MediaStoreQuery.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/BarPrefs.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/BarOrderGeom.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/BrainPlan.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/SplitGeom.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/InfoGeom.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/SpeakerGeom.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/VideoSound.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/MdirCore.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/DirStats.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/Clip.java com/hsh/mdir/
cp ../../app/src/com/hsh/mdir/AppUpdate.java com/hsh/mdir/
"$JDK/bin/javac" -d out com/hsh/mdir/Panel.java com/hsh/mdir/Hangul.java com/hsh/mdir/ToolBar.java \
    com/hsh/mdir/OpenRule.java com/hsh/mdir/ExtRule.java \
    com/hsh/mdir/ListScroll.java com/hsh/mdir/KeyLayout.java \
    com/hsh/mdir/GalleryNav.java com/hsh/mdir/Slideshow.java \
    com/hsh/mdir/MediaRule.java com/hsh/mdir/PhotoFit.java com/hsh/mdir/PhotoBars.java \
    com/hsh/mdir/PlayerBars.java \
    com/hsh/mdir/PlayerState.java com/hsh/mdir/PlayerGesture.java com/hsh/mdir/VideoFit.java \
    com/hsh/mdir/ExtLink.java com/hsh/mdir/IconGrid.java \
    com/hsh/mdir/InfoText.java \
    com/hsh/mdir/SimpleColumns.java \
    com/hsh/mdir/MediaScan.java com/hsh/mdir/MediaStoreQuery.java com/hsh/mdir/BarPrefs.java com/hsh/mdir/BarOrderGeom.java \
    com/hsh/mdir/BrainPlan.java com/hsh/mdir/MdirCore.java com/hsh/mdir/SplitGeom.java com/hsh/mdir/InfoGeom.java com/hsh/mdir/DirStats.java \
    com/hsh/mdir/SpeakerGeom.java com/hsh/mdir/VideoSound.java \
    com/hsh/mdir/Clip.java com/hsh/mdir/AppUpdate.java \
    com/hsh/mdir/PanelTest.java com/hsh/mdir/HangulTest.java com/hsh/mdir/ToolBarTest.java \
    com/hsh/mdir/OpenRuleTest.java com/hsh/mdir/ExtRuleTest.java \
    com/hsh/mdir/ListScrollTest.java com/hsh/mdir/KeyLayoutTest.java \
    com/hsh/mdir/GalleryNavTest.java com/hsh/mdir/SlideshowTest.java \
    com/hsh/mdir/MediaRuleTest.java com/hsh/mdir/PhotoFitTest.java \
    com/hsh/mdir/PhotoBarsTest.java com/hsh/mdir/PlayerBarsTest.java \
    com/hsh/mdir/PlayerStateTest.java com/hsh/mdir/PlayerGestureTest.java \
    com/hsh/mdir/VideoFitTest.java \
    com/hsh/mdir/ExtLinkTest.java com/hsh/mdir/IconGridTest.java \
    com/hsh/mdir/InfoTextTest.java \
    com/hsh/mdir/SimpleColumnsTest.java \
    com/hsh/mdir/MediaScanTest.java com/hsh/mdir/MediaStoreQueryTest.java com/hsh/mdir/BarPrefsTest.java \
    com/hsh/mdir/BarOrderGeomTest.java com/hsh/mdir/BrainPlanTest.java com/hsh/mdir/SplitGeomTest.java com/hsh/mdir/InfoGeomTest.java com/hsh/mdir/DirStatsTest.java \
    com/hsh/mdir/SpeakerGeomTest.java com/hsh/mdir/VideoSoundTest.java \
    com/hsh/mdir/ClipTest.java com/hsh/mdir/AppUpdateTest.java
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
echo "── KeyLayout (9칸 × 2줄 · F1 도움말)"
"$JDK/bin/java" -cp out com.hsh.mdir.KeyLayoutTest
echo "── GalleryNav (사진 넘기기)"
"$JDK/bin/java" -cp out com.hsh.mdir.GalleryNavTest
echo "── Slideshow (자동 넘김)"
"$JDK/bin/java" -cp out com.hsh.mdir.SlideshowTest
echo "── MediaRule (사진·동영상 구분·같은 폴더 목록)"
"$JDK/bin/java" -cp out com.hsh.mdir.MediaRuleTest
echo "── PhotoFit (사진 회전·맞춤·3등분)"
"$JDK/bin/java" -cp out com.hsh.mdir.PhotoFitTest
echo "── PhotoBars (사진 뷰어 2줄 단추 바)"
"$JDK/bin/java" -cp out com.hsh.mdir.PhotoBarsTest
echo "── PlayerBars (동영상 제어 바 단추 자리)"
"$JDK/bin/java" -cp out com.hsh.mdir.PlayerBarsTest
echo "── PlayerState (동영상 제어)"
"$JDK/bin/java" -cp out com.hsh.mdir.PlayerStateTest
echo "── PlayerGesture (화면 좌/우 절반 위아래 끌기 — 소리·밝기)"
"$JDK/bin/java" -cp out com.hsh.mdir.PlayerGestureTest
echo "── VideoFit (회전 때 동영상 자리 다시 재기)"
"$JDK/bin/java" -cp out com.hsh.mdir.VideoFitTest
echo "── ExtLink (확장자별 연결 기억)"
"$JDK/bin/java" -cp out com.hsh.mdir.ExtLinkTest
echo "── IconGrid (아이콘 격자 열 수·타일)"
"$JDK/bin/java" -cp out com.hsh.mdir.IconGridTest
echo "── InfoText ([파일 정보] 글자 크기·높이 배율)"
"$JDK/bin/java" -cp out com.hsh.mdir.InfoTextTest
echo "── SimpleColumns (간단 보기 열 수 자동 조절)"
"$JDK/bin/java" -cp out com.hsh.mdir.SimpleColumnsTest
echo "── MediaScan (사진·음악·영상 확장자·타일 그림 종류)"
"$JDK/bin/java" -cp out com.hsh.mdir.MediaScanTest
echo "── MediaStoreQuery (MediaStore 목록 → 파일·폴더 최신순)"
"$JDK/bin/java" -cp out com.hsh.mdir.MediaStoreQueryTest
echo "── BarPrefs ([버튼 설정] 목록·저장 형식)"
"$JDK/bin/java" -cp out com.hsh.mdir.BarPrefsTest
echo "── BarOrderGeom ([순서 변경] 4열 자리·손가락 맞히기)"
"$JDK/bin/java" -cp out com.hsh.mdir.BarOrderGeomTest
echo "── BrainPlan (🎤 말로 찾기 판단 읽기·정렬)"
"$JDK/bin/java" -cp out com.hsh.mdir.BrainPlanTest
echo "── SplitGeom (오른쪽 [파일 정보] 경계선 끌기·기본 폭)"
"$JDK/bin/java" -cp out com.hsh.mdir.SplitGeomTest
echo "── InfoGeom (아래 [파일 정보] 높이 끌기·저장·기본값)"
"$JDK/bin/java" -cp out com.hsh.mdir.InfoGeomTest
echo "── DirStats (폴더 개수·용량 — 파일 12개 · 폴더 3개 / 총 1.25 GB)"
"$JDK/bin/java" -cp out com.hsh.mdir.DirStatsTest
echo "── SpeakerGeom (인라인 영상 스피커 단추 자리·크기)"
"$JDK/bin/java" -cp out com.hsh.mdir.SpeakerGeomTest
echo "── VideoSound (인라인 영상 처음은 무음·스피커 단추 켜고 끄기)"
"$JDK/bin/java" -cp out com.hsh.mdir.VideoSoundTest
echo "── Clip (복사·잘라내기 클립보드 → 붙여넣기)"
"$JDK/bin/java" -cp out com.hsh.mdir.ClipTest
echo "── AppUpdate (버전 표시·업데이트 확인 — 버전 견주기·릴리스 JSON)"
"$JDK/bin/java" -cp out com.hsh.mdir.AppUpdateTest
