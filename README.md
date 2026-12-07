# MDIR v1.0.0 — 정통 도스 MDIR III 스타일 모바일 파일 관리자

코발트 블루 바탕에 시안 경로·노란 선택, 모노스페이스 1dp 직선 박스 — 도스 시절
MDIR III 의 2패널 화면과 조작 감각을 안드로이드에 그대로 옮긴 파일 관리자입니다.

- 패키지: `com.hsh.mdir` · versionCode 1 · versionName `1.0.0`
- minSdk 30 (Android 11) / targetSdk 34
- ABI: **arm64-v8a 단독** · `extractNativeLibs="true"`
- APK: **252 KB** (Rust 엔진 387 KB → 압축 201 KB, dex 61 KB)

## 화면과 조작

### 2패널
| 화면 | 배치 |
| --- | --- |
| 펼친 화면 (가로 ≥ 600dp) | 좌 \| 우 나란히 |
| 접은 화면 (가로 < 600dp) | 상 \| 하 + `[1칸 크게]` 토글 |

- 왼쪽 기본 경로 `/storage/emulated/0`, 오른쪽 `/storage/emulated/0/Download`
- 상단 빠른 이동 `[내장] [다운로드] [사진] [문서]`
- 색: 배경 `#0000AA`, 경로·머리줄 `#00FFFF`, 활성 테두리·선택 `#FFFF55`,
  일반 파일 `#FFFFFF`, 커서 막대 `#00AAAA`

### MDIR 방식 커서 이동
- 각 패널에 **반전 커서 막대**(청록 배경)가 있고, `▲ ▼` 는 커서를 한 줄씩 옮깁니다.
- **탭 한 번** = 그 줄로 커서 이동, **커서가 이미 있는 줄을 한 번 더 탭** (또는 `Enter`) = 폴더 진입 / 파일은 F3 보기.
- `..` 을 열면 상위 폴더로.
- 하단 도스 이동키 바: `[▲] [▼] [PgUp] [PgDn] [Space 선택] [Enter] [.. 상위] [Tab 전환]`
- `Space` = 지금 줄을 선택(노란 글씨 + `*`)하고 커서를 아래로. 여러 개 찍어 두고 F5/F6.

### 기능키
`[Tab 전환] [전체선택] [F2 이름] [F3 보기] [F5 복사] [F6 이동] [F7 새폴더] [F8 삭제] [F9 찾기] [ZIP] [정렬]`

- **F5 복사 / F6 이동**: 선택된 항목이 있으면 그것들, 없으면 **커서가 가리키는 항목**을
  **반대편 패널에 열려 있는 폴더**로 보냅니다. 확인 창에 `출발 경로 → (항목들) → 도착 경로`를 그대로 보여 줍니다.
- **F6 이동**: `rename` 먼저, 다른 볼륨(EXDEV)이면 복사 후 삭제로 자동 폴백.
- **F3 보기**: UTF-8 줄 번호 라인뷰(앞 256KB) · 이미지 · 이진 파일은 도스식 16바이트 헥사 덤프.
- **F9 찾기**: 현재 패널 폴더 아래 전체 검색(`*`, `?`, 부분 일치). 결과에서 Enter 를 누르면 그 파일이 있는 폴더로 이동해 커서를 맞춥니다.
- **ZIP**: `.zip` 위에서 누르면 목록을 보여 주고 `[여기 풀기] [반대 패널]`, 아니면 선택 항목을 `이름.zip` 으로 묶습니다.
- **정렬**: 이름/크기/날짜/확장자 × 오름·내림 + 숨김 파일 표시.

### 권한
`MANAGE_EXTERNAL_STORAGE` 가 꺼져 있으면 상단에 노란 안내 줄과
`[모든 파일 권한 켜기]` 버튼이 뜨고, 앱 설정 화면으로 바로 이동합니다.

## 구조

```
mdir-android/
├── rust/
│   ├── mdir-core/          순수 Rust 파일 엔진 (외부 crate 0개)
│   │   ├── src/list.rs     목록·정렬·숨김·권한 오류 처리
│   │   ├── src/ops.rs      복사/이동/이름변경/새폴더/삭제
│   │   ├── src/text.rs     F3 텍스트·이미지 판별
│   │   ├── src/search.rs   F9 재귀 검색(와일드카드)
│   │   └── src/zip/        ZIP 컨테이너 + CRC32 + DEFLATE 압축/해제 직접 구현
│   └── mdir-jni/           Java ↔ Rust 다리 (JSON 문자열)
├── app/
│   ├── AndroidManifest.xml
│   ├── app/mdir.keystore   릴리스 서명 키
│   └── src/com/hsh/mdir/   MainActivity · DirPanelView · DosDialog · ViewerActivity …
├── tools/                  아이콘·미리보기·APK 묶기·JNI 통합시험
├── build.sh                aapt2 → javac → d8 → zipalign → apksigner
└── dist/mdir-1.0.0.apk
```

### 엔진 API (JNI 로 노출되는 것)
`list` · `copy` · `moveItems` · `deleteItems` · `renameItem` · `makeDir` ·
`readText` · `searchFiles` · `zipCreate` · `zipExtract` · `zipList` · `version`

모두 JSON 한 덩어리를 돌려줍니다: `{"ok":true,...}` 또는 `{"ok":false,"err":"한국어 메시지"}`.
`panic = "abort"` 로 빌드하므로 엔진 안에서는 panic 없이 Result 로만 흐릅니다.

## 빌드

필요한 것: Rust(arm64 target), Android SDK build-tools 34, platform android-34, NDK clang 래퍼, JDK 17.
(이 작업 환경 기준 경로는 `build.sh` 상단 변수에 있습니다.)

```sh
sh build.sh              # Rust + 앱 전체 → dist/mdir-1.0.0.apk
sh build.sh --no-rust    # 앱만 다시 빌드
```

release 프로필은 `opt-level="z"`, `lto=true`, `codegen-units=1`, `panic="abort"`, `strip="symbols"`.

### 서명
| 항목 | 값 |
| --- | --- |
| 키 파일 | `app/mdir.keystore` |
| alias | `mdir` |
| storepass / keypass | `mdir2026` |
| 인증서 | CN=MDIR, O=HSH88888 (RSA 2048, 10000일) |
| 서명 방식 | APK Signature Scheme v3 (minSdk 30) |

업데이트를 올릴 때는 같은 키를 써야 합니다. 키를 잃으면 기존 앱 위에 덮어 설치할 수 없습니다.

## 시험

```sh
cd rust && cargo test -p mdir-core   # 엔진 26개
sh tools/unittest/run.sh            # 패널 모델 23개 (JVM)
sh tools/jnitest/run.sh             # JNI 경계 32개 (JVM + libmdir.so)
```

- 목록/정렬/한글 파일명/경계(``, `/`, 숨김, 깨진 링크)
- 복사·이동·삭제·이름변경, 자기 하위 폴더 복사 금지, 시스템 경로 보호, 덮어쓰기/건너뛰기
- ZIP: 한글 이름, 폴더 구조, CRC, zip-slip 차단, zlib 이 만든 동적 허프만 스트림 회귀 시험
- DEFLATE 압축↔해제 왕복(빈 데이터, 10만 바이트 반복, 난수)

패널 모델(`Panel`)은 Android 의존이 없어 JVM 에서 그대로 시험합니다 — 상위 경로,
선택/해제, 페이지 이동, `..` 예외, 폴더/파일 수(23개 항목).

JNI 경계는 실제 JVM 에서 `libmdir.so` 를 불러 확인합니다 — 목록·한글 이름·복사·이동·
이름변경·삭제·검색·ZIP·다중 배열 전달(32개 항목). Android 앱이 쓰는 `MdirCore.java`
그대로를 컴파일해 쓰므로, 기기 없이도 Java↔Rust 경계를 검증할 수 있습니다.

## 알려진 한계

- **arm64-v8a 전용** — 32비트 기기에서는 설치되지 않습니다.
- ZIP64 미지원: 4GB 넘는 항목이나 65,000개 넘는 항목은 오류로 알립니다.
- ZIP 압축은 고정 허프만 DEFLATE — zlib 기본값보다 압축률이 조금 낮고, 8MB 넘는 파일은 무압축으로 저장합니다.
- 압축 풀 때 파일의 수정 시각은 복원하지 않습니다.
- 파일 이름이 UTF-8 이 아니면(아주 드묾) `�` 로 표시되고, 그 이름으로는 조작이 실패할 수 있습니다.
- 미리보기 이미지(`downloads/mdir-1.0.0-preview.png`)는 실제 화면 코드의 색·치수·글꼴을 그대로 옮겨 그린 목업입니다. 실기기 캡처가 아닙니다.
