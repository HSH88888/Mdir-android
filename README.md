# MDIR v1.0.2 — 정통 도스 MDIR III 스타일 모바일 파일 관리자

코발트 블루 바탕에 시안 경로·노란 선택, 모노스페이스 1dp 직선 박스 — 도스 시절
MDIR III 의 2패널 화면과 조작 감각을 안드로이드에 그대로 옮긴 파일 관리자입니다.

- 패키지: `com.hsh.mdir` · versionCode **3** · versionName **`1.0.2`**
- minSdk 30 (Android 11) / targetSdk 34
- ABI: **arm64-v8a 단독** · `extractNativeLibs="true"`
- APK: **약 273 KB** (Rust 엔진 385 KB → 압축 213 KB, dex 86 KB)

## v1.0.2 에서 더한 것

### 1. `[최근 파일]` — 순수 Rust 스캔
- 상단 빠른 이동 바 `[문서]` 바로 옆 `[최근 파일]` 버튼.
- `/storage/emulated/0` 의 사용자 폴더(Download, Documents, Pictures, DCIM, Movies,
  Music, KakaoTalk …)를 **순수 Rust**(`rust/mdir-core/src/recent.rs`)로 훑어
  **가장 최근에 수정된 파일 최대 60개**를 최신순으로 활성 패널에 보여 줍니다.
- `Android/data` · `Android/obb` · 숨김 폴더 · `LOST.DIR` · `.thumbnails` 는 건너뜁니다.
- 목록에서도 `F3` 보기 · `F5` 복사 · `F6` 이동 · `Space` 선택이 그대로 동작하고,
  이름 앞에 `Download/...` 처럼 기준 폴더부터의 상대 경로를 함께 보여 줍니다.
- `..` / `Esc` / 뒤로 가기로 목록을 닫으면 원래 폴더로 돌아갑니다.
- 훑는 도중 40,000 항목을 넘으면 거기서 멈추고 상태줄에 알립니다(아주 큰 저장소 대비).

### 2. `[파랑 / 블랙]` 테마
| 테마 | 바탕 | 경로·머리줄 | 선택·테두리 | 보조 |
| --- | --- | --- | --- | --- |
| 파랑 (기본) | `#0000AA` | 시안 `#00FFFF` | 노랑 `#FFFF55` | `#55FFFF` |
| 블랙 | `#0A0C10` | 시안 `#00E5FF` | 앰버 `#FFD54F` | `#7FE7F2` |

상단 `[테마 파랑/블랙]` 토글로 바꾸고 `mdir_prefs` 에 저장합니다. 창(확인·이름 입력)과
패널·상태줄이 모두 같은 팔레트를 따릅니다.

### 3. 2줄 도킹 베이지 기계식 키보드
상단 `[키보드 ON/OFF]` 를 켜면 **패널을 가리지 않게 패널 아래 영역**에 2줄 키캡이 도킹됩니다.
3D 입체 베이지 키캡(윗면 그라데이션 + 아래 옆면 + 하이라이트)이고, 누르면 2dp 내려앉으며
짧은 햅틱 진동이 옵니다.

```
1줄: [Tab] [Space] [..] [▲] [PgUp] [F2 이름] [F3 보기] [F5 복사] [F6 이동]
2줄: [◀] [▼] [▶] [Enter] [PgDn] [F7 새폴더] [F8 삭제] [F9 찾기] [ZIP]
```

`◀`/`▶` = 패널 A/B 전환, `▲`/`▼` = 커서, `Enter` = 열기/진입, `Space` = 선택.
좁은(접은) 화면에서는 키를 줄이지 않고 **가로로 밀어** 나머지 키를 씁니다.

### 4. 폴드8 반접힘 노트북 모드 (Flex Mode)
- `Sensor.TYPE_HINGE_ANGLE` 로 **70°~145°** 반접힘을 자동 감지(63°/152° 히스테리시스,
  센서가 없는 기기는 조용히 무시) + 상단 `[노트북 ON/OFF]` 손 토글.
- 반접힘이면 **위쪽 절반은 좌·우 2패널 모니터**, **아래쪽 절반은 6행 풀 베이지 키보드**:

```
Esc / F1~F10 / Del
1~0 / ⌫
Tab / Q~P / .. / PgUp
전체 / A~L / Enter / PgDn
ZIP / Z~M / . / Space / ▲ / Home
한/영 / 최근파일 / Space / End / ◀ ▼ ▶
```

- `한/영` 을 켜면 두벌식 한글 자판이 되어 글쇠에 자모가 찍히고, 입력칸에는
  음절로 조합됩니다(`dkssud`→`안녕`, `rhk`→`과`, `rkqtk`→`갑사`). 100% Java 구현.
- 이름 입력·새 폴더·F9 찾기 창이 열려 있으면 **이 풀 키보드로 바로 입력**됩니다
  (시스템 키보드를 올리지 않고, 창은 키보드에 가리지 않게 패널 영역 위쪽에 뜹니다).
- 대화상자가 떠 있는 동안 글쇠는 그 창으로만 들어가 뒤 화면을 건드리지 않습니다.
  `Esc`=창 닫기, `Enter`=첫 단추, `⌫`=지우기, `◀▶`=커서 이동.
- 파일 목록에서 글자를 누르면 그 글자로 시작하는 항목으로 커서가 점프합니다(도스 방식).

## 화면과 조작

### 2패널
| 화면 | 배치 |
| --- | --- |
| 펼친 화면 (가로 ≥ 600dp) | 좌 \| 우 나란히 |
| 접은 화면 (가로 < 600dp) | 상 \| 하 + `[1칸 크게]` 토글 |
| 노트북 모드 | 위 절반 좌 \| 우 + 아래 절반 풀 키보드 |

- 왼쪽 기본 경로 `/storage/emulated/0`, 오른쪽 `/storage/emulated/0/Download`
- 상단 빠른 이동 `[내장] [다운로드] [사진] [문서] [최근 파일]`

### MDIR 방식 커서 이동
- 각 패널에 **반전 커서 막대**(청록 배경)가 있고, `▲ ▼` 는 커서를 한 줄씩 옮깁니다.
- **탭 한 번** = 그 줄로 커서 이동, **커서가 이미 있는 줄을 한 번 더 탭**(또는 `Enter`)
  = 폴더 진입 / 파일은 F3 보기. `..` 을 열면 상위 폴더로.
- `Space` = 지금 줄을 선택(노란 글씨 + `*`)하고 커서를 아래로. 여러 개 찍어 두고 F5/F6.

### 기능키
`[Tab 전환] [전체선택] [F2 이름] [F3 보기] [F5 복사] [F6 이동] [F7 새폴더] [F8 삭제] [F9 찾기] [ZIP] [정렬]`

- **F5 복사 / F6 이동**: 선택된 항목이 있으면 그것들, 없으면 **커서가 가리키는 항목**을
  **반대편 패널에 열려 있는 폴더**로 보냅니다. 확인 창에 `출발 경로 → (항목들) → 도착 경로`를 그대로 보여 줍니다.
- **F6 이동**: `rename` 먼저, 다른 볼륨(EXDEV)이면 복사 후 삭제로 자동 폴백.
- **F3 보기**: UTF-8 줄 번호 라인뷰(앞 256KB) · 이미지 · 이진 파일은 도스식 16바이트 헥사 덤프.
- **F9 찾기**: 현재 패널 폴더 아래 전체 검색(`*`, `?`, 부분 일치).
- **ZIP**: `.zip` 위에서 누르면 목록을 보여 주고 `[여기 풀기] [반대 패널]`, 아니면 선택 항목을 묶습니다.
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
│   │   ├── src/recent.rs   [최근 파일] 사용자 폴더 훑기 (v1.0.2)
│   │   └── src/zip/        ZIP 컨테이너 + CRC32 + DEFLATE 압축/해제 직접 구현
│   └── mdir-jni/           Java ↔ Rust 다리 (JSON 문자열)
├── app/
│   ├── AndroidManifest.xml
│   ├── app/mdir.keystore   릴리스 서명 키 (저장소에는 올리지 않는다)
│   └── src/com/hsh/mdir/
│       ├── MainActivity        화면 조립·조작·테마/키보드/노트북 모드·접힘 센서
│       ├── DirPanelView        패널 하나를 직접 그리는 캔버스 뷰
│       ├── Panel               패널 상태 모델 (Android 의존 없음)
│       ├── Dos                 색·글꼴·테마 팔레트
│       ├── DosDialog           도스 창 모양 확인/입력 상자 (외부 글쇠 입력 지원)
│       ├── Caps                베이지 키캡 그리기 (v1.0.2)
│       ├── KeyDock             2줄 도킹 키보드 (v1.0.2)
│       ├── FullKeyboard        6행 풀 키보드 (v1.0.2)
│       ├── Hangul              두벌식 한글 조합기 (v1.0.2, Android 의존 없음)
│       ├── MdirCore            JNI 다리
│       └── ViewerActivity      F3 보기
├── tools/                  아이콘·미리보기·APK 묶기·JNI/단위 시험
├── build.sh                aapt2 → javac → d8 → zipalign → apksigner
└── dist/mdir-1.0.2.apk
```

### 엔진 API (JNI 로 노출되는 것)
`list` · `copy` · `moveItems` · `deleteItems` · `renameItem` · `makeDir` ·
`readText` · `searchFiles` · `recentFiles` · `zipCreate` · `zipExtract` · `zipList` · `version`

모두 JSON 한 덩어리를 돌려줍니다: `{"ok":true,...}` 또는 `{"ok":false,"err":"한국어 메시지"}`.
`panic = "abort"` 로 빌드하므로 엔진 안에서는 panic 없이 Result 로만 흐릅니다.

## 빌드

필요한 것: Rust(arm64 target), Android SDK build-tools 34, platform android-34, NDK clang 래퍼, JDK 17.

```sh
sh build.sh              # Rust + 앱 전체 → dist/mdir-1.0.2.apk
sh build.sh --no-rust    # 앱만 다시 빌드
```

release 프로필은 `opt-level="z"`, `lto=true`, `codegen-units=1`, `panic="abort"`, `strip="symbols"`.
`tools/pack_apk.py` 는 `resources.arsc` 를 **비압축(ZIP_STORED)** 으로 넣어
`zipalign -c -v 4` 에서 `resources.arsc (OK)` 가 나오게 합니다.

### 서명
| 항목 | 값 |
| --- | --- |
| 키 파일 | `app/mdir.keystore` |
| alias | `mdir` |
| storepass / keypass | `mdir2026` |
| 인증서 | CN=MDIR, O=HSH88888 (RSA 2048, 10000일) |
| 서명 방식 | APK Signature Scheme v3 (minSdk 30) |

업데이트를 올릴 때는 같은 키를 써야 합니다. 키를 잃으면 기존 앱 위에 덮어 설치할 수 없습니다.

> v1.0.1 은 `AndroidManifest.xml` 의 `versionCode` 가 1 로 남아 있었습니다.
> v1.0.2 에서 `versionCode 3` / `versionName 1.0.2` 로 바로잡았으므로, 설치된
> v1.0.1 위에 그대로 덮어 설치됩니다.

## 시험

```sh
cd rust && cargo test -p mdir-core   # 엔진 28개
sh tools/unittest/run.sh             # 패널 23개 + 한글 조합기 24개 (JVM)
sh tools/jnitest/run.sh              # JNI 경계 39개 (JVM + libmdir.so)
```

- 목록/정렬/한글 파일명/경계(``, `/`, 숨김, 깨진 링크)
- 복사·이동·삭제·이름변경, 자기 하위 폴더 복사 금지, 시스템 경로 보호, 덮어쓰기/건너뛰기
- `[최근 파일]`: 최신순 정렬, `Android/data`·`Android/obb`·숨김 폴더 제외, 개수 제한
- 한글 조합: 겹모음(ㅘ)·겹받침(값)·받침 넘김(갑사)·홀로 선 자모·숫자/공백
- ZIP: 한글 이름, 폴더 구조, CRC, zip-slip 차단, zlib 동적 허프만 회귀 시험

## 알려진 한계

- **arm64-v8a 전용** — 32비트 기기에서는 설치되지 않습니다.
- 반접힘 자동 감지는 기기의 `TYPE_HINGE_ANGLE` 센서에 달려 있습니다. 센서가 없거나
  각도를 주지 않는 기기에서는 `[노트북]` 손 토글로 같은 화면을 씁니다.
- 아주 큰 저장소에서는 `[최근 파일]` 이 40,000 항목에서 멈춥니다(상태줄에 표시).
- ZIP64 미지원, 8MB 넘는 파일은 무압축 저장, 풀 때 수정 시각은 복원하지 않습니다.
- 파일 이름이 UTF-8 이 아니면(아주 드묾) `` 로 표시되고, 그 이름으로는 조작이 실패할 수 있습니다.
- 미리보기 이미지(`downloads/mdir-1.0.2-preview.png`)는 실제 화면 코드의 색·치수·글꼴을
  그대로 옮겨 그린 목업입니다. 실기기 캡처가 아닙니다.
