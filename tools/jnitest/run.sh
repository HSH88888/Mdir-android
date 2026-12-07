#!/bin/sh
# JNI 통합 시험: 호스트 JVM 에서 libmdir.so 를 실제로 불러 Java↔Rust 경계를 검사한다.
set -eu
cd "$(dirname "$0")"
JDK=${JAVA_HOME:-/workspace/toolchain/jdk-17.0.21+9}
CARGO_HOME=${CARGO_HOME:-/workspace/.cargo}
export PATH="$CARGO_HOME/bin:$JDK/bin:$PATH"
export RUSTUP_HOME=${RUSTUP_HOME:-/workspace/.rustup}
export CARGO_TARGET_X86_64_UNKNOWN_LINUX_GNU_LINKER=/workspace/toolchain/cc-gnu.sh

( cd ../../rust && cargo build -p mdir-jni --release --target x86_64-unknown-linux-gnu )

rm -rf out
mkdir -p out com/hsh/mdir
cp ../../app/src/com/hsh/mdir/MdirCore.java com/hsh/mdir/
"$JDK/bin/javac" -d out com/hsh/mdir/MdirCore.java JniTest.java
"$JDK/bin/java" -Djava.library.path="../../rust/target/x86_64-unknown-linux-gnu/release" \
    -cp out JniTest
