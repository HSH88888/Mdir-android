#!/bin/sh
# MDIR v1.0.33 빌드 스크립트 — Rust 엔진(arm64) + Android 앱 + 릴리스 서명.
#
#   sh build.sh            # 전체 빌드 → dist/mdir-1.0.33.apk
#   sh build.sh --no-rust  # Rust 는 그대로 두고 앱만 다시 빌드
#
# Gradle 없이 aapt2 → javac → d8 → zipalign → apksigner 순서로 만든다.
# 버전은 app/AndroidManifest.xml 의 versionCode/versionName 이 실제로 쓰인다(aapt2 link 의
# --version-code/--version-name 은 매니페스트에 값이 있으면 무시된다) — 둘을 함께 올린다.
set -eu

cd "$(dirname "$0")"
ROOT=$(pwd)

SDK=${ANDROID_SDK_ROOT:-/workspace/toolchain/android-sdk}
BT="$SDK/build-tools/34.0.0"
PLATFORM="$SDK/platforms/android-34/android.jar"
JDK=${JAVA_HOME:-/workspace/toolchain/jdk17}
CARGO_BIN=${CARGO_HOME:-/workspace/.cargo}/bin
NDK_CLANG="$SDK/ndk/aarch64-linux-android26-clang.sh"
HOST_LINKER=/workspace/toolchain/cc-gnu.sh

VERSION=1.0.33
VCODE=34
KS=app/mdir.keystore
KS_PASS=mdir2026
KS_ALIAS=mdir

export PATH="$CARGO_BIN:$JDK/bin:$PATH"
export CARGO_HOME=${CARGO_HOME:-/workspace/.cargo}
export RUSTUP_HOME=${RUSTUP_HOME:-/workspace/.rustup}
export JAVA_HOME="$JDK"

BUILD=build
DIST=dist

echo "==> 1/6 Rust 엔진 (arm64-v8a, 초경량 release)"
if [ "${1:-}" != "--no-rust" ]; then
    ( cd rust && \
      CARGO_TARGET_AARCH64_LINUX_ANDROID_LINKER="$NDK_CLANG" \
      CARGO_TARGET_X86_64_UNKNOWN_LINUX_GNU_LINKER="$HOST_LINKER" \
      cargo build -p mdir-jni --release --target aarch64-linux-android )
fi
SO=rust/target/aarch64-linux-android/release/libmdir.so
[ -f "$SO" ] || { echo "!! $SO 가 없습니다. Rust 빌드가 실패했습니다."; exit 1; }

echo "==> 2/6 리소스 컴파일 (aapt2)"
rm -rf "$BUILD"
mkdir -p "$BUILD/res" "$BUILD/gen" "$BUILD/classes" "$BUILD/dex" "$DIST"
"$BT/aapt2" compile --dir app/res -o "$BUILD/res/resources.zip"

echo "==> 3/6 리소스 링크 + Manifest"
"$BT/aapt2" link \
    -o "$BUILD/base.apk" \
    -I "$PLATFORM" \
    --manifest app/AndroidManifest.xml \
    -R "$BUILD/res/resources.zip" \
    --java "$BUILD/gen" \
    --min-sdk-version 30 \
    --target-sdk-version 34 \
    --version-code "$VCODE" \
    --version-name "$VERSION" \
    --auto-add-overlay

echo "==> 4/6 Java 컴파일 + dex (d8)"
find app/src "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
if ! "$JDK/bin/javac" -nowarn -source 8 -target 8 \
    -bootclasspath "$PLATFORM" -classpath "$PLATFORM" \
    -d "$BUILD/classes" @"$BUILD/sources.txt" > "$BUILD/javac.log" 2>&1; then
    echo "!! Java 컴파일 실패:"; grep -v "^Note:" "$BUILD/javac.log" | head -30; exit 1
fi
for f in MainActivity ViewerActivity DirPanelView MdirCore Panel Dos DosDialog Caps KeyDock KeyLayout FullKeyboard Hangul MdirProvider FileOpen OpenRule FileInfoView ToolBar BarFlow ExtRule ExtStorage ImagePopup ListScroll GalleryNav Slideshow MediaRule MediaScan MediaStoreQuery PhotoFit PhotoBars PlayerState PlayerGesture VideoFit InfoGeom ExtLink IconGrid InfoText ThumbCache VideoPlayer BarPrefs BarOrderGeom BarSetupDialog BarOrderDialog BrainPlan ExifFix PhotoPreview InfoVideo SplitGeom SplitHandle BottomSplitHandle SpeakerGeom VideoSound SpeakerButton DirStats SimpleColumns Clip AppUpdate; do
    [ -f "$BUILD/classes/com/hsh/mdir/$f.class" ] || { echo "!! $f.class 가 없습니다"; exit 1; }
done

find "$BUILD/classes" -name '*.class' > "$BUILD/classes.txt"
"$BT/d8" --release --min-api 30 --lib "$PLATFORM" --output "$BUILD/dex" @"$BUILD/classes.txt"

echo "==> 5/6 APK 묶기 (dex + libmdir.so) + zipalign"
python3 tools/pack_apk.py "$BUILD/base.apk" "$BUILD/dex/classes.dex" "$SO" "$BUILD/packed.apk"
"$BT/zipalign" -f 4 "$BUILD/packed.apk" "$BUILD/aligned.apk"

echo "==> 6/6 릴리스 서명 (apksigner)"
[ -f "$KS" ] || { echo "!! $KS 가 없습니다"; exit 1; }
"$BT/apksigner" sign \
    --ks "$KS" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KS_PASS" \
    --ks-key-alias "$KS_ALIAS" \
    --out "$DIST/mdir-$VERSION.apk" "$BUILD/aligned.apk"
"$BT/apksigner" verify --print-certs "$DIST/mdir-$VERSION.apk" | head -6

SZ=$(wc -c < "$DIST/mdir-$VERSION.apk")
echo
echo "==> 완료: $DIST/mdir-$VERSION.apk  (${SZ} bytes = $(awk "BEGIN{printf \"%.2f\", $SZ/1024}") KB)"
