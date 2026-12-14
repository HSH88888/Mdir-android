package com.hsh.mdir;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.database.Cursor;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.MediaStore;
import android.provider.Settings;
import android.speech.RecognizerIntent;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewParent;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedInputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;

/**
 * MDIR v1.0.33 — 정통 도스 MDIR III 스타일 2패널 파일 관리자.
 *
 * v1.0.33 — 동영상 플레이어 아래 바 개편 + 아래 [파일 정보] 높이 끌기 (사용자 요청, 2026-12-15):
 *   · 동영상 화면의 **좌우 넘김(좌우 탭=이전/다음, 좌우로 밀어 넘기기)을 없앴다** — 하단 단추가 그 몫을 한다.
 *   · 아래 바를 사진 뷰어처럼 **두 줄**로: 1줄 `[-10초][◀ 이전][재생][16 / 1965][다음 ▶][+10초]`(좌우 대칭,
 *     가운데는 읽기 전용 위치 칸), 2줄 `[배속][비율][화면 회전][잠금][소리][밝기][종료]` (`PlayerBars`).
 *   · `[회전 0°]` → **[화면 회전]**(각도는 누를 때 짧은 안내로), `[잠금]` 은 1줄 → 2줄로.
 *   · `[배속]`·`[비율]` 을 누르면 바로 위에 **칩 목록**이 떠 한 번에 고르고, 같은 단추를 다시 누르면 순환.
 *   · `[소리]`·`[밝기]` 단추 **바탕에 값만큼 찬 게이지** — 좌우로 끌거나 왼쪽/오른쪽 탭으로 조절.
 *   · 화면 **왼쪽 절반을 위아래로 끌면 소리, 오른쪽 절반은 밝기** — 끄는 동안 수치·막대 오버레이,
 *     잠금 상태에서는 듣지 않는다 (`PlayerGesture`).
 *   · 아래 [파일 정보] 상자 위에 **높이 조절 손잡이** — 위아래로 끌어 키우고 줄이고, 두 번 탭 = 기본
 *     (`InfoGeom`·`BottomSplitHandle`, 저장은 `infoBottomDp`). 키운 높이에 맞춰 아이콘·줄 간격을 다시 잡는다.
 *
 * v1.0.32 — 제목줄에 버전·[업데이트] (사용자 요청, 2026-12-15:
 *   "제가 만드는 모든 앱에는 버전 표시해 주는 게 있었으면 좋겠어"):
 *   · 제목줄 오른쪽(`패널 A` 왼쪽)에 작은 도스 단추 **[업데이트]** — 왼쪽 `MDIR v1.0.32` 와
 *     함께 한 눈에 버전이 보인다(접힌 폴드 374dp 폭에서도 줄을 바꾸지 않는다).
 *   · 누르면 백그라운드에서 `releases/latest` 를 물어 **{@link AppUpdate}** 가 `tag_name`·`body`·
 *     `.apk` 주소를 읽고 지금 버전과 숫자로 견준다(연결·읽기 타임아웃 각 8초).
 *   · 최신 이하면 "최신 버전입니다 (v1.0.32)", 더 높으면 새 버전명·변경 요약 + **[설치]/[취소]**.
 *     [설치] 는 `.apk` 를 앱 캐시 폴더에 받아 `MdirProvider` 로 설치기에 넘긴다(`installApk`).
 *   · 인터넷이 없거나 응답이 이상하면 크래시 없이 안내 창(직접 받을 주소 포함)을 띄운다.
 *
 * v1.0.31 — 사진 크게 보기의 아래 바 단추 (사용자 요청, 2026-12-15):
 *   · `[자동 꺼짐]` → **[자동 넘김]** — 누르면 **기본 3초**로 켜지고(노란 단추 `자동 넘김 3초`),
 *     다시 누르면 꺼진다. 양옆 **`[◀]` `[▶]`** 로 간격을 1초씩 조절(1~30초, 실시간 반영).
 *   · `[회전 0°]` → **[회전하기]** — 단추에는 각도 숫자를 쓰지 않는다(정보 줄이 `회전 90°` 를 보여 준다).
 *     `Slideshow.toggle()`·`bump()` · `PhotoBars.AUTO_MINUS/AUTO_PLUS` 참고.
 *
 * v1.0.30 — 키보드 4종을 [없음] [기본] [두 줄] [쿼티] 로 정리 (사용자 요청, 2026-12-15):
 *   · 오른쪽 아래 한손 3×4 베이지 **박스 키보드를 없앴다**(`BoxKeyboard`·`BoxLayout` 삭제).
 *     사용자가 말한 "박스"는 사실 **파란 도스 기능키 줄**이었고, 그 줄이 이제 [기본] 이다.
 *   · `0 = 없음` 은 아래에 **아무 키보드도 기능키 줄도 없이** 목록이 100% 를 쓴다.
 *   · `1 = 기본` 은 `buildKeyBar()`+`buildFnBar()` 파란 도스 기능키 줄, `2 = 두 줄` 은
 *     베이지 `KeyDock`, `3 = 쿼티` 는 6행 `FullKeyboard`. [키보드] 는 `keyboardMode != 0` 일 때 노란색.
 *
 * v1.0.29 — 사용자가 한 번에 정한 6가지 (2026-12-15):
 *   · **[키보드] 4종** — [노트북] 단추를 없애고, [키보드] 를 누르면 바로 아래에
 *     네 칸이 뜬다(`showKeyPicker`·`setKeyboardMode`). (v1.0.30 에서 [없음] [기본] [두 줄] [쿼티] 로 정리)
 *   · **[연결] 창 버그** — 닫기 단추를 더하고, 닫기·바깥 누름·뒤로 가기(`index < 0`)로 닫을 때
 *     연결을 전부 지우고 창을 다시 띄우던 것을 **그냥 닫기**로 고쳤다. 창은 모두 `overlayHost()`
 *     에 얹고, `DosDialog` 가 새 창을 띄우기 전에 남은 창을 닫아 검정 막이 겹치지 않는다.
 *   · **모든 확장자 연결** — 사진·동영상뿐 아니라 글(.txt .md .json …)과 .pdf .hwp .mp3 까지
 *     [MDIR 보기] ↔ [다른 앱 선택] 을 묻고, 다른 앱은 **패키지명까지 기억**한다(`ExtLink.APP_PKG`).
 *   · **동영상 [종료]** — 제어 바 맨 끝에 큰 [종료] 단추(`PlayerBars.CLOSE`).
 *     `영상`·`영상파일`·`최근파일`·`검색` 목록에서도 그 목록의 모든 영상으로 ◀ ▶ 가 된다.
 *   · **복사/잘라내기 → 붙여넣기·롱탭 메뉴·공유** — `Clip` 클립보드, 툴바 [붙여넣기],
 *     파일 길게 누르기 메뉴(열기·연결·복사·잘라내기·붙여넣기·이름·삭제·공유·선택·새 폴더),
 *     ACTION_SEND 공유. 키보드를 [없음] 으로 꺼 두어도 모든 조작이 된다.
 *   · **이름·차례** — 1열 `최근파일`·`파일정보`, 보기 줄 `자세히 간단 아이콘 아·- 아·+ 가·- 가·+`.
 *     저장된 옛 이름은 `ToolBar.canonical` 이 새 이름으로 옮긴다.
 *
 * v1.0.28 — [파일 정보] 영상 소리·경계선 손잡이 (사용자 요청 2건, 2026-12-14):
 *   · 인라인 영상(`InfoVideo`)이 **처음엔 늘 무음**(`setVolume(0, 0)`), 영상 오른쪽 아래에 **반투명
 *     스피커 단추**(44dp, Canvas 로 그린 스피커/✕) — 탭하면 무음 ↔ 소리. 영상 탭은 예전대로 재생/일시정지,
 *     다른 파일로 옮기거나 멈추면 다시 무음으로 시작한다(`VideoSound` · `SpeakerGeom` · `SpeakerButton`).
 *   · 경계선 손잡이 눈금을 **3줄 → 13줄**(10줄 추가) — 세로로 48dp 짜리 줄무늬가 되어 잡기 쉽다(`SplitGeom.TICKS`).
 *
 * v1.0.27 — [사진 크게 보기] 쓰기 편하게 (사용자 요청 2건):
 *   · 2줄 맨 오른쪽에 **[종료]** — 접은 화면에서도 한 손으로 바로 닫는다([✕]·뒤로 가기와 같은 동작).
 *     여섯 칸이 된 2줄 폭은 글자 길이에 비례해 나뉘므로(`PhotoBars.row2Weights`) 글이 잘리지 않는다.
 *   · 한 번 탭으로 넘기는 구역을 **좌우 1/3 → 양 끝 20%** 로 줄였다(가운데 60% = 바 토글·두 번 탭 확대).
 *     손가락으로 밀어 넘기는 스와이프는 가운데에서도 그대로 된다. 동영상 플레이어의 1/3 탭은 그대로다.
 *
 * v1.0.26 — [최근폴더] 와 목록 속도:
 *   · **[최근폴더]** — 상단 1열 `[최근 파일]` 바로 뒤. `MediaStore.Files` 를 `_size > 0`·
 *     `date_modified DESC` 로 읽어 부모 폴더별로 모은 뒤 **가장 최근 파일이 추가·수정된 폴더 순**
 *     으로 보여 준다(숨김·`Android/data`·`Android/obb`·`LOST.DIR` 은 [최근 파일] 과 같은 규칙으로 제외).
 *     폴더 행은 `isDir = true` 라 탭·Enter 로 그 폴더에 들어간다([사진폴더] 와 같은 UX).
 *   · **[사진폴더] 속도** — `mediaStoreRows` 가 레코드마다 `File.isFile()` 로 디스크를 확인하던
 *     병목(3만~10만 번)을 없앴다. 미완성 파일은 SQL 쿼리의 `_size > 0` 이 거르고,
 *     [사진폴더] 만 다 모은 폴더에 `isDirectory()` 로 한 번씩 확인한다.
 *
 * v1.0.18 — 툴바 정리와 [음성 명령] 키 (사용자 확정안):
 *   · 상단 툴바에서 **[글자]** 표시(`글자 9.0`)를 뺐다 — 크기는 [가-]/[가+] 로 바꾸고,
 *     지금 값은 맨 아래 상태줄(`자세히 글자 9.0`)에 그대로 나온다.
 *   · **[연결]** 을 보기 줄에서 1줄 `최근 파일` 바로 뒤로 올렸고, **[가-] [가+] [아-] [아+]** 를
 *     [아이콘] 옆 한 묶음으로 모았다.
 *   · 상단 **[🎤]** 를 빼고 **아래 도킹 키보드 1행 2칸을 [음성 명령]** 으로 바꿨다
 *     (`KeyLayout` 토큰 `VOICE` → `onPadKey` → `startVoice()`). F1 도움말은 노트북 6행
 *     풀 키보드(`FullKeyboard`)에 그대로 있다.
 *
 * v1.0.13 — 사진·음악·영상 여섯 단추(`doMedia`)가 저장소를 훑는 대신 안드로이드 `MediaStore`
 *   (`Images`·`Audio`·`Video`)에 묻는다 — `_data`·`_display_name`·`_size`·`date_modified` 를
 *   `date_modified DESC` 순으로 받아 실존하는 파일만 최신순으로 담고, [사진폴더] 는 부모 폴더별로
 *   모아 가장 최신 파일이 든 폴더부터 보여 준다. 목록 다듬기는 순수 자바 `MediaStoreQuery`,
 *   못 읽으면(SecurityException·커서 null·0건) v1.0.12 의 Rust `mediaFiles`·`mediaFolders` 로 폴백한다.
 *
 * v1.0.11 — 겹침 판(`overlayHost`): 사진 크게 보기·동영상 플레이어를 떼지 않는 판에 얹는다.
 *   회전·반접힘으로 `buildUi()` 가 화면을 다시 그려도 두 겹침은 창에 붙은 채 남아,
 *   재생 중인 동영상의 Surface 가 살아 있다(넘기다 다운되던 것의 원인).
 *
 * v1.0.9 에서 더한 것 — 사진·동영상 열기 선택, 자체 동영상 플레이어, 아이콘 격자 보기, F1 도움말:
 *   · 목록에서 **사진**을 열면 도스 선택 창으로 [MDIR 사진 뷰어] ↔ [다른 앱으로 열기] 를,
 *     **동영상**을 열면 [MDIR 동영상 플레이어] ↔ [다른 앱으로 열기] 를 고른다.
 *     '이 확장자를 늘 이렇게 열기'를 고르면 확장자별로 기억하고, 상단 [연결] 에서 다시 바꾼다.
 *   · 사진 뷰어에 [회전] 을 더해 0°→90°→180°→270° 로 돌려 보고, 회전한 채로 확대·패닝한다.
 *   · 동영상은 내장 플레이어(MediaPlayer + TextureView)로 — 재생/일시정지·시크바·-10초/+10초·
 *     배속·비율·회전·소리·밝기·화면 잠금·같은 폴더 이전/다음을 한 화면에서 다룬다.
 *   · 상단 [아이콘] — 2~8열 격자로 사진·동영상 썸네일과 도스 아이콘을 본다(화면에 보이는 타일만
 *     뒤에서 읽어 3,000장 폴더도 끊기지 않음). 두 손가락 핀치로도 열 수가 바뀐다.
 *   · [F1 도움말] — MDIR 설명과 사용법을 도스 창으로 본다.
 *
 * 조작 흐름(도스 그대로):
 *   탭 한 번 = 커서 이동, 커서가 있는 줄을 한 번 더 탭(또는 Enter) = 폴더 진입 / 파일은 그 형식을 여는
 *   안드로이드 앱으로 열기(.apk 는 설치기), F3 = 늘 내장 보기
 *   Space = 선택(여러 개 찍기) 후 커서 아래로
 *   F5/F6 = 선택한 것(없으면 커서 항목)을 반대편 패널 폴더로 복사/이동
 *
 * v1.0.7 에서 더한 것 — 외장 메모리(SD카드·USB OTG)와 사진 크게 보기:
 *   · 상단 [외장] — StorageManager 로 꽂힌 외장 볼륨을 찾아 목록에 연다. 모든 파일 접근 권한이
 *     켜져 있으면 /storage/&lt;볼륨ID&gt; 를 그대로 열어 내장과 똑같이 복사·이동·삭제가 되고,
 *     막혀 있으면 안드로이드 폴더 선택(SAF)으로 그 볼륨의 맨 위 폴더를 골라 받은 권한으로 연다
 *     (받아 둔 URI 는 저장해 두어 다음부터 바로 열린다).
 *   · [파일 정보] 의 그림 썸네일을 탭하면 화면 가운데 큰 팝업(ImagePopup)으로 그 사진을 띄운다 —
 *     두 손가락 확대·축소, 두 번 탭 2.5배, 파일 이름·해상도·용량·배율 표시, [✕]·바깥 탭으로 닫기.
 *
 * v1.0.6 에서 바뀐 것 — 화면 폭에 맞춘 툴바와 오른쪽 [파일 정보] 패널:
 *   · 상단 툴바가 화면 가로 폭에 맞춰 스스로 줄을 바꾼다(BarFlow = FlowRow). 폭이 넓으면
 *     (펼친 폴드·가로) 1~2줄로 위쪽부터 채워 오른쪽이 비지 않고, 좁으면(접힘·세로) 2~3줄로
 *     자연스럽게 내려간다. [∨] 는 첫 줄 오른쪽 끝에 그대로 고정.
 *   · 폭이 충분하면(560dp 이상 — 펼친 폴드·가로) [파일 정보]가 목록 오른쪽 **세로 패널**로
 *     옮겨 간다(아이콘·이름·경로·종류·크기·수정·권한). 패널 위 모서리의 [▶]/[◀] 단추로
 *     접었다 펼 수 있고, 접으면 폭 26dp 손잡이만 남아 목록이 그만큼 넓어진다.
 *     좁은 화면(접힘·세로)에서는 예전처럼 패널 아래 한 줄 상자다.
 *
 * v1.0.5 에서 더한 것:
 *   · `.apk` 를 누르면 안드로이드 패키지 설치기 — content:// URI + REQUEST_INSTALL_PACKAGES,
 *     '출처를 알 수 없는 앱 설치' 가 꺼져 있으면 설정 화면으로 안내하고 돌아오면 설치를 이어 간다.
 *   · 그 밖의 파일(.pdf·.hwp·사진·동영상·소리 …)은 확장자에 맞는 MIME 으로 다른 앱에서 열고,
 *     그 형식을 다루는 앱이 없으면 내장 보기(ViewerActivity)로 조용히 돌아온다.
 *   · F3 보기는 예전 그대로 — 늘 내장 줄·헥사·이미지 보기.
 *
 * v1.0.4 에서 바뀐 것:
 *   · 상단 툴바 — 늘 보이는 줄은 둘: [내장 다운로드 사진 문서 최근 파일] …… [∨] 와
 *     [가- 가+ 글자 N.N 자세히 간단]. [∨] 내림은 가운데 [1칸 상·하 좌·우 테마 키보드 노트북]
 *     줄만 펼치고 접는다(1·3줄 사이에 끼어 들어간다). 권한 안내 줄은 권한이 꺼졌을 때만 나온다.
 *     줄마다 폭이 모자라면 가로로 밀어 쓴다.
 *   · 1칸 크게 — 비활성 패널을 완전히 숨겨 활성 패널 하나가 목록 영역을 100% 차지한다
 *     (v1.0.3 은 아래 25% 를 비활성 패널이 계속 차지했다). Tab/◀▶ 로 A↔B 를 바꾼다.
 *   · 툴바 버튼을 12.5sp·여백 6dp 로 줄여 한 줄에 들어가게 하고, 줄 높이를 38dp 로 고정해
 *     글자·버튼이 겹치거나 잘리지 않게 했다.
 *
 * v1.0.3 에서 바뀐 것:
 *   · 분할·한 화면 자유 전환 — 접힘/펼침과 상관없이 상단 [1칸] [상·하] [좌·우] 로
 *     배치를 그때그때 바꾼다(펼친 화면에도 `1칸 크게`가 생겼다).
 *   · 글자 확대·축소 — 파일 목록 위 [가-] [가+], 그리고 목록에서 두 손가락 핀치.
 *     고른 크기는 mdir_prefs["fontsp"] 에 저장된다.
 *   · 정통 간단 보기 — [자세히] [간단] 으로 이름만 다단 열(2패널 2열, 1칸 크게 3~4열)
 *     로 촘촘히 본다. 커서 항목의 전체 이름·크기·수정시각은 맨 아래 상태줄에 나온다.
 *   · 2줄 도킹 베이지 키보드가 기본값 ON — 처음 켜면 바로 도킹된 채로 시작하고,
 *     상단 [키보드 ON/OFF] 로 사용자가 직접 끌 수 있다(끈 상태는 저장된다).
 *   · 키 배치를 오른손 엄지 기준으로 — `..`·Space·Enter·PgUp/PgDn·방향키(▲◀▼▶)를
 *     모두 오른쪽 네 칸에 모았다(KeyDock 의 9×2 배치).
 *
 * v1.0.2 에서 더한 것:
 *   · [최근 파일]  — 사용자 폴더를 순수 Rust 로 훑어 최근에 고친 파일 60개
 *   · [파랑/블랙]  — 코발트 블루 ↔ OLED 리얼 블랙 테마
 *   · 2줄 도킹 베이지 기계식 키보드 (켜고 끄기)
 *   · 폴드8 반접힘 노트북 모드 — 위 절반 2패널 + 아래 절반 6행 풀 키보드
 */
public class MainActivity extends Activity implements DirPanelView.Listener {

    private static final String PREF = "mdir_prefs";
    private static final String ROOT_PATH = "/storage/emulated/0";
    private static final String DOWNLOAD_PATH = "/storage/emulated/0/Download";

    /** 패널 배치 — 사용자가 아직 고르지 않았다(화면 폭을 따른다). */
    static final int LAYOUT_AUTO = -1;
    /** 상·하 2패널 */
    static final int LAYOUT_V = 0;    /** 좌·우 2패널 */
    static final int LAYOUT_H = 1;
    /** 1칸 크게 (활성 패널이 넓게) */
    static final int LAYOUT_BIG = 2;

    /** 글자 크기 기본값 (sp). */
    static final float FONT_SP_DEFAULT = 13.5f;

    /** 화면에 보이는 버전 — 제목줄·[업데이트]·시작 안내 줄에 쓴다. (v1.0.19 → v1.0.33) */
    static final String VERSION_NAME = "v1.0.33";

    // ── v1.0.30 키보드 4종 ([키보드] 단추 → [없음] [기본] [두 줄] [쿼티])
    /** 키보드도 도스 기능키 줄도 없이 목록이 100% 를 쓴다. */
    static final int KEY_NONE = 0;
    /** 파란 도스 기능키 줄 ({@code buildKeyBar()}+{@code buildFnBar()}) — 기본. */
    static final int KEY_BASIC = 1;
    /** 2줄 도킹 베이지 키보드 ({@link KeyDock}). */
    static final int KEY_TWO = 2;
    /** 6행 풀 키보드 ({@link FullKeyboard}). */
    static final int KEY_QWERTY = 3;
    /** 저장 열쇠 이름. */
    static final String PREF_KEYMODE = "keymode";
    /** 키보드 이름 — 선택 팝업·안내 문구. */
    static String keyModeName(int mode) {
        if (mode == KEY_BASIC) return "기본";
        if (mode == KEY_TWO) return "두 줄";
        if (mode == KEY_QWERTY) return "쿼티";
        return "없음";
    }
    /** v1.0.7 — 외장 메모리 폴더 선택(ACTION_OPEN_DOCUMENT_TREE) 요청 코드. */
    private static final int REQ_EXT_TREE = 1207;
    /** v1.0.18 — 도킹 키보드 [음성 명령] 키·말로 찾기(ACTION_RECOGNIZE_SPEECH) 요청 코드. */
    private static final int REQ_VOICE = 1215;
    /** 상단 툴바 한 줄 높이 (dp) — 버튼·글자가 겹치지 않게 줄마다 고정한다. */
    static final int BAR_ROW_DP = 38;
    /** 줄 안쪽 위·아래 여백 (dp) — 줄끼리 버튼이 붙지 않게. */
    static final int BAR_ROW_PAD = 2;
    /** [파일 정보] 창 높이 (dp) — 좁은 화면의 패널 아래, 키보드 위. 글자 크기에 따라 늘어난다. */
    static final int INFO_H_DP = InfoText.BASE_H_DP;
    /** 오른쪽 [파일 정보] 패널 위 접기/펴기 단추 줄 높이 (dp). */
    static final int INFO_HEAD_DP = 22;

    private final Panel[] panels = new Panel[2];
    private final DirPanelView[] views = new DirPanelView[2];
    private final Hangul hangul = new Hangul();

    private int active = 0;
    private int sortKey = MdirCore.SORT_NAME;
    private boolean sortDesc = false;
    private boolean showHidden = false;
    /** 사용자가 고른 배치 (LAYOUT_AUTO 면 화면 폭을 따른다). */
    private int layoutPref = LAYOUT_AUTO;
    /** 지금 그려지고 있는 배치. */
    private int layout = LAYOUT_V;
    /** 패널을 좌·우로 나눴는가 — 패널 방향과 [◀▶] 패널 전환의 기준. */
    private boolean wide = false;
    /** 글자 크기 (sp) — [가-]/[가+]·핀치로 바꾸고 mdir_prefs 에 저장한다. */
    private float fontSp = FONT_SP_DEFAULT;
    /** 간단 보기 — 크기·날짜 열을 숨기고 이름만 다단 열. */
    private boolean simpleView = false;
    /** 상단 툴바를 [∨] 로 펼쳤는가 — 가운데 배치·환경 줄이 나온다. */
    private boolean barOpen = false;
    /** [파일 정보] — 커서 항목의 아이콘·경로·크기·날짜를 보여 준다(좁으면 아래, 넓으면 오른쪽). */
    private boolean showInfo = false;
    /** v1.0.12 — [버튼 설정]에서 꺼 둔 툴바 단추 이름들 (`barhidden`). */
    private java.util.LinkedHashSet<String> barHidden = new java.util.LinkedHashSet<>();
    /** v1.0.12 — [버튼 설정] 창 (떠 있지 않으면 null). */
    private BarSetupDialog barSetup;
    /** v1.0.19 — 사용자가 [순서 변경] 으로 정한 툴바 차례 (`bar_order`). */
    private String[] barOrder = ToolBar.defaultOrder();
    /** v1.0.22 — 사용자가 정한 구역별 칸 수 `[1열, 접히는 부분, 보기 줄]` (`bar_zone_counts`). */
    private int[] barZoneCounts = BarPrefs.defaultCounts();
    /** v1.0.19 — [순서 변경] 창 (떠 있지 않으면 null). */
    private BarOrderDialog barOrderDialog;
    /** v1.0.19 — 지금 그려진 툴바 상자 (순서 변경 때 이 상자만 다시 그린다). */
    private View toolBarBox;
    /** 오른쪽 세로 [파일 정보] 패널을 펼쳐 두었는가 — 접으면 폭 26dp 손잡이만 남는다(v1.0.6). */
    private boolean infoSideOpen = true;
    /**
     * v1.0.24 — 경계선을 끌어 정한 [파일 정보] 폭 (dp). 0 이면 아직 고른 적 없음(기본 폭).
     * 기본값(화면 34%, 240~300dp)은 그대로이고, 사용자가 끌어 바꾼 폭만 `infosidew` 로 저장한다.
     */
    private int infoSideDp;
    /** 지금 그려진 오른쪽 [파일 정보] 패널과 그 왼쪽 경계선 손잡이 (없으면 null). */
    private View splitSide;
    private SplitHandle splitHandle;
    /**
     * v1.0.33 — 아래 [파일 정보] 상자 높이 (dp). 0 이면 아직 고른 적 없음(기본 = `InfoText.heightDp`).
     * 상자 위 경계선 손잡이를 위아래로 끌어 바꾸고 `infoBottomDp` 로 저장한다.
     */
    private int infoBottomDp;
    /** 지금 그려진 아래 [파일 정보] 경계선 손잡이 (없으면 null). */
    private View infoHandle;
    /** 지금 보이는 아래 상자 높이 (dp) — 끌기 시작값과 안내 글자에 쓴다. */
    private int infoShownDp;
    /** 끌기 시작할 때의 높이 (dp) — 손잡이가 주는 누적 이동량의 기준. */
    private int infoDragStartDp;
    private boolean infoDragStarted;
    /** 끌기 시작할 때의 폭 (dp) — 손잡이가 주는 누적 이동량의 기준. */
    private int dragStartDp;
    private boolean dragStarted;
    /** v1.0.5 — '출처를 알 수 없는 앱 설치' 설정에서 돌아오면 이어서 설치할 .apk 경로. */
    private String pendingInstall;
    /** 그 설정 화면을 열어 두고 돌아오기를 기다리는 중인가. */
    private boolean awaitingInstallReturn;
    /** v1.0.32 — 제목줄 오른쪽 [업데이트] 단추 (없으면 null). */
    private TextView updateKey;
    /** v1.0.32 — 지금 GitHub 에 물어보는 중인가 — 두 번 눌러도 한 번만 나가게. */
    private boolean updateBusy;
    private int lastPermState = -1;

    // ── v1.0.2 상태
    private boolean blackTheme = false;
    /**
     * v1.0.30 — 키보드 4종 (사용자가 [키보드] 단추로 고른다).
     * `0 = 없음`(아무것도 없음) · `1 = 기본`(파란 도스 기능키 줄) · `2 = 두 줄`(KeyDock) · `3 = 쿼티`(FullKeyboard).
     * 예전의 `keys`(ON/OFF) 저장값은 읽을 때 옴긴다 — true → 2(두 줄), false → 1(기본).
     * (v1.0.28 에서 `keys=false` 도 파란 기능키 줄을 보여 주었기 때문에 false 는 '기본' 이 맞다.)
     * v1.0.29 에서 저장된 `1`(박스)은 박스가 없어졌으므로 그대로 `1`(기본)으로 읽힌다.
     */
    private int keyboardMode = KEY_BASIC;
    /** 반접힘(폴드8) — 예전 [노트북] 단추가 수동으로 켜던 것을 이제는 각도 센서만 본다. */
    private boolean halfFold = false;
    private boolean koreanInput = false;
    /** [키보드] 4종 선택 팝업 (떠 있지 않으면 null). */
    private View keyPicker;
    /** v1.0.29 — 복사·잘라내기 해 둔 경로들 (클립보드). */
    private final Clip clip = new Clip();
    private SensorManager sensorMgr;
    private Sensor hingeSensor;

    private FrameLayout root;
    /** 창(확인·이름 입력)이 겹치는 영역 — 베이지 키보드는 이 영역 밖에 두어 가리지 않는다. */
    private FrameLayout stage;
    private LinearLayout panelsBox;
    private TextView statusMsg;
    private TextView statusInfo;
    /** 간단 보기에서 커서 항목의 전체 이름 — 상태줄 첫 줄 왼쪽. */
    private TextView statusItemName;
    /** 같은 줄 오른쪽 — 크기·수정시각. */
    private TextView statusItemMeta;
    private TextView activeBadge;
    private DosDialog dialog;
    private FullKeyboard fullKb;
    /** [파일 정보] 창 — 꺼져 있으면 null. */
    private FileInfoView infoView;
    /** v1.0.24b — [파일 정보] 안에서 영상을 바로 재생하는 TextureView+MediaPlayer (없으면 null). */
    private InfoVideo infoVideo;
    /** v1.0.7 — 사진 크게 보기 팝업 (떠 있지 않으면 null). */
    private ImagePopup imagePopup;
    /** 이 팝업을 연 패널 — 사진을 넘길 때 그 패널 커서를 따라 움직인다. */
    private int imagePanel = 0;
    /** v1.0.7 — 마지막으로 확인한 외장 볼륨 경로 (툴바 [외장] 켜짐 표시에 쓴다). */
    private final ArrayList<String> extPaths = new ArrayList<>();
    /** v1.0.7 — [모든 파일 권한]을 켜러 설정에 다녀오면 [외장]을 한 번 다시 연다. */
    private boolean pendingExternal;
    /** v1.0.9 — 아이콘(격자) 보기 — 켜져 있으면 목록 대신 타일 격자로 본다. */
    private boolean iconView = false;
    /** v1.0.9 — 아이콘 열 수 (2·3·4·5·6·8). v1.0.14 — {@link IconGrid#AUTO} 이면 화면 폭으로 자동. */
    private int iconCols = IconGrid.AUTO;
    /** v1.0.14 — 사용자가 아직 열 수를 직접 고르지 않았는가 (자동). */
    private boolean iconAuto = true;
    /** 툴바 [아이콘] 단추 — 지금 열 수를 보여 주려고 들고 있는다. */
    private TextView iconLabel;
    /** v1.0.9 — 확장자별 연결 프로그램 기억 (`[연결]` 창에서 바꾸다). */
    private ExtLink extLink = new ExtLink();
    /** v1.0.9 — 내장 동영상 플레이어 (떠 있지 않으면 null). */
    private VideoPlayer videoPlayer;
    /**
     * v1.0.11 — 사진 크게 보기·동영상 플레이어를 얹는 **떼지 않는** 겹침 판.
     *
     * v1.0.10 까지는 두 겹침을 root 에 바로 얹어서, 회전·반접힘으로 buildUi() 가 화면을 다시
     * 그릴 때 root.removeAllViews() 가 겹침까지 창에서 떼어 냈다 — TextureView 의 Surface 가
     * 사라져 재생이 끊기고(기기에 따라 강제 종료) 사진 팝업도 닫혔다. 이제 buildUi() 는
     * 이 판만은 그대로 두고 그 아래 화면만 다시 그린 뒤 맨 위로 올린다.
     */
    private FrameLayout overlayHost;

    // ────────────────────────────────────────────── 수명주기

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        loadPrefs();
        Dos.applyTheme(blackTheme);

        panels[0] = new Panel(ROOT_PATH);
        panels[1] = new Panel(dirExists(DOWNLOAD_PATH) ? DOWNLOAD_PATH : ROOT_PATH);

        root = new FrameLayout(this);
        root.setBackgroundColor(Dos.BG);
        setContentView(root);
        overlayHost();          // v1.0.11 — 겹침 판을 먼저 만들어 둔다(회전해도 안 떼진다)
        buildUi();

        loadPanel(0);
        loadPanel(1);
        setMsg("MDIR " + VERSION_NAME + " — 탭=커서, 한 번 더 탭=앱으로 열기, F3=내장 보기, Space=선택, F5/F6=반대편으로");
    }

    @Override
    protected void onResume() {
        super.onResume();
        refreshExtPaths();
        int state = hasAllFiles() ? 1 : 0;
        if (lastPermState != -1 && state != lastPermState) {
            buildUi();
            loadPanel(0);
            loadPanel(1);
        }
        lastPermState = state;
        registerHinge();
        retryPendingInstall();
        // [외장] 창에서 [모든 파일 권한]을 고르고 돌아왔으면 그대로 한 번 다시 열어 본다.
        if (pendingExternal) {
            pendingExternal = false;
            if (hasAllFiles() && stage != null) doExternal();
        }
    }

    @Override
    protected void onPause() {
        unregisterHinge();
        stopInfoVideo();          // v1.0.24b — [파일 정보] 영상도 앱이 가리면 멈춘다
        super.onPause();
    }

    @Override
    public void onConfigurationChanged(Configuration cfg) {
        super.onConfigurationChanged(cfg);
        buildUi();
        // v1.0.11 — 겹침(재생 중인 동영상·떠 있는 사진)은 buildUi() 가 건드리지 않는다.
        //  화면 크기만 새로 맞추고, 동영상이면 전체화면 시스템 바를 다시 숨긴다.
        if (videoPlayer != null) videoPlayer.onConfigChanged();
        if (imagePopup != null) imagePopup.onConfigChanged();
    }

    private void loadPrefs() {
        SharedPreferences p = getSharedPreferences(PREF, MODE_PRIVATE);
        sortKey = p.getInt("sort", MdirCore.SORT_NAME);
        sortDesc = p.getBoolean("desc", false);
        showHidden = p.getBoolean("hidden", false);
        blackTheme = p.getBoolean("black", false);
        // v1.0.30 — 키보드 4종. 예전 `keys`(ON/OFF) 저장값이 있으면 옴긴다.
        int km = p.getInt(PREF_KEYMODE, -1);
        if (km < KEY_NONE || km > KEY_QWERTY) {
            km = p.getBoolean("keys", true) ? KEY_TWO : KEY_BASIC;
        }
        keyboardMode = km;
        // v1.0.12 — 처음 깐 화면은 1칸(LAYOUT_BIG). 사용자가 상·하·좌·우를 고르면 그대로 저장·유지된다.
        layoutPref = p.getInt("layout", LAYOUT_BIG);
        if (layoutPref < LAYOUT_AUTO || layoutPref > LAYOUT_BIG) layoutPref = LAYOUT_BIG;
        fontSp = DirPanelView.clampSp(p.getFloat("fontsp", FONT_SP_DEFAULT));
        simpleView = p.getBoolean("simple", false);
        iconView = p.getBoolean("icons", false);
        // v1.0.14 — 열 수는 처음에 자동(화면 폭). [아-]/[아+]/핀치로 고르면 그 값을 기억한다.
        iconAuto = p.getBoolean("iconauto", true);
        int savedCols = p.getInt("iconcols", IconGrid.AUTO);
        if (savedCols <= IconGrid.AUTO) iconAuto = true;
        iconCols = iconAuto ? IconGrid.AUTO : IconGrid.clampCols(savedCols);
        if (iconView) simpleView = false;      // 둘은 함께 켜지지 않는다
        extLink = ExtLink.decode(p.getString("extlink", ""));
        barOpen = p.getBoolean("baropen", false);
        showInfo = p.getBoolean("info", false);
        infoSideOpen = p.getBoolean("infoside", true);
        infoSideDp = p.getInt("infosidew", 0);       // v1.0.24 — 끌어서 정한 폭 (0 = 기본)
        infoBottomDp = p.getInt("infoBottomDp", 0);   // v1.0.33 — 아래 상자 높이 (0 = 기본)
        barHidden = BarPrefs.decode(p.getString("barhidden", ""));
        // v1.0.22 — 차례와 구역 칸 수는 함께 읽는다. 칸 수가 없던 예전 저장값이면
        // 기본 [9, 16, 7] 로 읽고 차례는 예전처럼 구역 차례로 다시 모은다.
        String savedCounts = p.getString(BarPrefs.COUNTS_KEY, "");
        barZoneCounts = BarPrefs.decodeCounts(savedCounts);
        barOrder = BarPrefs.decodeOrder(p.getString(BarPrefs.ORDER_KEY, ""), savedCounts);
        barZoneCounts = BarPrefs.sanitizeCounts(barZoneCounts, barOrder.length);
    }

    private void savePrefs() {
        getSharedPreferences(PREF, MODE_PRIVATE).edit()
                .putInt("sort", sortKey)
                .putBoolean("desc", sortDesc)
                .putBoolean("hidden", showHidden)
                .putBoolean("black", blackTheme)
                .putInt(PREF_KEYMODE, keyboardMode)
                .putInt("layout", layoutPref)
                .putFloat("fontsp", fontSp)
                .putBoolean("simple", simpleView)
                .putBoolean("icons", iconView)
                .putBoolean("iconauto", iconAuto)
                .putInt("iconcols", iconAuto ? IconGrid.AUTO : iconCols)
                .putString("extlink", extLink.encode())
                .putBoolean("baropen", barOpen)
                .putBoolean("info", showInfo)
                .putBoolean("infoside", infoSideOpen)
                .putInt("infosidew", infoSideDp)
                .putInt("infoBottomDp", infoBottomDp)
                .putString("barhidden", BarPrefs.encode(barHidden))
                .putString(BarPrefs.ORDER_KEY, BarPrefs.encodeOrder(barOrder, barZoneCounts))
                .putString(BarPrefs.COUNTS_KEY, BarPrefs.encodeCounts(barZoneCounts))
                .apply();
    }

    private static boolean dirExists(String path) {
        try {
            return new File(path).isDirectory();
        } catch (RuntimeException e) {
            return false;
        }
    }

    static boolean hasAllFiles() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            return Environment.isExternalStorageManager();
        }
        return true;
    }

    /** 노트북 모드인가 — 폴드가 70°~145° 로 반쯤 접혔을 때(자동). */
    private boolean laptopMode() {
        return halfFold;
    }

    // ──────────────────────────────────── 배치 (1칸 크게 / 상·하 / 좌·우)

    /** 화면 폭을 보고 고르는 기본 배치 — 600dp 이상이거나 노트북 모드면 좌·우. */
    private int autoLayout() {
        Configuration c = getResources().getConfiguration();
        return (c.screenWidthDp >= 600 || laptopMode()) ? LAYOUT_H : LAYOUT_V;
    }

    /** 사용자가 고른 배치, 고르지 않았으면 화면 폭을 따른다. */
    private int resolveLayout() {
        return layoutPref >= 0 ? layoutPref : autoLayout();
    }

    /** 이 배치에서 패널을 좌·우로 나누는가 (1칸 크게는 화면이 가로로 넓으면 좌·우). */
    private static boolean horizontalSplit(int lay, Configuration c) {
        if (lay == LAYOUT_H) return true;
        if (lay == LAYOUT_V) return false;
        return c.screenWidthDp >= 600 || c.screenWidthDp > c.screenHeightDp;
    }

    /** 상단 [1칸] [상·하] [좌·우] — 접힘·펼침과 상관없이 언제든지 바꾼다. */
    private void setLayout(int lay) {
        layoutPref = lay;
        savePrefs();
        buildUi();
        if (lay == LAYOUT_BIG) {
            setMsg("1칸 크게 — 활성 패널이 넓게 (◀▶ 또는 Tab 으로 패널 바꿈)");
        } else if (lay == LAYOUT_H) {
            setMsg("좌·우 2패널");
        } else {
            setMsg("상·하 2패널");
        }
    }

    // ────────────────────────────────────────────── 접힘 각도 센서

    private final SensorEventListener hingeListener = new SensorEventListener() {
        @Override
        public void onSensorChanged(SensorEvent e) {
            if (e.values == null || e.values.length == 0) return;
            float a = e.values[0];
            boolean now = halfFold;
            if (!halfFold && a >= 70f && a <= 145f) {
                now = true;
            } else if (halfFold && (a < 63f || a > 152f)) {
                now = false;
            }
            if (now != halfFold) {
                halfFold = now;
                buildUi();
                setMsg(halfFold ? "반접힘 감지 — 아래 절반은 풀 키보드(퀘티)"
                        : "펼쳐짐 — 일반 화면으로 돌아왔습니다");
            }
        }

        @Override
        public void onAccuracyChanged(Sensor sensor, int accuracy) {
        }
    };

    private void registerHinge() {
        try {
            if (sensorMgr == null) {
                sensorMgr = (SensorManager) getSystemService(SENSOR_SERVICE);
            }
            if (sensorMgr == null) return;
            if (hingeSensor == null) {
                hingeSensor = sensorMgr.getDefaultSensor(Sensor.TYPE_HINGE_ANGLE);
            }
            if (hingeSensor != null) {
                sensorMgr.registerListener(hingeListener, hingeSensor, SensorManager.SENSOR_DELAY_NORMAL);
            }
        } catch (RuntimeException ignored) {
            // 접힘 각도 센서가 없는 기기 — [노트북] 손 토글만 쓴다.
        }
    }

    private void unregisterHinge() {
        try {
            if (sensorMgr != null) sensorMgr.unregisterListener(hingeListener);
        } catch (RuntimeException ignored) {
        }
    }

    // ────────────────────────────────────────────── 화면 구성

    private void buildUi() {
        if (dialog != null) {
            dialog.dismiss();
            dialog = null;
        }
        // v1.0.24b — 화면을 다시 그리면 [파일 정보] 자리도 새로 만든다 — 재생 중인 영상은 놓는다.
        if (infoVideo != null) {
            infoVideo.release();
            infoVideo = null;
        }
        if (barSetup != null) {
            barSetup.dismiss();
            barSetup = null;
        }
        if (barOrderDialog != null) {
            barOrderDialog.dismiss();
            barOrderDialog = null;
        }
        Dos.applyTheme(blackTheme);
        Window win = getWindow();
        win.setStatusBarColor(Dos.BG);
        win.setNavigationBarColor(Dos.BG);

        closeKeyPicker();                 // v1.0.29 — 화면을 다시 그리면 고르기 팝업도 닫는다
        boolean laptop = laptopMode();
        layout = resolveLayout();
        wide = horizontalSplit(layout, getResources().getConfiguration());
        root.setBackgroundColor(Dos.BG);
        // v1.0.11 — 겹침 판(overlayHost)은 창에 붙인 채로 두고 그 아래 화면만 다시 그린다.
        //  (root.removeAllViews() 로 겹침까지 떼면 TextureView 의 Surface 가 사라져
        //   회전할 때 동영상이 끊기거나 강제 종료되고, 사진 팝업도 닫혔다)
        for (int i = root.getChildCount() - 1; i >= 0; i--) {
            if (root.getChildAt(i) != overlayHost) root.removeViewAt(i);
        }

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Dos.dp(this, 3);
        col.setPadding(pad, pad, pad, pad);

        col.addView(buildTitleBar(), lp(-1, -2, 0));

        toolBarBox = buildToolBar();
        col.addView(toolBarBox, lp(-1, -2, 0));
        lastPermState = hasAllFiles() ? 1 : 0;

        stage = new FrameLayout(this);
        col.addView(stage, lp(-1, 0, 1));

        // 1칸 크게(LAYOUT_BIG)에서는 활성 패널 하나만 남기고 나머지는 완전히 숨긴다
        //  — v1.0.3 은 2.6:1 가중치라 비활성 패널이 화면 아래 25% 를 계속 차지했다.
        final boolean single = layout == LAYOUT_BIG;
        panelsBox = new LinearLayout(this);
        panelsBox.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int i = 0; i < 2; i++) {
            if (i == 1 && ToolBar.separatorVisible(single)) {
                View sep = new View(this);
                sep.setBackgroundColor(Dos.CYAN);
                if (wide) {
                    panelsBox.addView(sep, lp(Dos.dp(this, 1), -1, 0));
                } else {
                    panelsBox.addView(sep, lp(-1, Dos.dp(this, 1), 0));
                }
            }
            DirPanelView v = new DirPanelView(this, fontSp);
            v.setSimple(simpleView);
            v.setIconCols(iconCols);
            v.setIcons(iconView);
            v.setPanel(panels[i], i == active);
            v.setListener(this);
            views[i] = v;
            LinearLayout.LayoutParams plp;
            if (single) {
                boolean show = ToolBar.panelVisible(true, active, i);
                plp = show ? new LinearLayout.LayoutParams(-1, -1)
                        : new LinearLayout.LayoutParams(0, 0);
                if (!show) v.setVisibility(View.GONE);
            } else if (wide) {
                plp = new LinearLayout.LayoutParams(0, -1, ToolBar.panelWeight(false, active, i));
            } else {
                plp = new LinearLayout.LayoutParams(-1, 0, ToolBar.panelWeight(false, active, i));
            }
            panelsBox.addView(v, plp);
        }
        // [파일 정보] (v1.0.6) — 폭이 좁으면(접힘·세로) 패널 아래·키보드 위에 한 줄 상자,
        //  폭이 충분하면(560dp 이상 — 펼친 폴드·가로) 목록 오른쪽 **세로 패널**로 옮긴다.
        //  꺼져 있으면 아무 자리도 차지하지 않으므로 1칸은 목록 100%, 2패널은 반씩 그대로다.
        //  v1.0.15 — 오른쪽 패널을 stage 안이 아니라 **화면 맨 위부터 맨 아래까지** 세로 100%
        //  높이로 둔다. 그래서 root 를 좌·우로 나누고, 왼쪽에 제목·툴바·목록·키보드·상태줄을
        //  모두 담는다. 패널 폭은 화면 가로 폭의 약 34%(240~300dp) — 아래에서 정한다.
        final boolean sideInfo = showInfo
                && ToolBar.infoSideAllowed(getResources().getConfiguration().screenWidthDp);
        infoView = null;
        infoHandle = null;
        stage.addView(panelsBox, new FrameLayout.LayoutParams(-1, -1));
        if (!sideInfo && showInfo) {
            // v1.0.33 — 상자 위에 **높이 조절 손잡이**를 두어 위아래로 끌어 키우고 줄인다(InfoGeom).
            final float shDp = getResources().getConfiguration().screenHeightDp;
            final int defDp = InfoText.heightDp(fontSp);
            infoShownDp = InfoGeom.clampDp(infoBottomDp, shDp, defDp);
            infoHandle = new BottomSplitHandle(this);
            ((BottomSplitHandle) infoHandle).setListener(infoHeightListener(shDp, defDp));
            col.addView(infoHandle, lp(-1, Dos.dp(this, InfoGeom.HANDLE_DP), 0));
            infoView = new FileInfoView(this);
            infoView.setTextSp(fontSp);          // v1.0.17 — 목록 글자 크기를 따라간다
            attachImageTap(infoView);
            col.addView(infoView, lp(-1, Dos.dp(this, infoShownDp), 0));
        }

        if (qwertyKeyboard()) {
            // 쿼티(6행) — 위 패널들 / 아래 6행 풀 키보드 (예전 노트북 모드 자리 그대로)
            DosDialog.IME_OFF = true;
            fullKb = new FullKeyboard(this);
            fullKb.setKorean(koreanInput);
            fullKb.setListener(new FullKeyboard.Listener() {
                @Override
                public void onFullKey(String token) {
                    onPadKey(token);
                }
            });
            col.addView(fullKb, lp(-1, 0, 1));
        } else if (keyboardMode == KEY_TWO) {
            // 패널을 가리지 않게 패널 아래 영역에 2줄 키보드를 도킹한다.
            // 2줄 키보드에는 글쇠가 없으므로 이름 입력은 시스템 키보드를 그대로 쓴다.
            DosDialog.IME_OFF = false;
            final KeyDock dock = new KeyDock(this);
            dock.setListener(new KeyDock.Listener() {
                @Override
                public void onDockKey(String token) {
                    onPadKey(token);
                }
            });
            HorizontalScrollView hs = new HorizontalScrollView(this);
            hs.setHorizontalScrollBarEnabled(false);
            hs.setFillViewport(true);
            hs.addView(dock);
            col.addView(hs, lp(-1, -2, 0));
            // v1.0.19 — 아홉 칸이 이 폭에 다 들어가도록 키보드에 실제 가로 폭을 알려 준다
            // (부모가 다르게 잡았을 때를 위한 안전장치 — 보통은 onMeasure 가 부모 폭을 직접 본다).
            // 하한으로도 안 들어가는 아주 좁은 화면에서만 오른쪽 끝(엄지 구역)에서 시작하고,
            // 왼쪽으로 밀면 첫 칸의 PgUp·F2~F9 가 나온다.
            hs.addOnLayoutChangeListener(new View.OnLayoutChangeListener() {
                @Override
                public void onLayoutChange(View v, int l, int t, int r, int b,
                                           int ol, int ot, int or, int ob) {
                    if (r - l <= 0) return;
                    if (dock.setAvailable(r - l)) {           // 다시 맞춘 뒤 한 번 더 온다
                        v.post(new Runnable() {
                            public void run() {
                                if (dock.scrolls()) hs.fullScroll(View.FOCUS_RIGHT);
                            }
                        });
                        return;
                    }
                    if (dock.scrolls()) hs.fullScroll(View.FOCUS_RIGHT);
                }
            });
        } else if (keyboardMode == KEY_BASIC) {
            // v1.0.30 — [기본]: 파란 도스 기능키 줄 (2줄). 이름 입력은 시스템 키보드를 쓴다.
            DosDialog.IME_OFF = false;
            fullKb = null;
            col.addView(scrolling(buildKeyBar()), lp(-1, -2, 0));
            col.addView(scrolling(buildFnBar()), lp(-1, -2, 0));
        } else {
            // v1.0.30 — [없음]: 키보드도 기능키 줄도 없이 목록이 100% 를 쓴다.
            DosDialog.IME_OFF = false;
            fullKb = null;
        }

        col.addView(buildStatusBar(), lp(-1, -2, 0));

        if (sideInfo) {
            // v1.0.15 — 왼쪽(제목·툴바·목록·키보드·상태줄) | 오른쪽(파일 정보, 화면 맨 위~아래 100%)
            // v1.0.24 — 사이에 얇은 경계선 손잡이를 두고 좌우로 끌어 폭을 바꾼다.
            final float swDp = getResources().getConfiguration().screenWidthDp;
            final int sideDp = infoSideOpen
                    ? SplitGeom.clampDp(infoSideDp, swDp)
                    : ToolBar.INFO_RAIL_DP;
            infoSideDp = infoSideOpen ? sideDp : infoSideDp;
            LinearLayout split = new LinearLayout(this);
            split.setOrientation(LinearLayout.HORIZONTAL);
            split.addView(col, new LinearLayout.LayoutParams(0, -1, 1f));
            splitSide = buildInfoSide();
            splitHandle = null;
            if (infoSideOpen) {
                splitHandle = new SplitHandle(this);
                splitHandle.setListener(splitListener(swDp));
                split.addView(splitHandle, new LinearLayout.LayoutParams(
                        Dos.dp(this, SplitGeom.HANDLE_DP), -1, 0f));
            }
            split.addView(splitSide, new LinearLayout.LayoutParams(
                    Dos.dp(this, sideDp), -1, 0f));
            root.addView(split, new FrameLayout.LayoutParams(-1, -1));
        } else {
            splitSide = null;
            splitHandle = null;
            root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        }
        if (overlayHost != null && overlayHost.getParent() == root) {
            root.bringChildToFront(overlayHost);   // 떠 있는 사진·동영상은 늘 맨 위
        }
        updateInfo();
        updateBadge();
    }

    /**
     * v1.0.11 — 겹침(사진 크게 보기·동영상 플레이어)을 얹는 판. buildUi() 가 다시 그려도
     * 이 판과 그 안의 뷰는 창에 붙은 채로 남는다(회전해도 재생·확대 상태 유지).
     */
    private FrameLayout overlayHost() {
        if (overlayHost == null) {
            overlayHost = new FrameLayout(this);
        }
        if (root != null && overlayHost.getParent() != root) {
            root.addView(overlayHost, new FrameLayout.LayoutParams(-1, -1));
        }
        if (root != null) root.bringChildToFront(overlayHost);
        return overlayHost;
    }

    private View scrolling(View inner) {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(inner);
        return h;
    }

    /**
     * 1칸 크게에서 활성 패널을 바꿨을 때 — 새 패널만 보이게 하고, 숨은 패널은
     * 레이아웃에서 빼서(GONE) 활성 패널이 목록 영역을 100% 쓰게 한다.
     */
    private void showSinglePanel() {
        if (layout != LAYOUT_BIG) return;
        for (int i = 0; i < 2; i++) {
            final DirPanelView v = views[i];
            if (v == null) continue;
            boolean show = ToolBar.panelVisible(true, active, i);
            int want = show ? View.VISIBLE : View.GONE;
            if (v.getVisibility() != want) {
                v.setLayoutParams(show ? new LinearLayout.LayoutParams(-1, -1)
                        : new LinearLayout.LayoutParams(0, 0));
                v.setVisibility(want);
            }
        }
        if (views[active] != null) views[active].ensureCursorVisible();
    }

    private LinearLayout.LayoutParams lp(int w, int h, float weight) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h, weight);
        return p;
    }

    private View buildTitleBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(Dos.box(this, Dos.CYAN, Dos.BG, 1f));
        row.setGravity(Gravity.CENTER_VERTICAL);
        int px = Dos.dp(this, 5);
        row.setPadding(px, Dos.dp(this, 2), px, Dos.dp(this, 2));

        TextView title = Dos.label(this, "MDIR " + VERSION_NAME, Dos.CYAN, 13.5f);
        title.setSingleLine(true);
        row.addView(title, lp(-2, -2, 0));

        String sub;
        if (laptopMode()) {
            sub = "  노트북 모드 (반접힘)";
        } else if (layout == LAYOUT_BIG) {
            sub = "  1칸 크게 (" + (wide ? "좌·우" : "상·하") + ")";
        } else {
            sub = wide ? "  2-PANEL (좌·우)" : "  2-PANEL (상·하)";
        }
        TextView subT = Dos.label(this, sub, Dos.PALE, 10.5f);
        subT.setPadding(Dos.dp(this, 4), 0, 0, 0);
        // 접힌 폴드(374dp)에서도 왼쪽 제목과 오른쪽 [업데이트]·[패널 A] 가 줄을 바꾸지 않게 한 줄로 둔다.
        subT.setSingleLine(true);
        subT.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(subT, lp(-2, -2, 0));

        View spacer = new View(this);
        row.addView(spacer, lp(0, 1, 1f));

        // v1.0.32 — 제목줄 오른쪽 [업데이트] — 누르면 GitHub 최신 릴리스와 견준다.
        //  (10.5sp 작은 도스 단추 — `패널 A` 와 나란히 들어가도록)
        updateKey = Dos.label(this, "[업데이트]", Dos.YELLOW, 10.5f);
        updateKey.setBackground(Dos.box(this, Dos.YELLOW, Dos.BG, 1f));
        updateKey.setPadding(Dos.dp(this, 5), Dos.dp(this, 1), Dos.dp(this, 5), Dos.dp(this, 1));
        updateKey.setGravity(Gravity.CENTER);
        updateKey.setSingleLine(true);
        updateKey.setClickable(true);
        updateKey.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                checkUpdate();
            }
        });
        LinearLayout.LayoutParams upLp = lp(-2, -2, 0);
        upLp.rightMargin = Dos.dp(this, 5);
        row.addView(updateKey, upLp);

        activeBadge = Dos.label(this, "패널 A", Dos.YELLOW, 12f);
        row.addView(activeBadge, lp(-2, -2, 0));
        return row;
    }

    // ────────────────────────────────────── 상단 툴바 (v1.0.6 — 폭에 맞춘 흐름)

    /**
     * 상단 툴바 (v1.0.6) — 화면 가로 폭에 맞춰 스스로 줄을 바꾸는 흐름 상자.
     *
     *   내장 외장 다운로드 사진 문서 최근 파일 최근폴더 연결 파일 정보
     *   / (∨ 안) 사진파일 … 영상폴더 · 1칸 상·하 좌·우 테마 키보드 노트북 버튼 설정
     *   / 자세히 간단 아이콘 가- 가+ 아- 아+
     *
     * 를 한 줄기로 놓고(BarFlow), 폭이 넓으면(펼친 폴드·가로) 1~2줄로 위쪽부터 채우고
     * 좁으면(접힘·세로) 2~3줄로 내려간다. [∨] 는 첫 줄 오른쪽 끝에 고정한다.
     * 줄 높이는 38dp 로 두고 버튼은 12.5sp·여백 6dp·최소높이 34dp 라, 줄끼리 붙지 않는다.
     *
     * v1.0.18 — [글자]·[🎤] 음성을 뺐고([음성 명령]은 도킹 키보드로), [연결] 을 1줄로 올렸다.
     */
    private View buildToolBar() {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);

        BarFlow flow = new BarFlow(this);
        flow.setRowHeightDp(BAR_ROW_DP);
        flow.setPadding(0, Dos.dp(this, BAR_ROW_PAD), 0, Dos.dp(this, BAR_ROW_PAD));
        for (String item : ToolBar.flowItems(barOpen, barHidden, barOrder, barZoneCounts)) {
            View v = barItem(item);
            if (v != null) flow.addItem(v);
        }
        flow.setTrailing(Dos.barArrow(this, ToolBar.toggleLabel(barOpen), new Runnable() {
            public void run() {
                toggleBar();
            }
        }));
        box.addView(flow, lp(-1, -2, 0));

        // ── 권한 안내 — 꺼져 있을 때만, 겹치지 않는 한 줄로
        if (!hasAllFiles()) {
            box.addView(buildPermBar(), lp(-1, Dos.dp(this, BAR_ROW_DP), 0));
        }
        return box;
    }

    /** 풀 키보드(쿼티)를 보여 줄 차례인가 — 고른 모드가 쿼티이거나, 반접힘이고 키보드가 꺼져 있지 않으면. */
    private boolean qwertyKeyboard() {
        return keyboardMode == KEY_QWERTY || (laptopMode() && keyboardMode != KEY_NONE);
    }

    /**
     * 오른쪽 세로 [파일 정보] 패널 (v1.0.6) — 펼친 폴드·가로 화면에서 목록 오른쪽에 붙는다.
     *
     *   ┌───── 정보 ▶┐   ← 위 모서리의 [▶]/[◀] 로 접고 편다 (접으면 폭 26dp 손잡이)
     *   │ ┌───────┐  │
     *   │ │ 아이콘 │  │
     *   │ └───────┘  │
     *   │ 이름       │
     *   │ 경로       │
     *   │ 종류·크기  │
     *   │ 수정·권한  │
     *   └───────────┘
     */
    private View buildInfoSide() {
        LinearLayout side = new LinearLayout(this);
        side.setOrientation(LinearLayout.VERTICAL);
        side.setPadding(Dos.dp(this, 3), 0, 0, 0);

        LinearLayout head = new LinearLayout(this);
        head.setOrientation(LinearLayout.HORIZONTAL);
        head.setGravity(Gravity.CENTER_VERTICAL);
        if (infoSideOpen) {
            TextView t = Dos.label(this, "파일 정보", Dos.CYAN, 10.5f);
            t.setSingleLine(true);
            t.setPadding(Dos.dp(this, 3), 0, 0, 0);
            head.addView(t, lp(0, -2, 1f));
        } else {
            head.addView(new View(this), lp(0, 1, 1f));
        }
        head.addView(infoSideButton(), new LinearLayout.LayoutParams(
                infoSideOpen ? -2 : -1, Dos.dp(this, INFO_HEAD_DP), 0f));
        side.addView(head, lp(-1, Dos.dp(this, INFO_HEAD_DP), 0));

        if (infoSideOpen) {
            infoView = new FileInfoView(this);
            infoView.setVertical(true);
            infoView.setTextSp(fontSp);          // v1.0.17 — 오른쪽 세로 창도 같은 배율
            attachImageTap(infoView);
            // v1.0.24b — 같은 자리에 영상 재생기를 겹쳐 놓는다(평소에는 GONE).
            FrameLayout infoHost = new FrameLayout(this);
            infoHost.addView(infoView, new FrameLayout.LayoutParams(-1, -1));
            infoVideo = new InfoVideo(this);
            infoVideo.setListener(infoVideoListener());
            infoHost.addView(infoVideo.view(), new FrameLayout.LayoutParams(1, 1));
            // v1.0.28 — 스피커 단추는 영상 **다음에** 넣어야 위에 그려진다(자리는 place 가 정한다).
            infoHost.addView(infoVideo.soundView(), new FrameLayout.LayoutParams(1, 1));
            attachVideoTap(infoView);
            side.addView(infoHost, lp(-1, 0, 1f));
        }
        return side;
    }

    /** 오른쪽 패널 위 모서리의 작은 접기/펼치기 단추 — 펼침이면 [▶], 접힘이면 [◀]. */
    private TextView infoSideButton() {
        TextView t = Dos.label(this, infoSideOpen ? "\u25B6" : "\u25C0", Dos.YELLOW, 10.5f);
        t.setBackground(Dos.box(this, Dos.YELLOW, Dos.BG, 1f));
        t.setGravity(Gravity.CENTER);
        t.setSingleLine(true);
        t.setPadding(Dos.dp(this, 3), 0, Dos.dp(this, 3), 0);
        t.setClickable(true);
        t.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                toggleInfoSide();
            }
        });
        return t;
    }

    /** [▶]/[◀] — 오른쪽 [파일 정보] 패널을 접거나 편다. 접힌 상태도 저장한다. */
    private void toggleInfoSide() {
        infoSideOpen = !infoSideOpen;
        savePrefs();
        buildUi();
        setMsg(infoSideOpen
                ? "파일 정보 — 오른쪽 세로 패널을 펼쳤습니다"
                : "파일 정보 — 접었습니다. 오른쪽 [◀] 로 다시 펴면 목록이 그만큼 넓어집니다");
    }

    // ────────────────────────────────────── v1.0.24 경계선 끌기

    /**
     * 목록과 `[파일 정보]` 사이 경계선을 끄는 동안 할 일 — 폭을 실시간으로 바꾸고,
     * 손을 떼면 저장한다. 두 번 탭하면 기본 폭으로 돌아간다({@link SplitGeom}).
     *
     * 폭이 바뀌면 왼쪽 목록({@link DirPanelView})은 `onSizeChanged` 에서 간단 보기 열 수를 다시
     * 재고(`SimpleColumns`), 오른쪽 {@link FileInfoView} 도 자기 폭으로 사진 크기·각도를 다시 고른다
     * — 둘 다 자기 크기를 보고 스스로 맞추므로 따로 알려 줄 필요가 없다.
     */
    private SplitHandle.Listener splitListener(final float swDp) {
        return new SplitHandle.Listener() {
            @Override
            public void onSplitDrag(float dxPx) {
                if (!dragStarted) {
                    dragStarted = true;
                    dragStartDp = infoSideDp > 0 ? infoSideDp : SplitGeom.defaultDp(swDp);
                    // v1.0.25 — 끄는 동안에는 사진을 다시 읽지 않는다(손을 뗐을 때 한 번만)
                    if (infoView != null) infoView.setLiveResize(true);
                }
                float density = getResources().getDisplayMetrics().density;
                applySideWidth(SplitGeom.clampDp(
                        SplitGeom.draggedDp(dragStartDp, dxPx, density), swDp));
            }

            @Override
            public void onSplitRelease(float dxPx) {
                dragStarted = false;
                // v1.0.25 — 손을 뗈 뒤 이 폭에 맞는 고화질 사진을 한 번만 다시 읽고 폭을 저장한다.
                if (infoView != null) infoView.setLiveResize(false);
                savePrefs();
                setMsg(SplitGeom.widthLabel(infoSideDp)
                        + " — 경계선을 끌어 바꿀 수 있고, 두 번 탭하면 기본 폭으로 돌아갑니다");
            }

            @Override
            public void onSplitReset() {
                dragStarted = false;
                infoSideDp = SplitGeom.defaultDp(swDp);
                savePrefs();
                buildUi();
                setMsg("파일 정보 폭 — 기본 " + infoSideDp + "dp 로 돌아왔습니다");
            }
        };
    }

    /** 오른쪽 패널 폭만 바꾼다 (화면을 다시 그리지 않는다 — 끌기 중에 매끄럽게). */
    private void applySideWidth(int dp) {
        infoSideDp = dp;
        if (splitSide == null) return;
        android.view.ViewGroup.LayoutParams lp = splitSide.getLayoutParams();
        if (lp == null) return;
        int px = Dos.dp(this, dp);
        if (lp.width == px) return;
        lp.width = px;
        splitSide.setLayoutParams(lp);
    }

    // ────────────────—— v1.0.33 아래 [파일 정보] 높이 끌기

    /**
     * 아래 `[파일 정보]` 상자 위 경계선을 끄는 동안 할 일 — 높이를 실시간으로 바꾸고,
     * 손을 떼면 저장한다. 두 번 탭하면 기본 높이로 돌아간다({@link InfoGeom}).
     *
     * 끄는 동안에는 {@link FileInfoView#setLiveResize}(true) 로 사진을 다시 읽지 않고,
     * 손을 뗐을 때 한 번만 새 크기에 맞춰 읽는다(세로 패널 끌기와 같은 규칙).
     */
    private BottomSplitHandle.Listener infoHeightListener(final float shDp, final int defDp) {
        return new BottomSplitHandle.Listener() {
            @Override
            public void onDrag(float dyPx) {
                if (!infoDragStarted) {
                    infoDragStarted = true;
                    infoDragStartDp = infoShownDp > 0 ? infoShownDp : defDp;
                    if (infoView != null) infoView.setLiveResize(true);
                }
                float density = getResources().getDisplayMetrics().density;
                applyInfoHeight(InfoGeom.clampDp(
                        InfoGeom.draggedDp(infoDragStartDp, dyPx, density), shDp, defDp));
            }

            @Override
            public void onRelease(float dyPx) {
                infoDragStarted = false;
                if (infoView != null) infoView.setLiveResize(false);
                // 기본 높이와 같으면 0 으로 두어 글자 크기를 따라가게 한다
                infoBottomDp = InfoGeom.savedDp(infoShownDp, defDp);
                savePrefs();
                setMsg(InfoGeom.label(infoShownDp)
                        + " — 손잡이를 위아래로 끌어 바꿀 수 있고, 두 번 탭하면 기본 높이로 돌아갑니다");
            }

            @Override
            public void onReset() {
                infoDragStarted = false;
                infoBottomDp = 0;
                savePrefs();
                buildUi();
                setMsg("파일 정보 높이 — 기본 " + defDp + "dp 로 돌아왔습니다");
            }
        };
    }

    /** 아래 상자 높이만 바꾸고 다시 배치한다 (화면 전체를 다시 그리지 않는다 — 끌기 중에 매끄럽게). */
    private void applyInfoHeight(int dp) {
        infoShownDp = dp;
        if (infoView == null) return;
        android.view.ViewGroup.LayoutParams lp = infoView.getLayoutParams();
        if (lp == null) return;
        int px = Dos.dp(this, dp);
        if (lp.height == px) return;
        lp.height = px;
        infoView.setLayoutParams(lp);
        // 가로 모드 그리기는 높이에 따라 아이콘·줄 간격을 다시 잡는다(FileInfoView.drawHorizontal)
        infoView.invalidate();
    }

    /**
     * 툴바 항목 하나 — 이름은 {@link ToolBar} 의 배열이 정한다(ToolBarTest 가 같은 배열을 검사한다).
     * 모르는 이름이면 null (그 줄에서 빠진다).
     */
    private View barItem(String rawItem) {
        // v1.0.29 — 저장된 옛 이름(`최근 파일`·`가-` 등)이 와도 새 이름으로 받는다.
        final String item = rawItem == null ? null : ToolBar.canonical(rawItem);
        if (item == null) return null;
        if ("가·-".equals(item)) {
            return Dos.barKey(this, "가·-", new Runnable() {
                public void run() {
                    zoomStep(-1);
                }
            });
        }
        if ("가·+".equals(item)) {
            return Dos.barKey(this, "가·+", new Runnable() {
                public void run() {
                    zoomStep(1);
                }
            });
        }
        if ("자세히".equals(item)) {
            return Dos.barToggle(this, "자세히", !simpleView && !iconView, new Runnable() {
                public void run() {
                    if (iconView) {
                        setIconView(false);      // v1.0.14 — 아이콘 보기에서도 [자세히]는 목록으로
                    } else if (simpleView) {
                        toggleSimple();
                    }
                }
            });
        }
        if ("간단".equals(item)) {
            return Dos.barToggle(this, "간단", simpleView, new Runnable() {
                public void run() {
                    if (!simpleView) toggleSimple();
                }
            });
        }
        if ("아이콘".equals(item)) {
            // v1.0.14 — 창 없이 바로 목록 ↔ 아이콘 보기. 열 수는 옆의 [아-][아+] 로.
            iconLabel = Dos.barToggle(this, iconButtonText(), iconView, new Runnable() {
                public void run() {
                    setIconView(!iconView);
                }
            });
            return iconLabel;
        }
        if ("아·-".equals(item) || "아·+".equals(item)) {
            // v1.0.14 — 아이콘 타일 크기 즉석 조절. 아·- = 크게(열 줄임), 아·+ = 작게(열 늘림).
            final int dir = "아·+".equals(item) ? 1 : -1;
            return Dos.barKey(this, item, new Runnable() {
                public void run() {
                    stepIconCols(dir);
                }
            });
        }
        if ("연결".equals(item)) {
            // v1.0.9 — 확장자별 '늘 이렇게 열기' 기억을 보고 다시 정한다.
            return Dos.barKey(this, "연결", new Runnable() {
                public void run() {
                    linkDialog();
                }
            });
        }
        if ("내장".equals(item)) {
            return Dos.barKey(this, "내장", new Runnable() {
                public void run() {
                    navigate(active, ROOT_PATH);
                }
            });
        }
        if ("외장".equals(item)) {
            // v1.0.7 — SD카드·USB OTG. 지금 이 패널이 외장을 보고 있으면 앰버로 켜 둔다.
            final Panel p = cur();
            boolean on = p.safMode() || ExtRule.isExternalPath(p.path)
                    || ExtRule.volumeOf(p.path, extPaths) != null;
            return Dos.barToggle(this, "외장", on, new Runnable() {
                public void run() {
                    doExternal();
                }
            });
        }
        if ("다운로드".equals(item)) {
            return Dos.barKey(this, "다운로드", new Runnable() {
                public void run() {
                    navigate(active, dirExists(DOWNLOAD_PATH) ? DOWNLOAD_PATH : ROOT_PATH);
                }
            });
        }
        if ("사진".equals(item)) {
            return Dos.barKey(this, "사진", new Runnable() {
                public void run() {
                    navigate(active, firstDir(ROOT_PATH + "/DCIM", ROOT_PATH + "/Pictures"));
                }
            });
        }
        if ("음악".equals(item)) {
            return Dos.barKey(this, "음악", new Runnable() {
                public void run() {
                    navigate(active, firstDir(ROOT_PATH + "/Music", ROOT_PATH));
                }
            });
        }
        if ("영상".equals(item)) {
            return Dos.barKey(this, "영상", new Runnable() {
                public void run() {
                    navigate(active, firstDir(ROOT_PATH + "/Movies", ROOT_PATH + "/DCIM"));
                }
            });
        }
        if ("사진파일".equals(item) || "사진폴더".equals(item)
                || "음악파일".equals(item) || "음악폴더".equals(item)
                || "영상파일".equals(item) || "영상폴더".equals(item)) {
            // v1.0.12 — 종류별 파일·폴더 목록은 저장소를 통째로 훑어 만든다(뒤쪽 실에서).
            final int kind = item.startsWith("사진") ? MediaScan.PHOTO
                    : (item.startsWith("음악") ? MediaScan.AUDIO : MediaScan.VIDEO);
            final boolean folders = item.endsWith("폴더");
            return Dos.barKey(this, item, new Runnable() {
                public void run() {
                    doMedia(kind, folders);
                }
            });
        }
        if (ToolBar.SETUP.equals(item)) {
            return Dos.barKey(this, ToolBar.SETUP, new Runnable() {
                public void run() {
                    setupButtons();
                }
            });
        }
        if (ToolBar.ORDER.equals(item)) {
            return Dos.barKey(this, ToolBar.ORDER, new Runnable() {
                public void run() {
                    orderButtons();
                }
            });
        }
        if ("문서".equals(item)) {
            return Dos.barKey(this, "문서", new Runnable() {
                public void run() {
                    navigate(active, firstDir(ROOT_PATH + "/Documents", ROOT_PATH));
                }
            });
        }
        if ("최근파일".equals(item)) {
            return Dos.barKey(this, "최근파일", new Runnable() {
                public void run() {
                    doRecent();
                }
            });
        }
        if ("최근폴더".equals(item)) {
            // v1.0.26 — 파일이 추가·수정된 최신 폴더 순 (MediaStore.Files · 뒤에서 조회)
            return Dos.barKey(this, "최근폴더", new Runnable() {
                public void run() {
                    doRecentFolders();
                }
            });
        }
        if ("파일정보".equals(item)) {
            return Dos.barToggle(this, "파일정보", showInfo, new Runnable() {
                public void run() {
                    toggleInfo();
                }
            });
        }
        if ("1칸".equals(item)) {
            return Dos.barToggle(this, "1칸", layout == LAYOUT_BIG, new Runnable() {
                public void run() {
                    setLayout(LAYOUT_BIG);
                }
            });
        }
        if ("상·하".equals(item)) {
            return Dos.barToggle(this, "상·하", layout == LAYOUT_V, new Runnable() {
                public void run() {
                    setLayout(LAYOUT_V);
                }
            });
        }
        if ("좌·우".equals(item)) {
            return Dos.barToggle(this, "좌·우", layout == LAYOUT_H, new Runnable() {
                public void run() {
                    setLayout(LAYOUT_H);
                }
            });
        }
        if ("테마".equals(item)) {
            return Dos.barToggle(this, "테마 " + Dos.themeName(), blackTheme, new Runnable() {
                public void run() {
                    toggleTheme();
                }
            });
        }
        if ("키보드".equals(item)) {
            // v1.0.30 — 늘 "키보드" 글자만 쓰고, 켜져 있으면(모드 1~3) 노란 바탕.
            //  누르면 바로 아래에 [없음] [기본] [두 줄] [쿼티] 네 칸이 뜬다.
            final TextView kb = Dos.barToggle(this, "키보드", keyboardMode != KEY_NONE, null);
            kb.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    showKeyPicker(kb);
                }
            });
            return kb;
        }
        if (ToolBar.PASTE.equals(item)) {
            // v1.0.29 — 클립보드에 담아 둔 항목을 지금 폴더에 붙여 넣는다.
            return Dos.barKey(this, clip.buttonLabel(), new Runnable() {
                public void run() {
                    pasteClip();
                }
            });
        }
        return null;
    }

    /** [∨] / [▲] — 가운데 배치·환경 항목을 흐름에 넣거나 뺈다. 펼친 상태는 저장한다. */
    private void toggleBar() {
        barOpen = !barOpen;
        savePrefs();
        buildUi();
        setMsg(barOpen
                ? "펼쳤습니다 — [1칸 상·하 좌·우 테마 키보드 붙여넣기]를 더해 화면 폭에 맞춰 줄을 맞춥니다"
                : "접었습니다 — 배치·환경 항목을 빼고 보기 항목만 남겼습니다 (줄이 줄어 목록이 넓어짐)");
    }

    private String fontSpText() {
        return String.format(java.util.Locale.US, "글자 %.1f", fontSp);
    }

    /** [가-] / [가+] — 1.5sp 씩, 9~27sp 사이. */
    private void zoomStep(int dir) {
        float next = fontSp + dir * 1.5f;
        float lim = DirPanelView.clampSp(next);
        if (Math.abs(lim - fontSp) < 0.01f) {
            setMsg(dir > 0 ? "글자가 이미 최대입니다 (" + fontSpText() + ")"
                    : "글자가 이미 최소입니다 (" + fontSpText() + ")");
            return;
        }
        setFontSp(next, true);
        setMsg("글자 " + fontSpText() + (simpleView ? " — 간단 보기 다단 열" : ""));
    }

    /**
     * 글자 크기를 바꿔 두 패널에 바로 적용한다 (화면을 다시 만들지 않는다).
     * 핀치는 움직일 때마다 불리므로 저장은 0.5초 쉬었다가 한 번만 한다.
     */
    private void setFontSp(float sp, boolean saveNow) {
        float v = DirPanelView.clampSp(sp);
        if (Math.abs(v - fontSp) < 0.01f) return;
        fontSp = v;
        for (int i = 0; i < 2; i++) {
            if (views[i] != null) views[i].setTextSp(fontSp);
        }
        // v1.0.17 — 아래/오른쪽 [파일 정보] 창도 같은 배율로 글자를 키우고, 가로 창은 높이도 늘린다.
        // v1.0.33 — 사용자가 경계선을 끌어 정한 높이(`infoBottomDp`)가 있으면 그것을 지키고,
        //  한 번도 안 꿈었으면(0) 예전처럼 새 글자 크기에 맞춰 높이를 다시 잡는다.
        if (infoView != null) {
            infoView.setTextSp(fontSp);
            android.view.ViewGroup.LayoutParams ilp = infoView.getLayoutParams();
            if (ilp != null && ilp.height > 0) {
                infoShownDp = InfoGeom.clampDp(infoBottomDp,
                        getResources().getConfiguration().screenHeightDp,
                        InfoText.heightDp(fontSp));
                int ih = Dos.dp(this, infoShownDp);
                if (ilp.height != ih) {
                    ilp.height = ih;
                    infoView.setLayoutParams(ilp);
                }
            }
        }
        updateInfo();
        if (saveNow) {
            if (root != null) root.removeCallbacks(zoomSave);
            savePrefs();
        } else if (root != null) {
            root.removeCallbacks(zoomSave);
            root.postDelayed(zoomSave, 500);
        }
    }

    private final Runnable zoomSave = new Runnable() {
        public void run() {
            savePrefs();
        }
    };

    /** [자세히] ↔ [간단] — 이름만 다단 열로 보기. 설정에 저장한다. */
    private void toggleSimple() {
        simpleView = !simpleView;
        if (simpleView) iconView = false;      // 간단 보기와 아이콘 보기는 하나만
        savePrefs();
        for (int i = 0; i < 2; i++) {
            if (views[i] != null) {
                views[i].setSimple(simpleView);
                views[i].ensureCursorVisible();
            }
        }
        buildUi();
        setMsg(simpleView
                ? "간단 보기 — 이름만 다단 열 (커서 항목 정보는 상태줄) · ◀▶ 열 이동, Tab 패널"
                : "자세히 보기 — 이름·크기·날짜");
        updateInfo();
    }

    // ────────────────────────────────────── 아이콘(격자) 보기 · 연결 (v1.0.9)

    /**
     * [아이콘] 단추 글자 — 늘 `아이콘` (v1.0.23).
     * 켜짐은 {@link Dos#barToggle} 의 하이라이트(앰버/반전)로 보이고,
     * 열 수(3열·자동)는 상태줄({@code setMsg})에 나오므로 단추 글자에 붙이지 않는다
     * — 글자가 길어져 툴바가 줄 바꿈되거나 폭을 넘지 않게.
     */
    private String iconButtonText() {
        return "아이콘";
    }

    /** [아이콘] 단추 글자를 지금 상태로 맞춘다 (화면을 다시 그리지 않고). */
    private void updateIconLabel() {
        if (iconLabel != null) iconLabel.setText(iconButtonText());
    }

    /**
     * [아-] / [아+] — 아이콘 열 수를 한 칸 옮긴다 (v1.0.14).
     * 목록 보기에서 눌러도 아이콘 보기로 바뀌면서 크기가 조절된다.
     */
    private void stepIconCols(int dir) {
        int cur = IconGrid.resolveCols(iconCols, panelWidthDp(active));
        int next = IconGrid.zoom(cur, dir);
        if (next == cur) {
            setMsg("아이콘 " + cur + "열 — " + (dir > 0 ? "더 작게는 안 됩니다" : "더 크게는 안 됩니다")
                    + " (2~8열)");
            return;
        }
        applyIconCols(next);
        setMsg("아이콘 보기 — " + next + "열 · [아-] 타일 크게  [아+] 타일 작게");
    }

    /** 이 패널의 폭(dp) — 아직 자리가 잡히지 않았으면 화면 폭으로 대신한다. */
    private float panelWidthDp(int i) {
        DirPanelView v = views[i];
        if (v != null && v.getWidth() > 0) {
            return v.getWidth() / getResources().getDisplayMetrics().density;
        }
        return getResources().getConfiguration().screenWidthDp;
    }

    /** 아이콘 보기를 켜고 열 수를 정한다 (아- · 아+ · 핀치가 함께 쓴다). */
    private void applyIconCols(int cols) {
        iconCols = IconGrid.clampCols(cols);
        iconAuto = false;
        iconView = true;
        simpleView = false;
        savePrefs();
        buildUi();
        updateInfo();
    }

    /** 아이콘 보기 ↔ 목록 보기 — [아이콘] 을 누르면 바로 바뀐다 (v1.0.14). */
    private void setIconView(boolean on) {
        iconView = on;
        if (on) simpleView = false;
        savePrefs();
        buildUi();
        setMsg(on
                ? "아이콘 보기 — " + (iconAuto
                ? IconGrid.resolveCols(iconCols, panelWidthDp(active)) + "열(자동)"
                : iconCols + "열") + " · [아-] 크게 [아+] 작게 · 두 손가락 핀치"
                : "목록 보기로 돌아왔습니다");
        updateInfo();
    }

    /**
     * [연결] — 확장자별로 기억한 '늘 이렇게 열기'를 보여 주고 다시 정한다.
     * 확장자 단추를 누르면 그 하나만 지우고(다시 물어보게), [모두 재설정] 은 전부 지운다.
     *
     * v1.0.29 — 창을 고친 것:
     *   · **닫기 단추**를 뺈 끝에 두었다. 닫기·바깥 누름·뒤로 가기(`index < 0`)는
     *     `clearAll()` 로 빠지지 않고 **그냥 닫힌다**(예전에는 닫으려다 연결을 전부 지워 버렸다).
     *   · 창을 `stage` 가 아닌 전체 화면 `overlayHost()` 에 얹어 키보드·[파일정보] 에 잘리지 않게 했다.
     */
    private void linkDialog() {
        if (extLink.isEmpty()) {
            dialog = DosDialog.show(this, dialogHost(), "[연결] — 확장자별 열기 프로그램",
                    new String[]{
                            "아직 기억해 둔 연결이 없습니다.",
                            "목록에서 파일을 열면 [MDIR 보기] 와 [다른 앱] 을 묻습니다 —",
                            "사진·동영상·글(.txt .md .json …) 부터 .pdf .hwp .mp3 까지 모두 해당합니다.",
                            "그때 '이 확장자를 늘 이렇게 열기'를 체크하면 그 선택(과 고른 앱)을 기억합니다.",
                            "기억한 연결은 이 창에서 하나씩, 또는 모두 지울 수 있습니다.",
                    }, null, new String[]{"닫기"}, new DosDialog.OnResult() {
                        @Override
                        public void onChoose(int index, String input) {
                            dialog = null;
                            hangul.reset();
                        }
                    });
            return;
        }
        final java.util.List<String> exts = extLink.sortedExts();
        String[] lines = extLink.summaryLines();
        String[] buttons = new String[exts.size() + 2];
        for (int i = 0; i < exts.size(); i++) {
            buttons[i] = "." + exts.get(i) + " 해제";
        }
        buttons[exts.size()] = "모두 재설정";
        buttons[exts.size() + 1] = "닫기";
        dialog = DosDialog.show(this, dialogHost(), "[연결] — 확장자별 열기 프로그램", lines, null, buttons,
                new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        if (index < 0) return;                  // 바깥 누름 — 그냥 닫기
                        if (index < exts.size()) {
                            String e = exts.get(index);
                            extLink.clear(e);
                            savePrefs();
                            setMsg("." + e + " 연결을 지웠습니다 — 다음에 열 때 다시 묻습니다");
                            buildUi();
                            linkDialog();
                            return;
                        }
                        if (index == exts.size()) {
                            int n = extLink.clearAll();
                            savePrefs();
                            setMsg("연결 " + n + "개를 모두 지웠습니다 — 다음에 열 때 다시 묻습니다");
                            buildUi();
                            linkDialog();
                            return;
                        }
                        // [닫기] — 아무것도 지우지 않는다
                        setMsg("[연결] — 확장자별 연결 " + exts.size() + "개를 그대로 두었습니다");
                    }
                });
    }

    /**
     * 창을 얹는 판 (v1.0.29) — 목록 칸(`stage`)이 아니라 화면 전체를 덮는 겹침 판.
     * `stage` 에 얹으면 높이 82% 가 툴바·[파일정보]·키보드에 가려 위아래가 잘린다.
     */
    private FrameLayout dialogHost() {
        return overlayHost();
    }

    /** [파일 정보] 켜고 끄기 — 켜면 넓은 화면은 오른쪽 세로 패널, 좁은 화면은 아래 상자. */
    private void toggleInfo() {
        showInfo = !showInfo;
        if (showInfo) infoSideOpen = true;   // 켤 때는 접힌 손잡이가 아니라 펼친 패널로 보여 준다
        savePrefs();
        buildUi();
        boolean side = showInfo && ToolBar.infoSideAllowed(
                getResources().getConfiguration().screenWidthDp);
        setMsg(showInfo
                ? (side ? "파일 정보 — 목록 오른쪽 세로 패널로 보여 줍니다 ([▶] 로 접기)"
                        : "파일 정보 — 커서 항목의 아이콘·경로·크기·날짜·권한을 아래에 보여 줍니다")
                : "파일 정보를 껐습니다 — 목록이 그만큼 넓어졌습니다");
    }

    private void toggleTheme() {
        blackTheme = !blackTheme;
        savePrefs();
        buildUi();
        setMsg(blackTheme
                ? "테마: 블랙 — OLED 리얼 블랙(#0A0C10) + 시안·앰버"
                : "테마: 파랑 — MDIR 코발트 블루(#0000AA)");
    }

    // ────────────────────────────────────── v1.0.30 [키보드] 4종 선택

    /**
     * [키보드] 를 눌렀을 때 단추 **바로 아래**에 뜨는 네 칸 — [없음] [기본] [두 줄] [쿼티].
     *
     * `overlayHost()` 에 얹어 툴바 줄에 갇히지 않게 하고, 단추의 화면 자리를 읽어 바로 밑에 맞춘다
     * (화면 오른쪽 끝에 걸리면 왼쪽으로 당긴다). 바깥을 누르거나 뒤로 가면 그냥 닫힌다.
     * 고르면 그 자리에서 키보드가 바뀌고(`setKeyboardMode`) 팝업은 사라진다.
     */
    private void showKeyPicker(View anchor) {
        closeKeyPicker();
        if (anchor == null || overlayHost == null) return;

        final FrameLayout layer = new FrameLayout(this);
        layer.setClickable(true);
        layer.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                closeKeyPicker();
            }
        });

        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setBackground(Dos.box(this, Dos.YELLOW, Dos.BG, 1f));
        int pad = Dos.dp(this, 3);
        row.setPadding(pad, pad, pad, pad);
        row.setClickable(true);
        final String[] names = {"없음", "기본", "두 줄", "쿼티"};
        for (int i = 0; i < names.length; i++) {
            final int mode = i;
            boolean on = keyboardMode == i;
            TextView b = Dos.label(this, names[i], on ? Dos.BLACK : Dos.YELLOW, 12.5f);
            b.setBackground(on ? Dos.solid(Dos.YELLOW) : Dos.box(this, Dos.YELLOW, Dos.BG, 1f));
            b.setGravity(Gravity.CENTER);
            b.setSingleLine(true);
            b.setPadding(Dos.dp(this, 10), Dos.dp(this, 8), Dos.dp(this, 10), Dos.dp(this, 8));
            b.setMinimumWidth(Dos.dp(this, 52));
            b.setMinimumHeight(Dos.dp(this, 36));
            b.setClickable(true);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    closeKeyPicker();
                    setKeyboardMode(mode);
                }
            });
            LinearLayout.LayoutParams blp = new LinearLayout.LayoutParams(-2, -2);
            if (i > 0) blp.leftMargin = Dos.dp(this, 3);
            row.addView(b, blp);
        }

        int[] loc = new int[2];
        anchor.getLocationOnScreen(loc);
        int[] host = new int[2];
        overlayHost.getLocationOnScreen(host);
        int x = loc[0] - host[0];
        int y = loc[1] - host[1] + anchor.getHeight() + Dos.dp(this, 2);
        row.measure(View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED),
                View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED));
        int w = row.getMeasuredWidth();
        int screenW = getResources().getDisplayMetrics().widthPixels;
        if (x + w > screenW - Dos.dp(this, 3)) x = Math.max(Dos.dp(this, 3), screenW - w - Dos.dp(this, 3));
        if (x < Dos.dp(this, 3)) x = Dos.dp(this, 3);
        if (y < 0) y = Dos.dp(this, 3);

        FrameLayout.LayoutParams rlp = new FrameLayout.LayoutParams(-2, -2);
        rlp.leftMargin = x;
        rlp.topMargin = y;
        layer.addView(row, rlp);
        overlayHost.addView(layer, new FrameLayout.LayoutParams(-1, -1));
        keyPicker = layer;
    }

    /** [키보드] 고르기 팝업을 닫는다 (없으면 그냥 지나간다). */
    private void closeKeyPicker() {
        if (keyPicker != null) {
            ViewParent parent = keyPicker.getParent();
            if (parent instanceof ViewGroup) ((ViewGroup) parent).removeView(keyPicker);
            keyPicker = null;
        }
    }

    /** 고른 키보드로 바꿔 두고 화면을 다시 그린다 — 고른 모드는 저장된다. */
    private void setKeyboardMode(int mode) {
        if (mode < KEY_NONE || mode > KEY_QWERTY) return;
        boolean same = mode == keyboardMode;
        keyboardMode = mode;
        savePrefs();
        buildUi();
        if (same) {
            setMsg("키보드 — " + keyModeName(mode) + " 그대로입니다");
            return;
        }
        String how;
        if (mode == KEY_NONE) {
            how = "키보드를 모두 껐습니다 — 목록이 화면을 100% 씁니다 (길게 누르면 메뉴)";
        } else if (mode == KEY_BASIC) {
            how = "파란 도스 기능키 줄입니다 (▲·▼·PgUp·PgDn·Enter · F1~F9)";
        } else if (mode == KEY_TWO) {
            how = "두 줄 베이지 키보드를 화면 아래에 도킹했습니다 (Tab·Space·F2~F9·ZIP)";
        } else {
            how = "쿼티 키보드 — 6행 풀 키보드 (F1 도움말·한/영·글쇠)";
        }
        setMsg("키보드 — " + keyModeName(mode) + ". " + how);
    }

    private android.widget.LinearLayout.LayoutParams keyLp() {
        android.widget.LinearLayout.LayoutParams p = new android.widget.LinearLayout.LayoutParams(
                -2, -2);
        p.rightMargin = Dos.dp(this, 4);
        return p;
    }

    private String firstDir(String a, String b) {
        if (dirExists(a)) return a;
        if (dirExists(b)) return b;
        return ROOT_PATH;
    }

    /**
     * 모든 파일 접근 권한 안내 줄 — [∨] 를 펼쳤을 때만 나온다.
     * 줄 높이는 툴바와 같은 34dp 로 고정하고, 안내 글자는 한 줄(넘치면 말줄임)이라
     * 아래 버튼과 겹치거나 잘리지 않는다.
     */
    private View buildPermBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);

        TextView warn = Dos.label(this, "! 모든 파일 접근 권한이 꺼져 있습니다", Dos.YELLOW, 11.5f);
        warn.setSingleLine(true);
        warn.setEllipsize(android.text.TextUtils.TruncateAt.END);
        row.addView(warn, lp(0, -2, 1f));

        TextView btn = Dos.barKey(this, "모든 파일 권한 켜기", new Runnable() {
            public void run() {
                openAllFilesSettings();
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -1);
        plp.leftMargin = Dos.dp(MainActivity.this, 6);
        row.addView(btn, plp);

        HorizontalScrollView hs = new HorizontalScrollView(this);
        hs.setHorizontalScrollBarEnabled(false);
        hs.setPadding(0, Dos.dp(this, BAR_ROW_PAD), 0, Dos.dp(this, BAR_ROW_PAD));
        hs.addView(row, new FrameLayout.LayoutParams(-1, -1));
        return hs;
    }

    private void openAllFilesSettings() {
        try {
            Intent i = new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                    Uri.parse("package:" + getPackageName()));
            startActivity(i);
        } catch (RuntimeException e) {
            try {
                startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
            } catch (RuntimeException e2) {
                setMsg("설정을 열 수 없습니다. 설정 > 앱 > MDIR > 모든 파일 접근 권한을 켜 주세요");
            }
        }
    }

    // ────────────────────────────────────────────── 외장 메모리 (v1.0.7)

    /**
     * 꽂힌 외장 볼륨 경로를 다시 확인해 둔다 — 툴바 [외장] 의 켜짐 표시·안내에 쓴다.
     * (목록을 여는 것과는 상관없이, SD카드·USB 가 빠지거나 꽂히면 다음에 다시 맞춘다.)
     */
    private void refreshExtPaths() {
        extPaths.clear();
        try {
            for (ExtStorage.Volume v : ExtStorage.volumes(this)) {
                if (v.path != null) extPaths.add(v.path);
            }
        } catch (RuntimeException ignored) {
        }
    }

    /**
     * [외장] — SD카드·USB OTG 를 연다.
     *
     *   ① 이 패널이 이미 외장을 보고 있으면: 목록을 다시 읽어 준다.
     *   ② 직접 열 수 있는(readable) 볼륨이 하나면: 바로 그 볼륨 뿌리로 이동(목록·복사·이동·삭제 모두 가능).
     *      둘 이상이면 어느 볼륨인지 물어본다.
     *   ③ 직접 열 수 없으면: 전에 받아 둔 폴더 접근(SAF) URI 가 있으면 바로 열고,
     *      없으면 "접근 권한이 필요합니다" 창에서 [폴더 선택]·[모든 파일 권한] 을 고르게 한다.
     */
    private void doExternal() {
        final Panel p = cur();
        refreshExtPaths();
        final ArrayList<ExtStorage.Volume> ready = new ArrayList<>(ExtStorage.readyVolumes(this));
        final ArrayList<ExtStorage.Volume> all = new ArrayList<>(ExtStorage.volumes(this));
        // 이미 폴더 접근(SAF)으로 보고 있고 직접 열 길도 없으면: 그 폴더를 다시 읽는다.
        if (p.safMode() && ready.isEmpty()) {
            loadPanel(active);
            setMsg("외장 메모리 — 폴더 접근(SAF): " + p.safDisplayPath() + "  (F2 이름 · F7 새 폴더 · F8 삭제)");
            return;
        }

        if (ready.size() == 1) {
            openVolume(ready.get(0));
            return;
        }
        if (ready.size() > 1) {
            String[] labels = new String[ready.size()];
            for (int i = 0; i < ready.size(); i++) labels[i] = ready.get(i).shortLabel();
            dialog = DosDialog.show(this, dialogHost(), "외장 메모리 — 어느 볼륨을 열까요?",
                    new String[]{"지금 바로 열 수 있는 외장 볼륨이 " + ready.size() + "개 있습니다."},
                    null, labels, new DosDialog.OnResult() {
                        @Override
                        public void onChoose(int index, String input) {
                            dialog = null;
                            if (index < 0 || index >= ready.size()) return;
                            openVolume(ready.get(index));
                        }
                    });
            return;
        }
        // ③ 직접 접근이 막혔다 — 받아 둔 폴더 접근 URI 가 있으면 그리로.
        String saved = ExtStorage.savedTree(this);
        if (saved != null) {
            openSafRoot(saved);
            return;
        }
        String[] lines;
        if (all.isEmpty()) {
            lines = new String[]{
                    "SD카드나 USB 메모리가 꽂혀 있는지",
                    "확인해 주세요. (USB 는 OTG 어댑터로",
                    "꽂으면 잠시 뒤 인식됩니다.)",
                    "",
                    "찾지 못했다면 [폴더 선택]으로 골라 주세요.",
            };
        } else {
            ExtStorage.Volume v = all.get(0);
            lines = new String[]{
                    "외장 볼륨을 아직 읽을 수 없습니다.",
                    v.label + "  " + new File(v.describePath()).getName(),
                    v.describePath(),
                    "",
                    "[모든 파일 권한]을 켜면 바로 열립니다.",
                    "아니면 [폴더 선택]으로 그 볼륨의",
                    "맨 위 폴더를 골라 주세요.",
            };
        }
        dialog = DosDialog.show(this, dialogHost(), "외장 메모리 — 접근 권한이 필요합니다", lines, null,
                new String[]{"폴더 선택", "모든 파일 권한", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        if (index == 0) {
                            pickExtTree();
                        } else if (index == 1) {
                            pendingExternal = true;
                            openAllFilesSettings();
                            setMsg("설정에서 MDIR 의 '모든 파일 접근 권한'을 켜면 외장 메모리를 바로 다시 엽니다");
                        } else {
                            setMsg("외장 메모리 열기를 취소했습니다");
                        }
                    }
                });
    }

    /** 직접 열 수 있는 외장 볼륨 뿌리를 이 패널에 연다. */
    private void openVolume(ExtStorage.Volume v) {
        if (v.path == null) {
            setMsg("이 볼륨의 경로를 알 수 없습니다 — [폴더 선택]으로 골라 주세요");
            pickExtTree();
            return;
        }
        Panel p = panels[active];
        p.clearSaf();
        navigate(active, v.path);
        setMsg("외장 " + v.label + " — " + v.path
                + "   Space=선택 · F5 복사 · F6 이동 · F8 삭제");
    }

    /** 안드로이드 폴더 선택 창을 연다 — SD카드·USB 의 맨 위 폴더를 고르게 한다. */
    private void pickExtTree() {
        try {
            startActivityForResult(ExtStorage.treeIntent(), REQ_EXT_TREE);
            setMsg("외장 메모리 — 폴더 선택 창에서 SD카드·USB 의 맨 위 폴더를 고르고 [이 폴더 사용]을 누르세요");
        } catch (ActivityNotFoundException e) {
            setMsg("폴더 선택 창을 열 수 없습니다 — 기기에 '파일'·'문서' 앱이 있는지 확인해 주세요");
        } catch (RuntimeException e) {
            setMsg("폴더 선택 창을 열지 못했습니다: " + e.getMessage());
        }
    }

    @Override
    protected void onActivityResult(int req, int res, Intent data) {
        super.onActivityResult(req, res, data);
        // v1.0.15 — [🎤] 음성 인식 결과
        if (req == REQ_VOICE) {
            String text = null;
            if (res == RESULT_OK && data != null) {
                try {
                    ArrayList<String> got = data.getStringArrayListExtra(RecognizerIntent.EXTRA_RESULTS);
                    if (got != null && !got.isEmpty()) text = got.get(0);
                } catch (RuntimeException ignored) {
                }
            }
            if (text == null || text.trim().isEmpty()) {
                setMsg("듣지 못했습니다 — 글로 입력해 주세요");
                askBrainText();
                return;
            }
            setMsg("[🎤] \"" + text.trim() + "\"");
            runBrain(text.trim());
            return;
        }
        if (req != REQ_EXT_TREE) return;
        Uri uri = (res == RESULT_OK && data != null) ? data.getData() : null;
        if (uri == null) {
            setMsg("외장 메모리 폴더 선택을 취소했습니다");
            return;
        }
        String tree = ExtStorage.takeTree(this, uri);
        if (tree == null) {
            setMsg("폴더 접근 권한을 받지 못했습니다 — [이 폴더 사용]에서 [허용]을 눌러 주세요");
            return;
        }
        openSafRoot(tree);
    }

    /** 받은 폴더 접근(SAF) 권한으로 이 패널을 그 폴더 뿌리에 연다. */
    private void openSafRoot(String tree) {
        String root = ExtStorage.rootDocId(tree);
        if (root == null) {
            setMsg("폴더 접근 URI 를 읽지 못했습니다 — [외장]을 다시 눌러 주세요");
            return;
        }
        Panel p = panels[active];
        p.clearSaf();
        p.safTree = tree;
        p.safRoot = root;
        p.safDocId = root;
        p.safLabel = ExtStorage.treeLabel(tree);
        p.path = p.safLabel;
        p.searchMode = false;
        p.closeScan();
        p.cursor = 0;
        p.top = 0;
        p.marks.clear();
        loadPanel(active);
        setMsg("외장 메모리 — 폴더 접근(SAF)으로 열었습니다: " + p.safLabel
                + "   [..] 위로 · F2 이름 · F7 새 폴더 · F8 삭제");
    }

    /** SAF 모드 패널의 목록을 읽는다 — Rust 엔진 대신 안드로이드 폴더 접근으로. */
    private void loadSafPanel(int idx) {
        final Panel p = panels[idx];
        String keep = p.current() == null ? null : p.current().name;
        ArrayList<ExtStorage.Item> items;
        try {
            items = ExtStorage.children(this, p.safTree, p.safDocId);
        } catch (Exception e) {
            setMsg("외장 폴더를 읽지 못했습니다: " + e.getMessage()
                    + " — [외장]을 다시 눌러 폴더를 고르세요");
            return;
        }
        p.rows.clear();
        p.marks.clear();
        p.searchMode = false;
        p.closeScan();
        if (!p.safIds.isEmpty()) {
            Panel.Row up = new Panel.Row();
            up.name = "..";
            up.parent = true;
            up.isDir = true;
            up.fullPath = p.safDisplayPath();
            up.docId = p.safParentDocId();
            p.rows.add(up);
        }
        int skipped = 0;
        for (ExtStorage.Item it : items) {
            boolean h = it.name.startsWith(".");
            if (h && !showHidden) {
                skipped++;
                continue;
            }
            Panel.Row r = new Panel.Row();
            r.name = it.name;
            r.isDir = it.dir;
            r.size = it.size;
            r.mtime = it.mtime;
            r.ext = it.ext;
            r.hidden = h;
            r.fullPath = it.uri;
            r.docId = it.docId;
            p.rows.add(r);
        }
        ExtRule.sort(p.rows, sortKey, sortDesc);
        p.path = p.safDisplayPath();
        p.cursor = 0;
        p.top = 0;
        if (keep != null) {
            int k = indexOf(p, keep);
            if (k >= 0) p.cursor = k;
        }
        if (views[idx] != null) {
            views[idx].setPanel(p, idx == active);
            views[idx].ensureCursorVisible();
        }
        updateInfo();
    }

    /** SAF 모드에서 Enter·한 번 더 탭 — 폴더면 들어가고, 파일이면 그 형식의 앱으로 넘긴다. */
    private void openCursorSaf(int i) {
        Panel p = panels[i];
        Panel.Row r = p.current();
        if (r == null) return;
        if (r.parent) {
            goParent();
            return;
        }
        if (r.isDir) {
            if (r.docId == null) {
                setMsg("이 폴더를 열 수 없습니다 — [외장]을 다시 눌러 주세요");
                return;
            }
            p.safIds.add(r.docId);
            p.safNames.add(r.name);
            p.safDocId = r.docId;
            p.cursor = 0;
            p.top = 0;
            p.marks.clear();
            loadPanel(i);
            setMsg("외장: " + p.safDisplayPath());
            return;
        }
        if (r.fullPath == null) return;
        try {
            Uri uri = Uri.parse(r.fullPath);
            Intent it = new Intent(Intent.ACTION_VIEW);
            it.setDataAndType(uri, OpenRule.mimeOf(r.name));
            it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            if (OpenRule.kindOf(r.name) == OpenRule.OPEN_INSTALL) {
                it.setClipData(android.content.ClipData.newRawUri(r.name, uri));
            }
            startActivity(it);
            setMsg("앱으로 여는 중 — " + r.name + "   (" + OpenRule.mimeOf(r.name) + ")");
        } catch (ActivityNotFoundException e) {
            setMsg("이 형식(" + OpenRule.mimeOf(r.name) + ")을 여는 앱이 없습니다");
        } catch (RuntimeException e) {
            setMsg("앱으로 열지 못했습니다: " + e.getMessage());
        }
    }

    // ───────────────────────────────────────────── 사진 크게 보기 (v1.0.7 → v1.0.8 넘기기)

    /** [파일 정보] 의 썸네일 탭을 사진 크게 보기 팝업에 잇는다. */
    private void attachImageTap(FileInfoView v) {
        if (v == null) return;
        v.setOnImageTap(new FileInfoView.OnImageTap() {
            @Override
            public void onImageTap(String path, String name) {
                showImagePopup(path, name);
            }
        });
    }

    // ────────────────────────────────────── v1.0.24b [파일 정보] 영상 재생

    /**
     * [파일 정보] 영상 미리보기를 탭했을 때 — 사진과 **같은 틀** 안에서 바로 재생한다.
     * 틀(각도·크기·자리)은 `FileInfoView` 가 Rust(`MdirCore.photoInfoFit`)로 고른 값을 그대로 쓴다.
     * 재생기는 `TextureView` + `MediaPlayer` 라 추가 라이브러리가 없다.
     */
    private void attachVideoTap(FileInfoView v) {
        if (v == null) return;
        v.setOnVideoTap(new FileInfoView.OnVideoTap() {
            @Override
            public void onVideoTap(String path, android.graphics.RectF box) {
                playInfoVideo();
            }
        });
        // 창 폭을 끌거나 돌려서 미리보기 자리가 바뀌면 재생기도 같은 자리로 다시 놓는다.
        v.setOnPreviewMoved(new Runnable() {
            public void run() {
                if (infoVideo != null && infoVideo.isActive() && infoView != null) {
                    android.graphics.RectF r = infoView.previewBox();
                    infoVideo.place(infoView.previewDeg(), Math.round(r.width()),
                            Math.round(r.height()), r);
                }
            }
        });
    }

    /** 지금 커서의 영상을 [파일 정보] 틀 안에서 재생(이미 재생 중이면 그대로). */
    private void playInfoVideo() {
        if (infoVideo == null || infoView == null) {
            setMsg("영상 재생은 오른쪽 [파일 정보] 패널을 펼쳤을 때 됩니다");
            return;
        }
        Panel.Row r = cur().current();
        if (r == null || r.isDir) return;
        String p = r.fullPath != null ? r.fullPath : Panel.join(cur().path, r.name);
        if (p == null || !p.startsWith("/")) {
            setMsg("폴더 접근(SAF) 목록의 영상은 이 자리에서 재생할 수 없습니다 — Enter 로 앱에서 여세요");
            return;
        }
        android.graphics.RectF box = infoView.previewBox();
        infoVideo.play(p, infoView.previewDeg(), Math.round(box.width()),
                Math.round(box.height()), box);
    }

    /** 영상 재생기의 알림 — 상태줄에 짧게 알린다. */
    private InfoVideo.Listener infoVideoListener() {
        return new InfoVideo.Listener() {
            @Override
            public void onVideoPlay(String path) {
                setMsg("재생 중 (무음) — 오른쪽 아래 스피커 단추로 소리, 영상 탭하면 일시정지");
            }

            @Override
            public void onVideoStop(String path) {
            }

            @Override
            public void onVideoError(String path, String why) {
                setMsg(why);
            }

            @Override
            public void onVideoSound(String path, boolean muted) {
                setMsg(VideoSound.message(muted));
            }
        };
    }

    /** 재생 중인 영상을 바로 멈추고 놓는다 — 커서 이동·패널 닫기·백그라운드. */
    private void stopInfoVideo() {
        if (infoVideo != null && infoVideo.isActive()) infoVideo.stop();
    }

    /**
     * 화면 가운데 큰 사진 — 같은 폴더의 그림들을 차례로 넘겨 본다 (v1.0.8).
     *
     * 그림 목록과 지금 위치는 Rust 엔진(`mdir-core::gallery`)이 계산한다 — 폴더·검색·최근 목록
     * 어느 쪽에서 열어도 그 목록 순서 그대로 이전·다음이 된다. 폴더 접근(SAF) 목록은 content://
     * 라 파일로 바로 읽을 수 없어 예전처럼 안내만 한다.
     */
    private void showImagePopup(String path, String name) {
        if (path == null) return;
        if (!path.startsWith("/")) {
            // 폴더 접근(SAF) 목록의 항목은 content:// URI 라 파일로 바로 읽을 수 없다.
            setMsg("폴더 접근 모드에서는 크게 보기를 할 수 없습니다 — Enter 로 앱에서 여세요");
            return;
        }
        imagePanel = active;
        String[] images = null;
        int at = 0;
        Panel p = panels[imagePanel];
        int n = p.rows.size();
        String[] paths = new String[n];
        boolean[] dirs = new boolean[n];
        for (int k = 0; k < n; k++) {
            Panel.Row r = p.rows.get(k);
            paths[k] = r.fullPath;
            dirs[k] = r.isDir;
        }
        try {
            JSONObject o = new JSONObject(MdirCore.gallery(paths, dirs, path));
            JSONArray arr = o.optJSONArray("images");
            int k = o.optInt("index", -1);
            if (o.optBoolean("ok", false) && arr != null && arr.length() > 0 && k >= 0) {
                images = new String[arr.length()];
                for (int j = 0; j < arr.length(); j++) images[j] = arr.optString(j);
                at = k;
            }
        } catch (Exception ignored) {
        }
        if (images == null) {          // 엔진이 못 찾았으면 이 한 장만
            images = new String[]{path};
            at = 0;
        }
        hideImagePopup();
        imagePopup = new ImagePopup(this, images, at, new ImagePopup.Listener() {
            @Override
            public void onPage(int index, String now) {
                syncImageCursor(now);
            }

            @Override
            public void onClose(int index, String now) {
                syncImageCursor(now);
                hideImagePopup();
            }
        });
        overlayHost().addView(imagePopup, new FrameLayout.LayoutParams(-1, -1));
        imagePopup.requestFocus();
        String msg = images.length > 1
                ? "사진 " + images.length + "장 — 좌우로 밀거나 끝 20%를 탭해 넘기기 · 한 번 탭 = 전체화면 · [자동] = 3·5초"
                : "사진 크게 보기 — 두 손가락 확대 · 한 번 탭 = 전체화면 · [종료]·[✕]·뒤로 가기로 닫기";
        setMsg(msg);
    }

    /** 사진을 넘기거나 닫았다 — 뒤쪽 활성 패널의 커서도 그 사진으로 옮긴다. */
    private void syncImageCursor(String path) {
        if (path == null) return;
        Panel p = panels[imagePanel];
        for (int i = 0; i < p.rows.size(); i++) {
            if (path.equals(p.rows.get(i).fullPath)) {
                p.cursor = i;
                if (views[imagePanel] != null) {
                    views[imagePanel].ensureCursorVisible();
                }
                updateInfo();
                return;
            }
        }
    }

    private void hideImagePopup() {
        final ImagePopup v = imagePopup;
        if (v == null) return;
        imagePopup = null;
        if (root == null) return;
        // 누른 그 자리(터치 처리 중)에서 뷰를 떼지 않고, 이번 프레임이 끝난 뒤 붙었으면 뗀다.
        root.post(new Runnable() {
            public void run() {
                if (v.getParent() instanceof ViewGroup) {
                    ((ViewGroup) v.getParent()).removeView(v);
                }
            }
        });
    }

    private View buildKeyBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, Dos.dp(this, 3), 0, 0);

        row.addView(Dos.key(this, "\u25B2", new Runnable() {
            public void run() {
                moveCursor(-1);
            }
        }), keyLp());
        row.addView(Dos.key(this, "\u25BC", new Runnable() {
            public void run() {
                moveCursor(1);
            }
        }), keyLp());
        row.addView(Dos.key(this, "PgUp", new Runnable() {
            public void run() {
                page(-1);
            }
        }), keyLp());
        row.addView(Dos.key(this, "PgDn", new Runnable() {
            public void run() {
                page(1);
            }
        }), keyLp());
        row.addView(Dos.key(this, "Space 선택", new Runnable() {
            public void run() {
                markAndDown();
            }
        }), keyLp());
        row.addView(Dos.key(this, "Enter", new Runnable() {
            public void run() {
                openCursor(active);
            }
        }), keyLp());
        row.addView(Dos.key(this, ".. 상위", new Runnable() {
            public void run() {
                goParent();
            }
        }), keyLp());
        row.addView(Dos.key(this, "Tab 전환", new Runnable() {
            public void run() {
                switchActive();
            }
        }), keyLp());
        return row;
    }

    private View buildFnBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, Dos.dp(this, 3), 0, 0);

        row.addView(Dos.key(this, "F1 도움말", new Runnable() {
            public void run() {
                help();
            }
        }), keyLp());
        row.addView(Dos.key(this, "Tab 전환", new Runnable() {
            public void run() {
                switchActive();
            }
        }), keyLp());
        row.addView(Dos.key(this, "전체선택", new Runnable() {
            public void run() {
                selectAll();
            }
        }), keyLp());
        row.addView(Dos.key(this, "F2 이름", new Runnable() {
            public void run() {
                doRename();
            }
        }), keyLp());
        row.addView(Dos.key(this, "F3 보기", new Runnable() {
            public void run() {
                doView();
            }
        }), keyLp());
        row.addView(Dos.key(this, "F5 복사", new Runnable() {
            public void run() {
                doCopyMove(true);
            }
        }), keyLp());
        row.addView(Dos.key(this, "F6 이동", new Runnable() {
            public void run() {
                doCopyMove(false);
            }
        }), keyLp());
        row.addView(Dos.key(this, "F7 새폴더", new Runnable() {
            public void run() {
                doMkdir();
            }
        }), keyLp());
        row.addView(Dos.key(this, "F8 삭제", new Runnable() {
            public void run() {
                doDelete();
            }
        }), keyLp());
        row.addView(Dos.key(this, "F9 찾기", new Runnable() {
            public void run() {
                doSearch();
            }
        }), keyLp());
        row.addView(Dos.key(this, "ZIP", new Runnable() {
            public void run() {
                doZip();
            }
        }), keyLp());
        row.addView(Dos.key(this, "정렬", new Runnable() {
            public void run() {
                doSort();
            }
        }), keyLp());
        return row;
    }

    private View buildStatusBar() {
        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        col.setBackground(Dos.box(this, Dos.CYAN, Dos.BG, 1f));
        int px = Dos.dp(this, 5);
        col.setPadding(px, Dos.dp(this, 2), px, Dos.dp(this, 2));

        statusMsg = Dos.label(this, "", Dos.YELLOW, 11f);
        statusMsg.setSingleLine(true);
        statusMsg.setEllipsize(android.text.TextUtils.TruncateAt.END);
        col.addView(statusMsg, lp(-1, -2, 0));

        // 간단 보기는 목록에 이름만 있으므로, 커서 항목의 전체 이름·크기·수정시각을
        // 여기(맨 아래 상태줄)에 보여 준다.
        statusItemName = null;
        statusItemMeta = null;
        if (simpleView) {
            LinearLayout item = new LinearLayout(this);
            item.setOrientation(LinearLayout.HORIZONTAL);
            item.setGravity(Gravity.CENTER_VERTICAL);
            statusItemName = Dos.label(this, "", Dos.WHITE, 10.5f);
            statusItemName.setSingleLine(true);
            statusItemName.setEllipsize(android.text.TextUtils.TruncateAt.END);
            item.addView(statusItemName, lp(0, -2, 1f));
            statusItemMeta = Dos.label(this, "", Dos.CYAN, 10f);
            statusItemMeta.setSingleLine(true);
            item.addView(statusItemMeta, lp(-2, -2, 0));
            col.addView(item, lp(-1, -2, 0));
        }

        statusInfo = Dos.label(this, "", Dos.PALE, 10f);
        statusInfo.setSingleLine(true);
        col.addView(statusInfo, lp(-1, -2, 0));
        return col;
    }

    private void updateBadge() {
        if (activeBadge != null) {
            activeBadge.setText("패널 " + (active == 0 ? "A" : "B"));
        }
    }

    // ────────────────────────────────────────────── 패널 읽기

    private void loadPanel(int i) {
        Panel p = panels[i];
        // v1.0.7 — 외장 메모리를 폴더 접근(SAF)으로 보고 있으면 안드로이드 쪽에서 읽는다.
        if (p.safMode()) {
            loadSafPanel(i);
            return;
        }
        if (p.scanMode()) {
            // 최근 파일·미디어 목록은 사용자가 다시 누를 때만 새로 훑는다.
            if (views[i] != null) {
                views[i].setPanel(p, i == active);
                views[i].ensureCursorVisible();
            }
            updateInfo();
            return;
        }
        String keep = p.current() == null ? null : p.current().name;
        String json = MdirCore.list(p.path, sortKey, sortDesc, showHidden);
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) {
                setMsg("읽기 실패: " + o.optString("err"));
                return;
            }
            p.path = o.optString("path", p.path);
            p.searchMode = false;
            p.clearVoice();
            p.rows.clear();
            JSONArray arr = o.optJSONArray("entries");
            if (arr != null) {
                for (int k = 0; k < arr.length(); k++) {
                    JSONObject e = arr.getJSONObject(k);
                    Panel.Row r = new Panel.Row();
                    r.name = e.optString("n");
                    r.parent = "..".equals(r.name);
                    r.isDir = e.optBoolean("d", false);
                    r.size = e.optLong("s", 0);
                    r.mtime = e.optLong("t", 0);
                    r.ext = e.optString("x", "");
                    r.hidden = e.optBoolean("h", false);
                    r.fullPath = r.parent ? p.parentPath() : Panel.join(p.path, r.name);
                    p.rows.add(r);
                }
            }
            JSONArray warn = o.optJSONArray("warnings");
            if (warn != null && warn.length() > 0) {
                setMsg("주의: " + warn.optString(0));
            }
        } catch (Exception e) {
            setMsg("목록을 읽지 못했습니다: " + e.getMessage());
            return;
        }
        p.cursor = 0;
        p.top = 0;
        if (keep != null) {
            int idx = indexOf(p, keep);
            if (idx >= 0) p.cursor = idx;
        }
        p.marks.clear();
        if (views[i] != null) {
            views[i].setPanel(p, i == active);
            views[i].ensureCursorVisible();
        }
        updateInfo();
    }

    private int indexOf(Panel p, String name) {
        for (int i = 0; i < p.rows.size(); i++) {
            if (p.rows.get(i).name.equals(name)) return i;
        }
        return -1;
    }

    private void loadBoth() {
        loadPanel(0);
        loadPanel(1);
        updateInfo();
    }

    private void updateInfo() {
        updateItem();
        // v1.0.24b — 커서가 다른 파일로 옮겨 갔으면 [파일 정보]에서 재생 중인 영상을 멈춘다.
        if (infoVideo != null && infoVideo.isActive()) {
            Panel.Row now = cur().current();
            String nowPath = (now == null || now.parent) ? null
                    : (now.fullPath != null ? now.fullPath : Panel.join(cur().path, now.name));
            if (!infoVideo.pathNow().equals(nowPath)) infoVideo.stop();
        }
        if (infoView != null) infoView.setFile(cur().current(), cur().path);
        if (statusInfo == null) return;
        Panel a = panels[0];
        Panel b = panels[1];
        String sort = sortName() + (sortDesc ? "\u25BC" : "\u25B2");
        String free = panels[active].safMode() ? "외장(SAF)" : Dos.freeSpace(panels[active].path);
        statusInfo.setText("A " + countText(a) + "  B " + countText(b)
                + "  |  " + sort + (showHidden ? " 숨김ON" : "")
                + "  |  " + (simpleView ? "간단" : "자세히") + " " + fontSpText()
                + "  |  테마 " + Dos.themeName()
                + "  |  여유 " + free);
    }

    /** 간단 보기 — 커서 항목의 전체 이름·크기·수정시각을 상태줄에 채운다. */
    private void updateItem() {
        if (statusItemName == null || statusItemMeta == null) return;
        Panel.Row r = cur().current();
        if (r == null) {
            statusItemName.setText("—");
            statusItemMeta.setText("");
            return;
        }
        String nm = r.display();
        if (r.fromRoot != null && r.fullPath != null) nm = r.fullPath;
        statusItemName.setText(nm);
        if (r.parent) {
            statusItemMeta.setText("상위 폴더");
        } else if (r.isDir) {
            statusItemMeta.setText("폴더   " + Dos.date(r.mtime));
        } else {
            statusItemMeta.setText(Dos.size(r.size) + "   " + Dos.date(r.mtime));
        }
    }

    private String countText(Panel p) {
        String s = String.valueOf(p.count());
        if (p.marks.size() > 0) s += "(선택" + p.marks.size() + ")";
        if (p.mediaKind != MediaScan.NONE) s = MediaScan.label(p.mediaKind) + s;
        else if (p.recentMode) s = (p.recentFolders ? "최근폴더" : "최근") + s;
        return s;
    }

    private String sortName() {
        switch (sortKey) {
            case MdirCore.SORT_SIZE:
                return "크기";
            case MdirCore.SORT_TIME:
                return "날짜";
            case MdirCore.SORT_EXT:
                return "확장자";
            default:
                return "이름";
        }
    }

    private void setMsg(String s) {
        if (statusMsg != null) statusMsg.setText(s);
    }

    // ────────────────────────────────────────────── 조작

    private Panel cur() {
        return panels[active];
    }

    private Panel other() {
        return panels[1 - active];
    }

    private void setActive(int i) {
        if (i == active) return;
        active = i;
        for (int k = 0; k < 2; k++) {
            if (views[k] != null) views[k].setActive(k == active);
        }
        showSinglePanel();
        updateBadge();
        updateInfo();
    }

    private void switchActive() {
        setActive(1 - active);
        setMsg("패널 " + (active == 0 ? "A" : "B") + " 활성 — " + cur().path
                + (cur().scanMode() ? "  " + cur().scanLabel() : ""));
    }

    private void moveCursor(int d) {
        Panel p = cur();
        if (p.rows.isEmpty()) return;
        int n = p.rows.size();
        int nc = Math.max(0, Math.min(n - 1, p.cursor + d));
        if (nc != p.cursor) {
            p.cursor = nc;
            if (views[active] != null) views[active].ensureCursorVisible();
            updateInfo();
        }
    }

    /** ▲▼ — 아이콘 보기에서는 한 줄(열 수만큼), 목록에서는 한 항목씩 (v1.0.9). */
    private void moveRow(int d) {
        DirPanelView v = views[active];
        int step = v != null && v.isIcons() ? d * Math.max(1, v.iconColsShown()) : d;
        moveCursor(step);
    }

    /** 아이콘 보기에서 ◀▶ — 타일 하나 옆으로. */
    private void moveTile(int d) {
        moveCursor(d);
    }

    private void moveCursorTo(int idx) {
        Panel p = cur();
        if (p.rows.isEmpty()) return;
        p.cursor = Math.max(0, Math.min(p.rows.size() - 1, idx));
        if (views[active] != null) views[active].ensureCursorVisible();
        updateInfo();
    }

    /** 글자를 누르면 그 글자로 시작하는 첫 항목으로 커서를 옮긴다 (도스 방식). */
    private void jumpTo(char c) {
        Panel p = cur();
        int n = p.rows.size();
        if (n == 0) return;
        String key = String.valueOf(c).toLowerCase();
        for (int k = 1; k <= n; k++) {
            int i = (p.cursor + k) % n;
            Panel.Row r = p.rows.get(i);
            if (!r.parent && r.name.toLowerCase().startsWith(key)) {
                p.cursor = i;
                if (views[active] != null) views[active].ensureCursorVisible();
                updateInfo();
                setMsg("'" + c + "' → " + r.name);
                return;
            }
        }
        setMsg("'" + c + "' 로 시작하는 항목이 없습니다");
    }

    private void page(int d) {
        Panel p = cur();
        int rows = views[active] == null ? 10 : views[active].visibleEntries();
        p.page(d, rows);
        if (views[active] != null) views[active].ensureCursorVisible();
        updateInfo();
    }

    /** 간단 보기 — 한 열 너비만큼 커서를 왼쪽·오른쪽으로 옮긴다. */
    private void moveColumn(int d) {
        Panel p = cur();
        if (p.rows.isEmpty() || views[active] == null) return;
        int before = p.cursor;
        p.moveColumn(d, views[active].visibleRows());
        views[active].ensureCursorVisible();
        updateInfo();
        if (p.cursor == before) {
            setMsg(d < 0 ? "첫 열입니다 — Tab 으로 패널 전환"
                    : "마지막 열입니다 — Tab 으로 패널 전환");
        }
    }

    private void markAndDown() {
        Panel p = cur();
        Panel.Row r = p.current();
        if (r == null || r.parent) {
            moveCursor(1);
            return;
        }
        p.toggleMark();
        moveCursor(1);
        if (views[active] != null) views[active].invalidate();
        setMsg("선택 " + p.marks.size() + "개 — F5 복사 / F6 이동");
        updateInfo();
    }

    private void selectAll() {
        Panel p = cur();
        for (Panel.Row r : p.rows) {
            if (!r.parent) p.marks.add(r.fullPath);
        }
        if (views[active] != null) views[active].invalidate();
        setMsg("전체 " + p.marks.size() + "개 선택 — F5 복사 / F6 이동");
        updateInfo();
    }

    private void navigate(int i, String path) {
        Panel p = panels[i];
        p.clearSaf();          // v1.0.7 — 내장·다른 폴더로 옮기면 폴더 접근 모드도 끝난다
        p.path = path;
        p.searchMode = false;
        p.searchPattern = "";
        p.clearVoice();
        p.closeScan();
        p.cursor = 0;
        p.top = 0;
        p.marks.clear();
        loadPanel(i);
        setMsg((i == 0 ? "A" : "B") + ": " + p.path);
    }

    private void goParent() {
        Panel p = cur();
        if (p.safMode()) {
            if (p.safIds.isEmpty()) {
                setMsg("외장 메모리의 맨 위 폴더입니다 — [내장]을 누르면 내장 메모리로 돌아갑니다");
                return;
            }
            p.safIds.remove(p.safIds.size() - 1);
            p.safNames.remove(p.safNames.size() - 1);
            p.safDocId = p.safIds.isEmpty() ? p.safRoot : p.safIds.get(p.safIds.size() - 1);
            p.cursor = 0;
            p.top = 0;
            p.marks.clear();
            loadPanel(active);
            setMsg("외장: " + p.safDisplayPath());
            return;
        }
        if (p.scanMode()) {
            String what = p.scanLabel();
            p.closeScan();
            loadPanel(active);
            setMsg(what + " 목록을 닫았습니다");
            return;
        }
        if (p.searchMode) {
            p.searchMode = false;
            loadPanel(active);
            setMsg("검색 결과를 닫았습니다");
            return;
        }
        String parent = p.parentPath();
        if (parent == null || parent.equals(p.path)) {
            setMsg("여기가 최상위 폴더입니다");
            return;
        }
        navigate(active, parent);
    }

    private void openCursor(int i) {
        Panel p = panels[i];
        if (p.safMode()) {          // v1.0.7 — 폴더 접근(SAF) 목록
            openCursorSaf(i);
            return;
        }
        Panel.Row r = p.current();
        if (r == null) return;
        if (p.voiceLabel != null) {
            // v1.0.15 — 말로 찾은 목록: 폴더면 들어가고 파일이면 바로 연다
            if (r.isDir) {
                navigate(i, r.fullPath);
            } else {
                openFile(r.fullPath);
            }
            return;
        }
        if (p.scanMode()) {
            if (r.isDir) {
                navigate(i, r.fullPath);
            } else {
                openFile(r.fullPath);
            }
            return;
        }
        if (p.searchMode) {
            String full = r.fullPath;
            String parent = pathOf(full);
            p.searchMode = false;
            p.searchPattern = "";
            p.path = parent;
            loadPanel(i);
            int idx = indexOf(p, nameOf(full));
            p.cursor = Math.max(0, idx);
            if (views[i] != null) views[i].ensureCursorVisible();
            setMsg("이동: " + full);
            return;
        }
        if (r.parent) {
            goParent();
        } else if (r.isDir) {
            navigate(i, r.fullPath);
        } else {
            openFile(r.fullPath);
        }
    }

    private static String nameOf(String path) {
        int i = path.lastIndexOf('/');
        return i < 0 ? path : path.substring(i + 1);
    }

    /**
     * F3 보기 — 늘 내장 보기(줄 번호·헥사 덤프·이미지). .zip 은 목록 창.
     * v1.0.5 부터 목록에서 누를 때(openFile)와 F3 가 갈라진다 — F3 는 예전 그대로 내장 보기다.
     */
    private void viewFile(String path) {
        if (OpenRule.kindOf(path) == OpenRule.OPEN_ZIP) {
            zipDialog(path);
            return;
        }
        Intent it = new Intent(this, ViewerActivity.class);
        it.putExtra("path", path);
        startActivity(it);
    }

    /**
     * 목록에서 파일을 열 때(한 번 더 탭·Enter) — 형식에 맞는 곳으로 보낸다 (v1.0.9 · v1.0.29).
     * .apk → 패키지 설치기, .zip → 내장 ZIP 창,
     * 그 밖의 **모든 파일** → 기억해 둔 연결대로. 사진·동영상·글은 [MDIR 보기] 를 고를 수 있고,
     * .pdf·.hwp·.mp3 처럼 MDIR 이 열지 못하는 형식은 **설치된 앱 중에서 골라** 그 앱까지 기억한다.
     */
    private void openFile(String path) {
        switch (OpenRule.kindOf(path)) {
            case OpenRule.OPEN_ZIP:
                zipDialog(path);
                return;
            case OpenRule.OPEN_INSTALL:
                installApk(path);
                return;
            default:
                openFileChoice(path, false);
        }
    }

    // ────────────────────────────────────── 연 파일 열기 (v1.0.9 · v1.0.29)

    /**
     * 파일을 열 때 — 확장자에 기억해 둔 연결이 있으면 그대로, 없으면 도스 선택 창을 띄운다.
     *
     * 선택 창: **[MDIR 보기] ↔ [다른 앱 선택]** + `이 확장자(.)ext 를 늘 이렇게 열기` 체크.
     *   · MDIR 이 보여 줄 수 있는 형식(사진·동영상·글)만 [MDIR 보기] 단추가 나온다.
     *   · [다른 앱 선택] 은 그 MIME 을 여는 앱이 여럿이면 **앱 목록**을 띄우고, 고른 앱의
     *     패키지명까지 기억한다(`ExtLink.APP_PKG`) — 다음부터는 그 앱으로 바로 열린다.
     *
     * @param forceAsk 기억해 둔 연결을 건너뛰고 **반드시 물어본다** (롱탭 [연결 프로그램])
     */
    private void openFileChoice(String path, boolean forceAsk) {
        if (path == null) return;
        final boolean video = MediaRule.isVideo(path);
        final String ext = ExtLink.extOf(path);
        if (!path.startsWith("/")) {
            // 폴더 접근(SAF) 목록의 content:// — MDIR 뷰어는 파일로 바로 읽지 못한다.
            setMsg("폴더 접근 모드의 항목은 MDIR 로 열 수 없습니다 — 다른 앱으로 엽니다");
            openWithApp(path);
            return;
        }
        int saved = forceAsk ? ExtLink.NONE : extLink.get(ext);
        if (saved == ExtLink.MDIR) {
            openInMdir(path, video);
            return;
        }
        if (saved == ExtLink.APP) {
            openWithApp(path);
            return;
        }
        if (saved == ExtLink.APP_PKG) {
            openWithPackage(path, extLink.packageOf(ext));
            return;
        }
        final boolean viewable = ExtLink.showsMdirButton(path);
        final String[] buttons = viewable
                ? new String[]{ExtLink.buttonLabelFor(path), "[다른 앱 선택]", "취소"}
                : new String[]{"[다른 앱 선택]", "취소"};
        String[] lines = viewable
                ? new String[]{
                        (video ? "동영상: " : (MediaRule.isImage(path) ? "사진: " : "파일: ")) + nameOf(path),
                        "[MDIR 보기] — 앱 안에서 바로 (" + (video ? "재생" : "줄·헥사·그림") + "), 같은 폴더 이전/다음",
                        "[다른 앱 선택] — 기기에 설치된 앱 중에서 고릅니다 (앱까지 기억 가능)",
                }
                : new String[]{
                        "파일: " + nameOf(path),
                        "MDIR 이 열지 못하는 형식입니다 — 이 형식을 여는 앱을 골라 주세요.",
                        "여러 개면 고른 앱의 패키지명까지 기억해 다음부터 그 앱으로 엽니다.",
                };
        dialog = DosDialog.showCheck(this, dialogHost(),
                "[연결] — 어떻게 열까요",
                lines,
                "이 확장자(." + (ext.isEmpty() ? "?" : ext) + ")를 늘 이렇게 열기  — [연결] 에서 다시 정할 수 있습니다",
                false, buttons, new DosDialog.OnResultCheck() {
                    @Override
                    public void onChoose(int index, String input, boolean remember) {
                        dialog = null;
                        hangul.reset();
                        if (index < 0) return;
                        boolean mdir = viewable && index == 0;
                        boolean other = viewable ? index == 1 : index == 0;
                        if (!mdir && !other) {
                            setMsg("열기를 취소했습니다");
                            return;
                        }
                        if (mdir) {
                            if (remember) rememberChoice(ext, ExtLink.MDIR, path);
                            openInMdir(path, video);
                            return;
                        }
                        if (remember) rememberChoice(ext, ExtLink.APP, path);
                        pickApp(path, remember);
                    }
                });
    }

    /** 고른 연결을 확장자에 기억시킨다. */
    private void rememberChoice(String ext, int choice, String path) {
        if (ext.isEmpty()) return;
        extLink.put(ext, choice);
        savePrefs();
        setMsg("." + ext + " → " + ExtLink.labelFor(choice, path) + " (기억함 · [연결] 에서 변경)");
    }

    /**
     * [다른 앱 선택] — 이 형식을 여는 설치 앱 목록을 띄운다 (v1.0.29).
     * 앱이 하나뿐이면 바로 열고, 여럿이면 골라서 **패키지명까지 기억**한다.
     */
    private void pickApp(final String path, final boolean remember) {
        final java.util.List<FileOpen.AppChoice> apps = FileOpen.viewApps(this, path);
        if (apps.isEmpty()) {
            setMsg("이 형식(" + OpenRule.mimeOf(path) + ")을 여는 앱이 없습니다 — 내장 보기로 엽니다");
            viewFile(path);
            return;
        }
        if (apps.size() == 1) {
            if (remember) rememberApp(path, apps.get(0).packageName);
            openWithPackage(path, apps.get(0).packageName);
            return;
        }
        int n = Math.min(apps.size(), 6);
        String[] buttons = new String[n + 1];
        for (int i = 0; i < n; i++) buttons[i] = apps.get(i).label;
        buttons[n] = "취소";
        dialog = DosDialog.show(this, dialogHost(), "[다른 앱 선택] — " + OpenRule.mimeOf(path),
                new String[]{"이 형식을 여는 앱이 " + apps.size() + "개 있습니다.",
                        "고른 앱을 기억해 두면 다음부터 바로 그 앱으로 엽니다."}, null, buttons,
                new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        if (index < 0 || index >= apps.size()) {
                            setMsg("열기를 취소했습니다");
                            return;
                        }
                        FileOpen.AppChoice a = apps.get(index);
                        if (remember) rememberApp(path, a.packageName);
                        openWithPackage(path, a.packageName);
                    }
                });
    }

    /** 고른 앱의 패키지명까지 확장자에 기억시킨다. */
    private void rememberApp(String path, String pkg) {
        String ext = ExtLink.extOf(path);
        if (ext.isEmpty()) return;
        extLink.putApp(ext, pkg);
        savePrefs();
        setMsg("." + ext + " → 다른 앱 · " + pkg + " (기억함 · [연결] 에서 변경)");
    }

    /** 기억해 둔 패키지의 앱으로 연다 — 그 앱이 없어졌으면 다른 앱 고르기로 돌아간다. */
    private void openWithPackage(String path, String pkg) {
        if (pkg == null || pkg.isEmpty()) {
            openWithApp(path);
            return;
        }
        try {
            startActivity(FileOpen.viewIntentFor(path, pkg));
            setMsg("앱으로 여는 중 — " + pkg + "  (F3 = 내장 보기)");
        } catch (ActivityNotFoundException e) {
            setMsg("기억해 둔 앱(" + pkg + ")이 없습니다 — 다시 골라 주세요");
            pickApp(path, true);
        } catch (RuntimeException e) {
            setMsg("앱으로 열지 못했습니다 — 내장 보기로 엽니다");
            viewFile(path);
        }
    }

    /** 고른 파일을 MDIR 안에서 연다. */
    private void openInMdir(String path, boolean video) {
        if (video) openVideo(path);
        else if (MediaRule.isImage(path)) showImagePopup(path, nameOf(path));
        else viewFile(path);                      // v1.0.29 — 글·기타는 내장 보기
    }

    /**
     * 내장 동영상 플레이어 — 지금 목록의 동영상을 원래 순서대로 모아 이전/다음을 만든다.
     *
     * v1.0.29 — `영상`·`영상파일`·`최근파일`·`최근폴더`·`검색` 목록에서도 이전/다음이 되게 제한을 풀었다.
     * (예전에는 `!searchMode && !scanMode()` 인 폴더 목록에서만 모아서, 그 밖에서는 한 편만 열렸다)
     * 폴더 접근(SAF) 모드는 `content://` 라 내장 재생기를 쓰지 않는다.
     */
    private void openVideo(String path) {
        if (!path.startsWith("/")) {
            setMsg("폴더 접근 모드의 항목은 내장 플레이어로 열 수 없습니다 — 다른 앱으로 엽니다");
            openWithApp(path);
            return;
        }
        String[] videos = new String[]{path};
        int at = 0;
        Panel p = panels[active];
        if (!p.safMode()) {
            int n = p.rows.size();
            String[] paths = new String[n];
            boolean[] dirs = new boolean[n];
            for (int k = 0; k < n; k++) {
                Panel.Row r = p.rows.get(k);
                paths[k] = r.fullPath;
                dirs[k] = r.isDir;
            }
            String[] list = MediaRule.videos(paths, dirs);
            int idx = MediaRule.indexOf(list, path);
            if (list.length > 0 && idx >= 0) {
                videos = list;
                at = idx;
            }
        }
        hideImagePopup();
        imagePanel = active;
        if (videoPlayer != null) videoPlayer.close();
        videoPlayer = VideoPlayer.open(this, overlayHost(), videos, at, new VideoPlayer.Listener() {
            @Override
            public void onPage(int index, String now) {
                syncImageCursor(now);
            }

            @Override
            public void onClose(int index, String now) {
                syncImageCursor(now);
                hideVideoPlayer();
            }

            @Override
            public void onOpenWithOther(String now) {
                hideVideoPlayer();
                openWithApp(now);
            }
        });
        setMsg(videos.length > 1
                ? "동영상 " + videos.length + "편 — 한 번 탭 = 제어 바 · [◀ 이전]/[다음 ▶] · 왼쪽 절반 위아래 = 소리 · 오른쪽 절반 위아래 = 밝기"
                : "동영상 — 한 번 탭 = 제어 바 · -10초/+10초 · 왼쪽 절반 위아래 = 소리 · 오른쪽 절반 위아래 = 밝기 · [✕] 로 닫기");
    }

    /** 떠 있는 동영상 플레이어를 정리한다 (닫기는 플레이어가 먼저 한다). */
    private void hideVideoPlayer() {
        final VideoPlayer v = videoPlayer;
        if (v == null) return;
        videoPlayer = null;
        if (root == null) {
            v.close();
            return;
        }
        root.post(new Runnable() {
            public void run() {
                v.close();
            }
        });
    }

    /** 다른 앱의 ACTION_VIEW 로 연다. 그 형식을 다루는 앱이 없으면 내장 보기로 돌아온다. */
    private void openWithApp(String path) {
        File f = new File(path);
        if (!f.exists() || f.isDirectory()) {
            setMsg("파일이 없습니다: " + path);
            return;
        }
        if (!OpenRule.underAllowedRoot(path)) {
            setMsg("앱에 넘길 수 없는 위치입니다 — 내장 보기(F3)로 엽니다");
            viewFile(path);
            return;
        }
        try {
            startActivity(FileOpen.viewIntent(path));
            setMsg("앱으로 여는 중 — " + OpenRule.mimeOf(path) + "  (F3 = 내장 보기)");
        } catch (ActivityNotFoundException e) {
            setMsg("이 형식(" + OpenRule.mimeOf(path) + ")을 여는 앱이 없습니다 — 내장 보기로 엽니다");
            viewFile(path);
        } catch (RuntimeException e) {
            setMsg("앱으로 열지 못해 내장 보기로 엽니다"
                    + (e.getMessage() == null ? "" : " (" + e.getMessage() + ")"));
            viewFile(path);
        }
    }

    // ────────────────────────────────────────────── APK 설치 (v1.0.5)

    /** .apk — '출처를 알 수 없는 앱 설치' 를 확인하고 안드로이드 패키지 설치기로 넘긴다. */
    private void installApk(final String path) {
        File f = new File(path);
        if (!f.exists() || f.isDirectory()) {
            setMsg("파일이 없습니다: " + path);
            return;
        }
        if (!OpenRule.underAllowedRoot(path)) {
            setMsg("앱에 넘길 수 없는 위치입니다 — F3 보기로 엽니다");
            viewFile(path);
            return;
        }
        if (!FileOpen.unknownSourcesAllowed(this)) {
            pendingInstall = path;
            setMsg("APK 설치 — 설정에서 '출처를 알 수 없는 앱 설치'를 켜 주세요");
            dialog = DosDialog.show(this, dialogHost(), "APK 설치 — 먼저 허용",
                    new String[]{
                            "이 기기에서는 MDIR 에게 '출처를 알 수 없는 앱 설치'를 허용해야 합니다.",
                            "설정에서 MDIR 스위치를 켜고 뒤로 오면 설치를 바로 이어 갑니다.",
                            "설치 파일: " + FileOpen.nameOf(path),
                            "용량: " + Dos.size(f.length()),
                    },
                    null, new String[]{"설정 열기", "취소"}, new DosDialog.OnResult() {
                        @Override
                        public void onChoose(int index, String input) {
                            dialog = null;
                            hangul.reset();
                            if (index != 0) {
                                pendingInstall = null;
                                awaitingInstallReturn = false;
                                setMsg("설치를 취소했습니다");
                                return;
                            }
                            awaitingInstallReturn = FileOpen.openUnknownSourcesSettings(
                                    MainActivity.this);
                            if (!awaitingInstallReturn) {
                                pendingInstall = null;
                                setMsg("설정 화면을 열 수 없습니다 — 설정 > 앱 > MDIR > 출처를 알 수 없는 앱 설치");
                            }
                        }
                    });
            return;
        }
        startInstall(path);
    }

    /** 패키지 설치기(ACTION_VIEW + application/vnd.android.package-archive)로 넘긴다. */
    private void startInstall(String path) {
        if (!new File(path).isFile()) {
            setMsg("설치 파일이 없습니다: " + path);
            return;
        }
        try {
            startActivity(FileOpen.installIntent(path));
            setMsg("패키지 설치기로 넘겼습니다 — " + FileOpen.nameOf(path));
        } catch (ActivityNotFoundException e) {
            setMsg("패키지 설치기를 찾지 못했습니다 — F3 보기로 파일을 확인하세요");
        } catch (RuntimeException e) {
            setMsg("설치기를 열지 못했습니다: " + e.getMessage());
        }
    }

    /**
     * 설정에서 돌아왔을 때 — 허용이 켜졌으면 멈춰 둔 설치를 이어 간다.
     * 아직 꺼져 있으면 그 자리에서 멈춘다(나중에 다른 일로 허용해도 옛 설치가 갑자기 뜨지 않게).
     */
    private void retryPendingInstall() {
        if (pendingInstall == null || !awaitingInstallReturn) return;
        awaitingInstallReturn = false;
        if (!FileOpen.unknownSourcesAllowed(this)) {
            pendingInstall = null;
            setMsg("'출처를 알 수 없는 앱 설치'가 꺼져 있어 설치를 멈췄습니다 — 다시 누르면 안내합니다");
            return;
        }
        String p = pendingInstall;
        pendingInstall = null;
        startInstall(p);
    }

    // ────────────────────────────────────── 버전·업데이트 확인 (v1.0.32)

    /**
     * v1.0.32 — 제목줄 오른쪽 [업데이트]. GitHub 최신 릴리스(`releases/latest`)를 백그라운드에서
     * 물어 지금 버전({@link #VERSION_NAME})과 숫자로 견준다(Semantic Version).
     *
     *   · 최신 이하    → "최신 버전입니다 (v1.0.32)" 안내 창
     *   · 더 높은 버전 → 새 버전명·변경 요약 일부 + [설치] / [취소]
     *   · 연결 실패    → 크래시 없이 안내 창(직접 받을 주소까지)
     *
     * 실제 접속은 {@link AppUpdate} 가 정한 주소·타임아웃(8초)을 쓰고, 읽기·견주기는 AppUpdate 가 한다.
     */
    private void checkUpdate() {
        if (updateBusy) {
            setMsg("업데이트 확인 중입니다…");
            return;
        }
        updateBusy = true;
        if (updateKey != null) updateKey.setText("[확인 중]");
        setMsg("업데이트 확인 중 — GitHub " + AppUpdate.PAGE);
        new Thread(new Runnable() {
            public void run() {
                String json = null;
                String err = null;
                HttpURLConnection conn = null;
                InputStream in = null;
                try {
                    conn = (HttpURLConnection) new URL(AppUpdate.API).openConnection();
                    conn.setConnectTimeout(AppUpdate.TIMEOUT_MS);
                    conn.setReadTimeout(AppUpdate.TIMEOUT_MS);
                    conn.setRequestMethod("GET");
                    conn.setRequestProperty("Accept", "application/vnd.github+json");
                    conn.setRequestProperty("User-Agent", "Mdir-Android");
                    int code = conn.getResponseCode();
                    if (code == 200) {
                        in = conn.getInputStream();
                        json = readText(in);
                    } else if (code == 404) {
                        err = "아직 공개된 릴리스가 없습니다";
                    } else {
                        err = "GitHub 응답 " + code;
                    }
                } catch (IOException e) {
                    err = "인터넷에 연결하지 못했습니다";
                } catch (RuntimeException e) {
                    err = "인터넷에 연결하지 못했습니다";
                } finally {
                    if (in != null) {
                        try {
                            in.close();
                        } catch (IOException ignored) {
                        }
                    }
                    if (conn != null) conn.disconnect();
                }
                final String body = json;
                final String fail = err;
                runOnUiThread(new Runnable() {
                    public void run() {
                        updateBusy = false;
                        if (updateKey != null) updateKey.setText("[업데이트]");
                        AppUpdate.Release rel = AppUpdate.parse(body);
                        if (rel == null) {
                            String why = fail != null ? fail : "릴리스 정보를 읽지 못했습니다";
                            setMsg("업데이트 확인 실패 — " + why);
                            updateProblemDialog("업데이트 확인 실패", why);
                            return;
                        }
                        if (!AppUpdate.isNewer(rel.tag, VERSION_NAME)) {
                            setMsg("최신 버전입니다 (" + VERSION_NAME + ")");
                            dialog = DosDialog.show(MainActivity.this, dialogHost(), "업데이트 확인",
                                    new String[]{
                                            "지금 버전: " + VERSION_NAME,
                                            "GitHub 최신 버전: " + rel.tagV(),
                                            "새 버전이 없습니다.",
                                    }, null, new String[]{"확인"}, new DosDialog.OnResult() {
                                        @Override
                                        public void onChoose(int index, String input) {
                                            dialog = null;
                                        }
                                    });
                            return;
                        }
                        askUpdate(rel);
                    }
                });
            }
        }, "mdir-update-check").start();
    }

    /** 새 버전이 있을 때 — 버전명과 변경 요약 일부를 보여 주고 [설치] / [취소] 를 고르게 한다. */
    private void askUpdate(final AppUpdate.Release rel) {
        setMsg("새 버전이 있습니다 — " + rel.tagV() + " (지금 " + VERSION_NAME + ")");
        String[] notes = AppUpdate.noteLines(rel.notes, 4, 44);
        ArrayList<String> lines = new ArrayList<String>();
        lines.add("지금 버전: " + VERSION_NAME);
        lines.add("새 버전: " + rel.tagV() + (rel.name.isEmpty() ? "" : " — " + rel.name));
        if (notes.length > 0) {
            lines.add("");
            for (String n : notes) lines.add("· " + n);
        }
        lines.add("");
        lines.add(rel.apkUrl == null
                ? "이 릴리스에 APK 파일이 없습니다. 직접 받아 주세요:"
                : "지금 내려받아 설치기를 열까요?");
        if (rel.apkUrl == null) lines.add(AppUpdate.PAGE);
        String[] buttons = rel.apkUrl == null ? new String[]{"확인"} : new String[]{"설치", "취소"};
        dialog = DosDialog.show(this, dialogHost(), "업데이트 — " + rel.tagV(),
                lines.toArray(new String[0]), null, buttons, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        if (rel.apkUrl == null) {
                            setMsg("릴리스에 APK 파일이 없습니다 — " + AppUpdate.PAGE);
                            return;
                        }
                        if (index == 0) downloadUpdate(rel);
                        else setMsg("업데이트를 취소했습니다 (지금 " + VERSION_NAME + ")");
                    }
                });
    }

    /**
     * [설치] — `.apk` 를 앱 **캐시 폴더**(`/data/user/0/com.hsh.mdir/cache/update/`)에 내려받는다.
     * 이 자리는 {@link MdirProvider} 가 내줄 수 있는 곳(`OpenRule.underAllowedRoot`)이라,
     * 받은 뒤에는 목록에서 `.apk` 를 누를 때와 같은 {@link #installApk} 길로 그대로 넘긴다
     * (출처를 알 수 없는 앱 설치 확인·설치기 실행 포함).
     */
    private void downloadUpdate(final AppUpdate.Release rel) {
        if (rel.apkUrl == null) {
            setMsg("릴리스에 APK 파일이 없습니다 — " + AppUpdate.PAGE);
            return;
        }
        final File dir = new File(getCacheDir(), "update");
        if (!dir.isDirectory() && !dir.mkdirs()) {
            setMsg("업데이트를 둘 폴더를 만들지 못했습니다");
            return;
        }
        File[] old = dir.listFiles();
        if (old != null) {
            for (File f : old) {
                if (f != null && f.isFile()) f.delete();     // 예전에 받아 둔 설치 파일은 지운다
            }
        }
        final File out = new File(dir, AppUpdate.fileName(rel.apkUrl));
        setMsg("업데이트 내려받는 중…  " + rel.tagV());
        new Thread(new Runnable() {
            public void run() {
                String err = null;
                HttpURLConnection conn = null;
                InputStream in = null;
                FileOutputStream fos = null;
                try {
                    conn = (HttpURLConnection) new URL(rel.apkUrl).openConnection();
                    conn.setConnectTimeout(AppUpdate.TIMEOUT_MS);
                    conn.setReadTimeout(AppUpdate.TIMEOUT_MS);
                    conn.setInstanceFollowRedirects(true);
                    conn.setRequestProperty("Accept", "application/octet-stream");
                    conn.setRequestProperty("User-Agent", "Mdir-Android");
                    int code = conn.getResponseCode();
                    if (code != 200) throw new IOException("GitHub 응답 " + code);
                    long total = conn.getContentLength();          // -1 이면 크기를 모른다
                    in = new BufferedInputStream(conn.getInputStream(), 16384);
                    fos = new FileOutputStream(out);
                    byte[] buf = new byte[16384];
                    long done = 0;
                    int shown = -1;
                    int n;
                    while ((n = in.read(buf)) > 0) {
                        fos.write(buf, 0, n);
                        done += n;
                        int pct = total > 0 ? (int) (done * 100L / total) : -1;
                        if (pct >= 0 && pct >= shown + 10) {
                            shown = pct;
                            showDownloadProgress(pct, done);
                        }
                    }
                    fos.flush();
                } catch (IOException e) {
                    err = e.getMessage() == null ? "내려받기 실패" : "내려받기 실패 — " + e.getMessage();
                } catch (RuntimeException e) {
                    err = "내려받기 실패";
                } finally {
                    if (fos != null) {
                        try {
                            fos.close();
                        } catch (IOException ignored) {
                        }
                    }
                    if (in != null) {
                        try {
                            in.close();
                        } catch (IOException ignored) {
                        }
                    }
                    if (conn != null) conn.disconnect();
                }
                final String fail = err;
                final long size = out.length();
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (fail != null || size <= 0) {
                            out.delete();
                            String why = fail != null ? fail : "내려받은 파일이 비었습니다";
                            setMsg(why + " — 직접 받기: " + AppUpdate.PAGE);
                            updateProblemDialog("업데이트 내려받기 실패", why);
                            return;
                        }
                        setMsg("내려받았습니다 (" + Dos.size(size) + ") — 설치기를 엽니다");
                        installApk(out.getAbsolutePath());
                    }
                });
            }
        }, "mdir-update-download").start();
    }

    /** 내려받는 동안 상태줄에 백분율을 적는다(화면 스레드). */
    private void showDownloadProgress(final int pct, final long done) {
        runOnUiThread(new Runnable() {
            public void run() {
                setMsg("업데이트 내려받는 중… " + pct + "%  (" + Dos.size(done) + ")");
            }
        });
    }

    /** 실패 안내 창 — 원인과 직접 받을 주소를 함께 보여 준다(크래시 대신). */
    private void updateProblemDialog(String title, String why) {
        dialog = DosDialog.show(this, dialogHost(), title,
                new String[]{
                        why,
                        "인터넷 연결을 확인한 뒤 [업데이트]를 다시 눌러 주세요.",
                        "직접 받기: " + AppUpdate.PAGE,
                }, null, new String[]{"확인"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                    }
                });
    }

    /** 응답 본문(UTF-8)을 문자열로 — 릴리스 JSON 은 작다(4MB 를 넘으면 오류). */
    private static String readText(InputStream in) throws IOException {
        ByteArrayOutputStream bo = new ByteArrayOutputStream();
        byte[] buf = new byte[8192];
        int n;
        while ((n = in.read(buf)) > 0) {
            if (bo.size() + n > 4 * 1024 * 1024) throw new IOException("응답이 너무 큽니다");
            bo.write(buf, 0, n);
        }
        return bo.toString("UTF-8");
    }

    // ────────────────────────────────────────────── [최근 파일]

    private void doRecent() {
        if (cur().safMode()) {
            setMsg("외장 폴더 접근(SAF) 모드에서는 [최근 파일]을 쓸 수 없습니다 — [내장]으로 돌아가세요");
            return;
        }
        final int idx = active;
        // v1.0.24 — 저장소를 통째로 훑지 않고 MediaStore.Files 에 바로 물어본다(로딩 창 없음).
        //  MediaStore 를 못 읽거나 걸러 낸 것이 없으면 예전처럼 Rust 폴더 스캔으로 폴백한다.
        new Thread(new Runnable() {
            public void run() {
                ArrayList<Panel.Row> rows = null;
                try {
                    rows = mediaStoreRecent(60);
                } catch (RuntimeException e) {
                    rows = null;
                }
                final ArrayList<Panel.Row> got = rows;
                final String json = (got == null || got.isEmpty())
                        ? MdirCore.recentFiles(ROOT_PATH, 60)          // 폴백 (뒤쪽 실에서 — 화면은 안 멈춘다)
                        : null;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (got != null && !got.isEmpty()) {
                            applyRecentRows(idx, got,
                                    "[최근 파일] " + got.size() + "개 — 최근에 고친 순 (MediaStore)");
                        } else {
                            applyRecent(idx, json);
                        }
                    }
                });
            }
        }).start();
    }

    /**
     * [최근 파일] — 안드로이드 `MediaStore.Files` 에서 수정 시각 내림차순으로 `want` 개.
     *
     * v1.0.24 — `MdirCore.recentFiles` 가 저장소를 재귀 스캔하는 동안 도스 로딩 창이 몇 초 떴다.
     * MediaStore 는 이미 기기 전체 파일의 색인이라 누르는 즉시 답이 온다.
     *   · URI: `MediaStore.Files.getContentUri("external")` (사진·음악·영상·문서·APK 모두)
     *   · 컬럼: `_data`·`_display_name`·`_size`·`date_modified`, 정렬 `date_modified DESC`
     *   · 숨김 폴더·`Android/data`·`Android/obb`·`LOST.DIR` 은 건너뛴다(Rust `recent.rs` 와 같다)
     *   · 실존하는 파일만 넣고 `want` 개에서 끊는다 — 못 읽으면 null(폴더 스캔 폴백 신호)
     */
    private ArrayList<Panel.Row> mediaStoreRecent(int want) {
        final Uri uri = MediaStore.Files.getContentUri("external");
        final String[] proj = {
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
        };
        final String sort = MediaStore.MediaColumns.DATE_MODIFIED + " DESC";
        ArrayList<MediaStoreQuery.Entry> entries = new ArrayList<MediaStoreQuery.Entry>();
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, proj, null, null, sort);
            if (c == null) return null;
            int pathCol = c.getColumnIndex(MediaStore.MediaColumns.DATA);
            int nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
            int sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
            int timeCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED);
            if (pathCol < 0) return null;
            // 걸러지는 것(숨김·Android·없는 파일)을 감안해 넉넉히 받는다.
            final int scanMax = want * 10;
            while (c.moveToNext()) {
                if (entries.size() >= scanMax) break;
                if (c.isNull(pathCol)) continue;
                String path = c.getString(pathCol);
                if (path == null || path.isEmpty()) continue;
                if (!MediaStoreQuery.recentAllowed(path)) continue;
                String name = nameCol < 0 || c.isNull(nameCol) ? null : c.getString(nameCol);
                long size = sizeCol < 0 || c.isNull(sizeCol) ? 0 : c.getLong(sizeCol);
                long mtime = timeCol < 0 || c.isNull(timeCol) ? 0 : c.getLong(timeCol);
                entries.add(new MediaStoreQuery.Entry(path, name, size, mtime));
            }
        } catch (SecurityException e) {
            return null;                                    // 미디어 접근 권한 없음 → Rust 폴백
        } catch (RuntimeException e) {
            return null;                                    // 커서·URI 오류 → Rust 폴백
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (RuntimeException ignored) {
                }
            }
        }
        ArrayList<MediaStoreQuery.Entry> alive = new ArrayList<MediaStoreQuery.Entry>();
        for (int i = 0; i < entries.size() && alive.size() < want; i++) {
            MediaStoreQuery.Entry e = entries.get(i);
            try {
                if (new File(e.path).isFile()) alive.add(e);
            } catch (RuntimeException ignored) {
            }
        }
        if (alive.isEmpty()) return null;                   // MediaStore 가 비었거나 경로를 못 읽음
        ArrayList<Panel.Row> rows = new ArrayList<Panel.Row>(alive.size());
        for (MediaStoreQuery.Entry e : alive) {
            Panel.Row r = new Panel.Row();
            r.fullPath = e.path;
            r.name = e.name;
            r.isDir = false;
            r.size = e.size;
            r.mtime = e.mtime;
            r.ext = e.ext();
            r.fromRoot = ROOT_PATH;
            rows.add(r);
        }
        return rows;
    }

    /** 행 목록을 [최근 파일]·[최근폴더] 패널로 — MediaStore 결과와 Rust 폴백이 함께 쓴다. */
    private void applyRecentRows(int idx, ArrayList<Panel.Row> rows, String msg) {
        applyRecentRows(idx, rows, false, msg);
    }

    /**
     * 행 목록을 `[최근 파일]`(`folders == false`)·`[최근폴더]`(`folders == true`) 패널로 담는다.
     * 둘 다 `recentMode` 를 켜서 [..]·Esc 로 닫고, 누를 때만 다시 훑는다.
     */
    private void applyRecentRows(int idx, ArrayList<Panel.Row> rows, boolean folders, String msg) {
        Panel p = panels[idx];
        p.rows.clear();
        p.marks.clear();
        p.searchMode = false;
        p.searchPattern = "";
        p.mediaKind = MediaScan.NONE;
        p.mediaFolders = false;
        p.recentMode = true;
        p.recentFolders = folders;
        p.clearVoice();
        p.rows.addAll(rows);
        p.cursor = 0;
        p.top = 0;
        if (views[idx] != null) {
            views[idx].setPanel(p, idx == active);
            views[idx].ensureCursorVisible();
        }
        setMsg(msg);
        updateInfo();
    }

    /** Rust 폴더 스캔 폴백(`MdirCore.recentFiles`)의 JSON을 패널로 — {@link #applyRecentRows} 에 넘긴다. */
    private void applyRecent(int idx, String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) {
                setMsg("최근 파일을 읽지 못했습니다: " + o.optString("err"));
                return;
            }
            JSONArray arr = o.optJSONArray("items");
            int n = arr == null ? 0 : arr.length();
            ArrayList<Panel.Row> rows = new ArrayList<Panel.Row>(n);
            for (int k = 0; k < n; k++) {
                JSONObject e = arr.getJSONObject(k);
                Panel.Row r = new Panel.Row();
                r.fullPath = e.optString("p");
                r.name = e.optString("n");
                r.isDir = e.optBoolean("d", false);
                r.size = e.optLong("s", 0);
                r.mtime = e.optLong("t", 0);
                r.ext = e.optString("x", "");
                r.fromRoot = ROOT_PATH;
                rows.add(r);
            }
            applyRecentRows(idx, rows, "[최근 파일] " + n + "개 — 최근에 고친 순 (F3 보기 · F5/F6 반대편으로"
                    + (o.optBoolean("truncated", false) ? " · 훑는 도중 멈춤)" : ")"));
        } catch (Exception e) {
            setMsg("최근 파일 목록을 읽지 못했습니다: " + e.getMessage());
        }
    }

    // ────────────────────────────────────────────── [최근폴더] (v1.0.26)

    /**
     * `[최근폴더]` — **파일이 추가·수정된 최신 폴더 순**으로 보여 준다.
     *
     * [최근 파일] 과 같은 `MediaStore.Files` 조회를 뒤쪽 실에서 하고, 받은 항목을 부모 폴더별로
     * 모아(`MediaStoreQuery.recentFolderRows`) 폴더 안 가장 최신 파일 시각을 그 폴더의 시각으로 삼는다.
     * 폴더 행은 `isDir = true` 라 탭·Enter 로 그 폴더에 들어간다 — [사진폴더] 와 같은 조작·표시다.
     * MediaStore 를 못 읽거나 걸러 낸 것이 없으면 [최근 파일] 처럼 Rust 쪽 폴백으로 모은다.
     */
    private void doRecentFolders() {
        if (cur().safMode()) {
            setMsg("외장 폴더 접근(SAF) 모드에서는 [최근폴더]를 쓸 수 없습니다 — [내장]으로 돌아가세요");
            return;
        }
        final int idx = active;
        // v1.0.26 — 로딩 창 없이 뒤쪽 실에서 센다. 파일마다 디스크를 확인하지 않으므로(MediaStore 색인만 읽음)
        //  수만 건이어도 누르는 즉시 답이 온다.
        new Thread(new Runnable() {
            public void run() {
                ArrayList<Panel.Row> rows = null;
                try {
                    rows = mediaStoreRecentFolders();
                } catch (RuntimeException e) {
                    rows = null;
                }
                final ArrayList<Panel.Row> got = rows;
                final String json = (got == null || got.isEmpty())
                        ? MdirCore.recentFiles(ROOT_PATH, 1000)        // 폴백 (뒤쪽 실 — 화면은 안 멈춘다)
                        : null;
                runOnUiThread(new Runnable() {
                    public void run() {
                        if (got != null && !got.isEmpty()) {
                            applyRecentRows(idx, got, true,
                                    "[최근폴더] " + got.size() + "개 — 파일이 최근에 바뀐 순 (MediaStore)");
                        } else {
                            applyRecentFoldersFallback(idx, json);
                        }
                    }
                });
            }
        }).start();
    }

    /**
     * `[최근폴더]` — 안드로이드 `MediaStore.Files` 를 수정 시각 내림차순으로 읽어 폴더별로 모은다.
     *
     *   · URI: `MediaStore.Files.getContentUri("external")` (사진·음악·영상·문서·APK 모두)
     *   · `selection`: `_size > 0` — 0바이트·미완성 파일을 SQLite 단계에서 거른다(v1.0.26)
     *   · 숨김 폴더·`Android/data`·`Android/obb`·`LOST.DIR` 은 [최근 파일] 과 같은 규칙으로 건너뛴다
     *   · 파일마다 `File.isFile()` 로 디스크를 확인하지 않는다 — 이 조회의 병목이 그것이었다
     *   · 못 읽거나 폴더가 하나도 안 남으면 null(폴더 스캔 폴백 신호)
     */
    private ArrayList<Panel.Row> mediaStoreRecentFolders() {
        final Uri uri = MediaStore.Files.getContentUri("external");
        final String[] proj = {
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
        };
        final String sel = MediaStore.MediaColumns.SIZE + " > 0";
        final String sort = MediaStore.MediaColumns.DATE_MODIFIED + " DESC";
        ArrayList<MediaStoreQuery.Entry> entries = new ArrayList<MediaStoreQuery.Entry>();
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, proj, sel, null, sort);
            if (c == null) return null;
            int pathCol = c.getColumnIndex(MediaStore.MediaColumns.DATA);
            int nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
            int sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
            int timeCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED);
            if (pathCol < 0) return null;
            // 정렬이 최신순이라 한도에서 끊어도 최근 것부터 남는다.
            while (c.moveToNext()) {
                if (entries.size() >= MediaStoreQuery.MAX_FILES) break;
                if (c.isNull(pathCol)) continue;
                String path = c.getString(pathCol);
                if (path == null || path.isEmpty()) continue;
                if (!MediaStoreQuery.recentAllowed(path)) continue;
                String name = nameCol < 0 || c.isNull(nameCol) ? null : c.getString(nameCol);
                long size = sizeCol < 0 || c.isNull(sizeCol) ? 0 : c.getLong(sizeCol);
                long mtime = timeCol < 0 || c.isNull(timeCol) ? 0 : c.getLong(timeCol);
                entries.add(new MediaStoreQuery.Entry(path, name, size, mtime));
            }
        } catch (SecurityException e) {
            return null;                                    // 미디어 접근 권한 없음 → Rust 폴백
        } catch (RuntimeException e) {
            return null;                                    // 커서·URI 오류 → Rust 폴백
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (RuntimeException ignored) {
                }
            }
        }
        if (entries.isEmpty()) return null;
        ArrayList<MediaStoreQuery.Folder> folders = MediaStoreQuery.recentFolderRows(entries, ROOT_PATH);
        if (folders.isEmpty()) return null;
        return folderRowsOf(folders);
    }

    /** 모은 폴더 목록을 패널 행으로 — [사진폴더] 와 같은 모양(isDir·mtime = 폴더 안 가장 최신 파일). */
    private ArrayList<Panel.Row> folderRowsOf(List<MediaStoreQuery.Folder> folders) {
        ArrayList<Panel.Row> rows = new ArrayList<Panel.Row>(folders.size());
        for (MediaStoreQuery.Folder f : folders) {
            Panel.Row r = new Panel.Row();
            r.fullPath = f.path;
            r.name = f.name;
            r.isDir = true;
            r.size = 0;
            r.mtime = f.mtime;
            r.ext = "";
            r.fromRoot = ROOT_PATH;
            rows.add(r);
        }
        return rows;
    }

    /**
     * `[최근폴더]` 폴백 — Rust `recentFiles` 가 돌려준 최근 파일들을 같은 방식으로 폴더별로 모은다.
     * (MediaStore 를 못 읽는 기기에서도 [최근폴더] 가 빈 화면이 되지 않게)
     */
    private void applyRecentFoldersFallback(int idx, String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) {
                setMsg("최근 폴더를 읽지 못했습니다: " + o.optString("err"));
                return;
            }
            JSONArray arr = o.optJSONArray("items");
            int n = arr == null ? 0 : arr.length();
            ArrayList<MediaStoreQuery.Entry> entries = new ArrayList<MediaStoreQuery.Entry>(n);
            for (int k = 0; k < n; k++) {
                JSONObject e = arr.getJSONObject(k);
                entries.add(new MediaStoreQuery.Entry(
                        e.optString("p"), e.optString("n"), e.optLong("s", 0), e.optLong("t", 0)));
            }
            ArrayList<Panel.Row> rows = folderRowsOf(MediaStoreQuery.recentFolderRows(entries, ROOT_PATH));
            applyRecentRows(idx, rows, true,
                    "[최근폴더] " + rows.size() + "개 — 파일이 최근에 바뀐 순 (폴더 스캔)");
        } catch (Exception e) {
            setMsg("최근 폴더 목록을 읽지 못했습니다: " + e.getMessage());
        }
    }

    // ────────────────────────────────────────────── 미디어 파일·폴더 목록 (v1.0.12 → v1.0.13 MediaStore)

    /** MediaStore 조회 결과 — 패널에 담을 행과, 100,000개에서 끊겼는지 (v1.0.24). */
    private static final class MediaRows {
        final ArrayList<Panel.Row> rows = new ArrayList<Panel.Row>();
        boolean truncated;
    }

    /**
     * [사진파일]·[사진폴더]·[음악파일]·[음악폴더]·[영상파일]·[영상폴더].
     *
     * v1.0.13 — 저장소를 통째로 훑는 대신 안드로이드 `MediaStore` 에 물어본다(뒤쪽 실).
     * 사진은 `Images`, 음악은 `Audio`, 영상은 `Video` 컬렉션에서 `_data`(경로)·`_display_name`(이름)·
     * `_size`·`date_modified` 를 `date_modified DESC` 로 받아, 실존하는 파일만 최신순으로 담는다.
     * [사진폴더] 는 그 결과를 부모 폴더별로 모아(파일 수·가장 최신 시각) 최신 파일이 든 폴더부터 보여 준다.
     * MediaStore 를 못 읽으면(SecurityException·커서 없음·0건) 예전처럼 순수 Rust
     * `MdirCore.mediaFiles`·`mediaFolders` 로 폴백한다.
     *
     * v1.0.26 — 느렸던 곳을 고쳤다. 예전에는 받은 레코드(3만~10만 건)마다 `new File(p).isFile()` 로
     * 디스크를 확인해서, FUSE·Scoped Storage 기기에서 몇 초~십수 초가 걸렸다.
     *   · `selection` 에 `_size > 0` 을 넣어 0바이트·미완성 파일을 SQLite 단계에서 거른다
     *   · 파일마다의 `File.isFile()` 을 없앤다 — MediaStore 색인 자체가 실존 목록이다
     *   · [사진폴더] 만 다 모은 폴더(보통 수십~수백, 최대 `MAX_FOLDERS`)에 `File.isDirectory()` 로
     *     한 번씩 확인한다 — 지워진 폴더가 남지 않게 하는 값싼 안전장치
     */
    private void doMedia(final int kind, final boolean folders) {
        if (!MediaScan.isKind(kind)) return;
        if (cur().safMode()) {
            setMsg("외장 폴더 접근(SAF) 모드에서는 미디어 목록을 쓸 수 없습니다 — [내장]으로 돌아가세요");
            return;
        }
        final int idx = active;
        final String label = MediaScan.label(kind);
        final DosDialog busy = DosDialog.show(this, dialogHost(), MediaScan.title(kind, folders),
                new String[]{
                        "MediaStore 에서 " + label + (folders ? " 파일이 든 폴더" : " 파일") + "을 찾는 중...",
                        ROOT_PATH,
                        "안드로이드 미디어 목록에서 최신순으로 읽습니다.",
                }, null, null, null);
        new Thread(new Runnable() {
            public void run() {
                MediaRows ms;
                try {
                    ms = mediaStoreRows(kind, folders);
                } catch (RuntimeException e) {
                    ms = null;                                  // 뜻밖의 오류 → Rust 폴백
                }
                final MediaRows got = ms;
                final String json = got != null ? null
                        : (folders
                            ? MdirCore.mediaFolders(ROOT_PATH, kind, MediaScan.MAX_FOLDERS, false)
                            : MdirCore.mediaFiles(ROOT_PATH, kind, MediaScan.MAX_FILES, false));
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy.dismiss();
                        if (got != null) {
                            applyMediaRows(idx, kind, folders, got.rows, got.truncated);
                        } else {
                            applyMedia(idx, kind, folders, json);
                        }
                    }
                });
            }
        }).start();
    }

    /**
     * MediaStore 에서 고른 종류의 파일을 읽어 패널 행으로 만든다 — 못 읽으면 null(폴백 신호).
     *
     * · URI: 사진 `Images` · 음악 `Audio` · 영상 `Video` 의 `EXTERNAL_CONTENT_URI`
     * · 컬럼: `_data`·`_display_name`·`_size`·`date_modified`, 정렬 `date_modified DESC`
     * · `_size > 0` 만 (v1.0.26) — 0바이트·미완성 파일은 목록에 넣지 않는다
     * · 파일마다 디스크를 확인하지 않는다 (v1.0.26 — 이것이 [사진폴더] 지연의 원인이었다)
     * · [사진폴더] 는 {@link MediaStoreQuery#folderRows} 가 부모 폴더별로 모은다
     */
    private MediaRows mediaStoreRows(int kind, boolean folders) {
        Uri uri;
        if (kind == MediaScan.PHOTO) {
            uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        } else if (kind == MediaScan.AUDIO) {
            uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        } else if (kind == MediaScan.VIDEO) {
            uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        } else {
            return null;
        }
        final String[] proj = {
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
        };
        final String sel = MediaStore.MediaColumns.SIZE + " > 0";   // v1.0.26 — 0바이트·미완성 제외
        final String sort = MediaStore.MediaColumns.DATE_MODIFIED + " DESC";
        ArrayList<MediaStoreQuery.Entry> entries = new ArrayList<MediaStoreQuery.Entry>();
        boolean more = false;                                // 100,000개를 넘겨 끊었는가 (v1.0.24)
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, proj, sel, null, sort);
            if (c == null) return null;
            int pathCol = c.getColumnIndex(MediaStore.MediaColumns.DATA);
            int nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
            int sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
            int timeCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED);
            if (pathCol < 0) return null;
            // 정렬이 최신순이라 100,000개에서 끊어도 최근 것부터 남는다.
            while (c.moveToNext()) {
                if (entries.size() >= MediaStoreQuery.MAX_FILES) {
                    more = true;
                    break;
                }
                if (c.isNull(pathCol)) continue;
                String path = c.getString(pathCol);
                if (path == null || path.isEmpty()) continue;
                String name = nameCol < 0 || c.isNull(nameCol) ? null : c.getString(nameCol);
                long size = sizeCol < 0 || c.isNull(sizeCol) ? 0 : c.getLong(sizeCol);
                long mtime = timeCol < 0 || c.isNull(timeCol) ? 0 : c.getLong(timeCol);
                entries.add(new MediaStoreQuery.Entry(path, name, size, mtime));
            }
        } catch (SecurityException e) {
            return null;                                    // 미디어 접근 권한 없음 → Rust 폴백
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (RuntimeException ignored) {
                }
            }
        }
        if (entries.isEmpty()) return null;                 // 읽을 게 없다 → Rust 폴백 (권한이 막힌 경우도 있다)

        MediaRows out = new MediaRows();
        out.truncated = more;
        if (folders) {
            // 모은 폴더만 실존 확인 — 파일마다 보던 것을 폴더 단위로 바꿔 값싸게 (v1.0.26)
            ArrayList<MediaStoreQuery.Folder> alive = new ArrayList<MediaStoreQuery.Folder>();
            for (MediaStoreQuery.Folder f : MediaStoreQuery.folderRows(entries, ROOT_PATH)) {
                try {
                    if (new File(f.path).isDirectory()) alive.add(f);
                } catch (RuntimeException ignored) {
                }
            }
            if (alive.isEmpty()) alive = MediaStoreQuery.folderRows(entries, ROOT_PATH);  // 경로 접근이 막힌 기기
            out.rows.addAll(folderRowsOf(alive));
        } else {
            for (MediaStoreQuery.Entry e : MediaStoreQuery.fileRows(entries)) {
                Panel.Row r = new Panel.Row();
                r.fullPath = e.path;
                r.name = e.name;
                r.isDir = false;
                r.size = e.size;
                r.mtime = e.mtime;
                r.ext = e.ext();
                r.fromRoot = ROOT_PATH;
                out.rows.add(r);
            }
        }
        return out;
    }

    /** MediaStore(또는 Rust 폴백) 결과를 패널에 담는다 — 다른 종류를 누르면 그 종류 목록으로 바뀐다. */
    private void applyMediaRows(int idx, int kind, boolean folders, List<Panel.Row> rows, boolean truncated) {
        Panel p = panels[idx];
        p.rows.clear();
        p.marks.clear();
        p.searchMode = false;
        p.searchPattern = "";
        p.recentMode = false;
        p.recentFolders = false;
        p.mediaKind = kind;
        p.mediaFolders = folders;
        p.clearVoice();
        p.rows.addAll(rows);
        p.cursor = 0;
        p.top = 0;
        if (views[idx] != null) {
            views[idx].setPanel(p, idx == active);
            views[idx].ensureCursorVisible();
        }
        setMsg(MediaScan.doneMessage(kind, folders, p.rows.size(), truncated)
                + " · 탭=열기, [..]·Esc=닫기");
        updateInfo();
    }

    /** Rust 폴백이 돌려준 JSON 을 같은 모양(행 목록)으로 바꿔 담는다. */
    private void applyMedia(int idx, int kind, boolean folders, String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) {
                setMsg(MediaScan.label(kind) + " 목록을 읽지 못했습니다: " + o.optString("err"));
                return;
            }
            ArrayList<Panel.Row> rows = new ArrayList<Panel.Row>();
            JSONArray arr = o.optJSONArray("items");
            int n = arr == null ? 0 : arr.length();
            for (int k = 0; k < n; k++) {
                JSONObject e = arr.getJSONObject(k);
                Panel.Row r = new Panel.Row();
                r.fullPath = e.optString("p");
                r.name = e.optString("n");
                r.isDir = e.optBoolean("d", folders);
                r.size = e.optLong("s", 0);
                r.mtime = e.optLong("t", 0);
                r.ext = e.optString("x", "");
                r.fromRoot = ROOT_PATH;
                rows.add(r);
            }
            applyMediaRows(idx, kind, folders, rows, o.optBoolean("truncated", false));
        } catch (Exception e) {
            setMsg(MediaScan.label(kind) + " 목록을 읽지 못했습니다: " + e.getMessage());
        }
    }

    // ────────────────────────────────────────────── [🎤] 말로 파일 찾기·실행 (v1.0.15)

    /**
     * [🎤] — 안드로이드 음성 인식(한국어)을 띄운다. 인식 앱이 없으면 곧바로 글 입력창으로.
     * 결과는 {@link #onActivityResult} 로 돌아와 `runBrain` 이 두뇌에 넘긴다.
     */
    private void startVoice() {
        Intent it = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        it.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        it.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "ko-KR");
        it.putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, "ko-KR");
        it.putExtra(RecognizerIntent.EXTRA_PROMPT, "말로 파일 찾기·실행");
        it.putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 3);
        try {
            startActivityForResult(it, REQ_VOICE);
            setMsg("[🎤] 듣는 중…  \"사진 파일만 검색해줘\" · \"동영상 재생해줘\" · \"2000년대 동영상 찾아줘\"");
        } catch (ActivityNotFoundException e) {
            setMsg("음성 인식 앱이 없습니다 — 글로 입력해 주세요");
            askBrainText();
        } catch (RuntimeException e) {
            setMsg("음성 인식을 열지 못했습니다: " + e.getMessage());
            askBrainText();
        }
    }

    /** 음성 인식이 없거나 아무 말도 못 들었을 때 — 같은 문장을 글로 받는다. */
    private void askBrainText() {
        dialog = DosDialog.show(this, dialogHost(), "[🎤] 말로 찾기·실행",
                new String[]{
                        "찾고 싶은 것을 한 문장으로 적어 주세요.",
                        "예: 사진 파일만 검색해줘 / 동영상 파일만 재생해줘 /",
                        "      2000년대 동영상 파일만 찾아줘 / 어제 받은 apk / 용량 큰 영상 /",
                        "      ㅁㄷㅇ 찾아줘 / 다운로드 열어줘 / 크기순 정렬 / 아이콘 보기",
                },
                "사진 파일만 검색해줘", new String[]{"실행", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        if (index != 0 || input == null || input.trim().isEmpty()) return;
                        setMsg("[🎤] \"" + input.trim() + "\"");
                        runBrain(input.trim());
                    }
                });
    }

    /**
     * 한 문장을 두뇌(`MdirCore.interpretBrain`)에 넘겨 무엇을 할지 정한다.
     *
     * · 폴더 이동·정렬·보기는 바로 한다(창을 띄우지 않는다)
     * · 사진·영상·음악 찾기는 `MediaStore` 로 먼저, 없으면 Rust 가 저장소를 훑는다
     * · 재생은 조건에 맞는 **가장 최근 파일 1개**를 바로 연다
     */
    private void runBrain(String text) {
        String json = null;
        try {
            json = MdirCore.interpretBrain(text, System.currentTimeMillis() / 1000L);
        } catch (RuntimeException e) {
            setMsg("두뇌를 부르지 못했습니다: " + e.getMessage());
            return;
        }
        BrainPlan plan = BrainPlan.parse(json);
        if (plan == null) {
            setMsg("[🎤] 판단을 읽지 못했습니다: " + json);
            return;
        }
        if (BrainPlan.OPEN_DIR.equals(plan.action)) {
            openBrainDir(plan);
            return;
        }
        if (BrainPlan.SORT.equals(plan.action)) {
            applyBrainSort(plan);
            return;
        }
        if (BrainPlan.VIEW.equals(plan.action)) {
            applyBrainView(plan);
            return;
        }
        if (!plan.isSearch()) {
            setMsg("[🎤] \"" + text + "\" — 알아듣지 못했습니다. \"사진 파일만\", \"동영상 재생해줘\", "
                    + "\"2000년대 동영상 찾아줘\" 처럼 말해 주세요");
            return;
        }
        runBrainSearch(plan);
    }

    /** 두뇌가 고른 조건으로 찾는다 — 뒤에서 훑고, 다 찾으면 화면에 담는다. */
    private void runBrainSearch(final BrainPlan plan) {
        final int idx = active;
        final DosDialog busy = DosDialog.show(this, dialogHost(), "[🎤] " + plan.describe(),
                new String[]{"찾는 중... (사진·영상·음악은 MediaStore, 나머지는 저장소를 직접 훑습니다)"}, null, null, null);
        new Thread(new Runnable() {
            public void run() {
                final ArrayList<Panel.Row> rows = findBrainRows(plan, 500);
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy.dismiss();
                        if (rows == null) {
                            setMsg("[🎤] " + plan.describe() + " — 조건에 맞는 파일을 찾지 못했습니다");
                            return;
                        }
                        if (BrainPlan.PLAY_LATEST.equals(plan.action)) {
                            playBrainRow(plan, rows);
                        } else {
                            applyBrainRows(idx, plan, rows, 500);
                        }
                    }
                });
            }
        }).start();
    }

    /**
     * 뒤쪽 실 — 사진·영상·음악은 `MediaStore` 로 먼저(빠르다), 0건·오류·이름 조건이면
     * 순수 Rust `MdirCore.brainSearch` 가 저장소를 직접 훑는다.
     */
    private ArrayList<Panel.Row> findBrainRows(BrainPlan plan, int max) {
        ArrayList<Panel.Row> rows = null;
        if (plan.mediaKind() && plan.keyword.isEmpty()) {
            rows = mediaStoreBrainRows(plan, max);
        }
        if (rows == null || rows.isEmpty()) {
            String json;
            try {
                json = MdirCore.brainSearch(ROOT_PATH, plan.kindCode(), plan.from, plan.to,
                        plan.sizeMin, plan.sizeMax, plan.keyword, max, showHidden);
            } catch (RuntimeException e) {
                return rows;
            }
            try {
                JSONObject o = new JSONObject(json);
                if (!o.optBoolean("ok", false)) return rows;
                ArrayList<Panel.Row> got = new ArrayList<>();
                JSONArray arr = o.optJSONArray("items");
                int n = arr == null ? 0 : arr.length();
                for (int k = 0; k < n; k++) {
                    JSONObject e = arr.getJSONObject(k);
                    Panel.Row r = new Panel.Row();
                    r.fullPath = e.optString("p");
                    r.name = e.optString("n");
                    r.isDir = false;
                    r.size = e.optLong("s", 0);
                    r.mtime = e.optLong("t", 0);
                    r.ext = e.optString("x", "");
                    r.fromRoot = ROOT_PATH;
                    got.add(r);
                }
                if (!got.isEmpty()) rows = got;
            } catch (Exception ignored) {
            }
        }
        if (rows == null) rows = new ArrayList<>();
        BrainPlan.sortRows(rows, plan.sort);
        return rows;
    }

    /** 사진·영상·음악을 MediaStore 에서 기간·크기 조건까지 걸러 읽는다 — 못 읽으면 null. */
    private ArrayList<Panel.Row> mediaStoreBrainRows(BrainPlan plan, int max) {
        Uri uri;
        if ("photo".equals(plan.kind)) {
            uri = MediaStore.Images.Media.EXTERNAL_CONTENT_URI;
        } else if ("video".equals(plan.kind)) {
            uri = MediaStore.Video.Media.EXTERNAL_CONTENT_URI;
        } else if ("audio".equals(plan.kind)) {
            uri = MediaStore.Audio.Media.EXTERNAL_CONTENT_URI;
        } else {
            return null;
        }
        final String[] proj = {
                MediaStore.MediaColumns.DATA,
                MediaStore.MediaColumns.DISPLAY_NAME,
                MediaStore.MediaColumns.SIZE,
                MediaStore.MediaColumns.DATE_MODIFIED,
        };
        StringBuilder sel = new StringBuilder();
        ArrayList<String> args = new ArrayList<>();
        if (plan.from > 0) {
            sel.append(MediaStore.MediaColumns.DATE_MODIFIED).append(" >= ?");
            args.add(String.valueOf(plan.from));
        }
        if (plan.to > 0) {
            if (sel.length() > 0) sel.append(" AND ");
            sel.append(MediaStore.MediaColumns.DATE_MODIFIED).append(" < ?");
            args.add(String.valueOf(plan.to));
        }
        if (plan.sizeMin > 0) {
            if (sel.length() > 0) sel.append(" AND ");
            sel.append(MediaStore.MediaColumns.SIZE).append(" >= ?");
            args.add(String.valueOf(plan.sizeMin));
        }
        if (plan.sizeMax > 0) {
            if (sel.length() > 0) sel.append(" AND ");
            sel.append(MediaStore.MediaColumns.SIZE).append(" <= ?");
            args.add(String.valueOf(plan.sizeMax));
        }
        final String[] selArgs = args.isEmpty() ? null : args.toArray(new String[0]);
        final String sort = MediaStore.MediaColumns.DATE_MODIFIED + " DESC";
        ArrayList<Panel.Row> out = new ArrayList<>();
        Cursor c = null;
        try {
            c = getContentResolver().query(uri, proj, selArgs == null ? null : sel.toString(),
                    selArgs, sort);
            if (c == null) return null;
            int pathCol = c.getColumnIndex(MediaStore.MediaColumns.DATA);
            int nameCol = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME);
            int sizeCol = c.getColumnIndex(MediaStore.MediaColumns.SIZE);
            int timeCol = c.getColumnIndex(MediaStore.MediaColumns.DATE_MODIFIED);
            if (pathCol < 0) return null;
            while (c.moveToNext()) {
                if (out.size() >= max) break;
                if (c.isNull(pathCol)) continue;
                String path = c.getString(pathCol);
                if (path == null || path.isEmpty()) continue;
                String name = nameCol < 0 || c.isNull(nameCol) ? nameOf(path) : c.getString(nameCol);
                Panel.Row r = new Panel.Row();
                r.fullPath = path;
                r.name = name;
                r.size = sizeCol < 0 || c.isNull(sizeCol) ? 0 : c.getLong(sizeCol);
                r.mtime = timeCol < 0 || c.isNull(timeCol) ? 0 : c.getLong(timeCol);
                r.ext = ExtLink.extOf(path);
                r.fromRoot = ROOT_PATH;
                out.add(r);
            }
        } catch (SecurityException e) {
            return null;                 // 미디어 접근 권한 없음 → Rust 폴백
        } catch (RuntimeException e) {
            return null;
        } finally {
            if (c != null) {
                try {
                    c.close();
                } catch (RuntimeException ignored) {
                }
            }
        }
        return out.isEmpty() ? null : out;
    }

    /** 찾은 결과를 패널에 담는다 — Esc·[..] 로 닫으면 원래 폴더로 돌아온다. */
    private void applyBrainRows(int idx, BrainPlan plan, ArrayList<Panel.Row> rows, int max) {
        Panel p = panels[idx];
        p.rows.clear();
        p.marks.clear();
        p.closeScan();
        p.searchMode = true;
        p.searchRoot = ROOT_PATH;
        p.searchPattern = plan.describe();
        p.voiceLabel = plan.describe();
        p.rows.addAll(rows);
        p.cursor = 0;
        p.top = 0;
        if (views[idx] != null) {
            views[idx].setPanel(p, idx == active);
            views[idx].ensureCursorVisible();
        }
        int n = p.rows.size();
        setMsg("[🎤] " + plan.describe() + " — " + n + "건"
                + (n >= max ? " (" + max + "건에서 끊음)" : "")
                + " · 한 번 더 탭=열기, Esc=닫기");
        updateInfo();
    }

    /** 재생 — 조건에 맞는 가장 최근 파일 하나를 바로 연다. */
    private void playBrainRow(BrainPlan plan, ArrayList<Panel.Row> rows) {
        if (rows.isEmpty()) {
            setMsg("[🎤] " + plan.describe() + " — 열 파일이 없습니다");
            return;
        }
        Panel.Row r = rows.get(0);
        setMsg("[🎤] " + plan.describe() + " — 최신 \"" + r.name + "\" 을(를) 엽니다");
        openFile(r.fullPath);
    }

    /** 폴더 이동 — "다운로드 열어줘"·"내장 메모리". */
    private void openBrainDir(BrainPlan plan) {
        String path = plan.dirPath(ROOT_PATH);
        if (path == null) {
            setMsg("[🎤] " + BrainPlan.dirLabel(plan.dir)
                    + " — 내장 메모리 안의 폴더만 말로 열 수 있습니다 ([외장] 단추로 외장을 여세요)");
            return;
        }
        if (!dirExists(path)) {
            setMsg("[🎤] " + path + " 폴더가 이 기기에 없습니다");
            return;
        }
        navigate(active, path);
        setMsg("[🎤] " + BrainPlan.dirLabel(plan.dir) + " — " + path);
    }

    /** 정렬 — "크기순 정렬". */
    private void applyBrainSort(BrainPlan plan) {
        if ("size_desc".equals(plan.sort) || "size_asc".equals(plan.sort)) {
            sortKey = MdirCore.SORT_SIZE;
            sortDesc = "size_desc".equals(plan.sort);
        } else if ("time_desc".equals(plan.sort) || "time_asc".equals(plan.sort)) {
            sortKey = MdirCore.SORT_TIME;
            sortDesc = "time_desc".equals(plan.sort);
        } else if ("ext_asc".equals(plan.sort)) {
            sortKey = MdirCore.SORT_EXT;
            sortDesc = false;
        } else {
            sortKey = MdirCore.SORT_NAME;
            sortDesc = false;
        }
        savePrefs();
        loadBoth();
        setMsg("[🎤] 정렬: " + sortName() + (sortDesc ? " \u25BC" : " \u25B2"));
    }

    /** 보기 — "아이콘 보기"·"간단 보기"·"자세히 보기". */
    private void applyBrainView(BrainPlan plan) {
        if ("icons".equals(plan.view)) {
            if (!iconView) setIconView(true);
            else setMsg("[🎤] 이미 아이콘 보기입니다");
            return;
        }
        if ("simple".equals(plan.view)) {
            if (!simpleView) toggleSimple();
            else setMsg("[🎤] 이미 간단 보기입니다");
            return;
        }
        if (iconView) setIconView(false);
        if (simpleView) toggleSimple();
        setMsg("[🎤] 자세히 보기 — 이름·크기·날짜");
    }

    // ────────────────────────────────────────────── [버튼 설정] (v1.0.12)

    /**
     * [버튼 설정] — 툴바 단추를 체크상자로 켜고 끄는 도스 창을 연다.
     * [저장] 을 누르면 `barhidden` 에 남기고 화면을 바로 다시 그린다(앱을 다시 켜도 유지).
     *
     * v1.0.20 — 창을 가운데 칸(stage)이 아니라 **전체 화면 겹침 판**(overlayHost)에 얹는다.
     * stage 에 얹으면 높이 82% 가 툴바·[파일 정보]·키보드에 위아래로 가려 잘린다.
     */
    private void setupButtons() {
        if (barSetup != null) barSetup.dismiss();
        barSetup = BarSetupDialog.show(this, overlayHost(), barHidden, new BarSetupDialog.OnSaved() {
            public void onSaved(java.util.LinkedHashSet<String> hidden) {
                barSetup = null;
                barHidden = hidden;
                savePrefs();
                buildUi();
                setMsg(BarPrefs.summary(barHidden));
            }
        });
    }

    // ────────────────────────────────────────────── [순서 변경] (v1.0.19)

    /**
     * [순서 변경] — 툴바 단추 차례와 구역 칸 수를 창에서 바꾼다.
     * 놓는 순간 `bar_order`·`bar_zone_counts` 에 저장하고 툴바를 바로 다시 그린다(다시 켜도 유지).
     *
     * v1.0.20 — 창을 stage 가 아니라 전체 화면 겹침 판(overlayHost)에 얹어 잘리거나
     * [파일 정보]에 가리지 않게 한다.
     * v1.0.21 — 세로 목록·[▲][▼] 대신 4열 버튼 격자 + 손가락 드래그 앤 드롭. 끄는 동안에는
     * 격자만 다시 그리고, 손을 **떼는 순간 한 번** 저장·툴바 갱신하며 상태줄에 알린다.
     * v1.0.22 — 구역(1열·접히는 부분·보기 줄) 사이를 자유롭게 넘나든다. 옮긴 칸 수를 함께 저장한다.
     */
    private void orderButtons() {
        if (barOrderDialog != null) barOrderDialog.dismiss();
        barOrderDialog = BarOrderDialog.show(this, overlayHost(), barOrder, barZoneCounts,
                new BarOrderDialog.OnOrder() {
                    public void onOrder(String[] order, int[] counts) {
                        barOrder = order;
                        barZoneCounts = counts;
                        savePrefs();
                        rebuildToolBar();
                        setMsg(BarPrefs.orderSummary(barOrder, barZoneCounts));
                    }
                });
    }

    /**
     * 툴바 상자만 제자리에 다시 그린다 — 화면 전체(buildUi)를 새로 그리면
     * 떠 있는 [순서 변경] 창까지 지워지므로, 같은 부모·같은 자리에 새 상자로 깔아 준다.
     */
    private void rebuildToolBar() {
        if (toolBarBox == null || !(toolBarBox.getParent() instanceof ViewGroup)) {
            buildUi();
            return;
        }
        ViewGroup parent = (ViewGroup) toolBarBox.getParent();
        int idx = parent.indexOfChild(toolBarBox);
        if (idx < 0) return;
        parent.removeViewAt(idx);
        toolBarBox = buildToolBar();
        parent.addView(toolBarBox, idx, lp(-1, -2, 0));
    }

    // ────────────────────────────────────────────── 베이지 키보드 입력

    /** 도킹 2줄·풀 6행 키보드가 보내는 글쇠 하나. */
    private void onPadKey(String token) {
        if (token == null) return;

        // 1) 창이 열려 있으면 그 창이 먼저 받는다 (이름 입력·검색어 입력).
        if (dialog != null && dialog.isShowing() && dialogKey(token)) {
            return;
        }

        // 2) 파일 관리 기능키.
        if ("TAB".equals(token)) {
            switchActive();
        } else if ("SPACE".equals(token)) {
            markAndDown();
        } else if ("PARENT".equals(token)) {
            goParent();
        } else if ("UP".equals(token)) {
            moveRow(-1);
            hangul.reset();
        } else if ("DOWN".equals(token)) {
            moveRow(1);
            hangul.reset();
        } else if ("LEFT".equals(token)) {
            if (simpleView) {
                moveColumn(-1);
            } else if (iconView) {
                moveTile(-1);
            } else {
                setActive(0);
                setMsg("패널 A 활성 — " + cur().path);
            }
        } else if ("RIGHT".equals(token)) {
            if (simpleView) {
                moveColumn(1);
            } else if (iconView) {
                moveTile(1);
            } else {
                setActive(1);
                setMsg("패널 B 활성 — " + cur().path);
            }
        } else if ("PGUP".equals(token)) {
            page(-1);
        } else if ("PGDN".equals(token)) {
            page(1);
        } else if ("ENTER".equals(token)) {
            openCursor(active);
        } else if ("HOME".equals(token)) {
            moveCursorTo(0);
        } else if ("END".equals(token)) {
            moveCursorTo(cur().rows.size() - 1);
        } else if ("ESC".equals(token)) {
            closeSpecialView();
        } else if ("DEL".equals(token)) {
            doDelete();
        } else if ("BS".equals(token)) {
            goParent();
        } else if ("ALL".equals(token)) {
            selectAll();
        } else if ("ZIP".equals(token)) {
            doZip();
        } else if ("RECENT".equals(token)) {
            doRecent();
        } else if ("HANGEUL".equals(token)) {
            koreanInput = !koreanInput;
            hangul.reset();
            if (fullKb != null) fullKb.setKorean(koreanInput);
            setMsg(koreanInput ? "한/영 — 한글 자판 (두벌식)" : "한/영 — 영문 자판");
        } else if ("VOICE".equals(token)) {
            // v1.0.18 — 도킹 키보드 1행 2칸 [음성 명령] (상단 툴바 [🎤] 를 옮긴 자리).
            startVoice();
        } else if ("F1".equals(token)) {
            help();
        } else if ("F2".equals(token)) {
            doRename();
        } else if ("F3".equals(token)) {
            doView();
        } else if ("F4".equals(token)) {
            setMsg("F4 — 이 버전에는 없습니다 (F3 보기 · F9 찾기)");
        } else if ("F5".equals(token)) {
            doCopyMove(true);
        } else if ("F6".equals(token)) {
            doCopyMove(false);
        } else if ("F7".equals(token)) {
            doMkdir();
        } else if ("F8".equals(token)) {
            doDelete();
        } else if ("F9".equals(token)) {
            doSearch();
        } else if ("F10".equals(token)) {
            doSort();
        } else if ("DOT".equals(token)) {
            jumpTo('.');
        } else if (token.length() == 1) {
            jumpTo(token.charAt(0));
        }
    }

    /** 창이 열려 있을 때의 글쇠. 창이 처리했으면 true. */
    private boolean dialogKey(String token) {
        if ("ESC".equals(token)) {
            dialog.dismiss();
            dialog = null;
            hangul.reset();
            return true;
        }
        boolean hasInput = dialog.hasInput();
        if (!hasInput) {
            // 확인창·진행창·목록창이 떠 있는 동안에는 뒤 화면을 건드리지 않는다.
            if ("ENTER".equals(token)) dialog.pressEnter();
            return true;
        }
        if ("ENTER".equals(token)) {
            hangul.reset();
            dialog.pressEnter();
            return true;
        }
        if ("BS".equals(token)) {
            hangul.reset();
            dialog.backspaceKey();
            return true;
        }

        if ("LEFT".equals(token)) {
            hangul.reset();
            dialog.moveCaret(-1);
            return true;
        }
        if ("RIGHT".equals(token)) {
            hangul.reset();
            dialog.moveCaret(1);
            return true;
        }
        if ("HOME".equals(token)) {
            hangul.reset();
            dialog.moveCaret(-10000);
            return true;
        }
        if ("END".equals(token)) {
            hangul.reset();
            dialog.moveCaret(10000);
            return true;
        }
        if ("SPACE".equals(token)) {
            hangul.reset();
            dialog.insertText(" ");
            return true;
        }
        if ("DOT".equals(token)) {
            hangul.reset();
            dialog.insertText(".");
            return true;
        }
        if (token.length() == 1) {
            char c = token.charAt(0);
            if (koreanInput && Character.isLetter(c)) {
                Hangul.Out o = hangul.type(c);
                dialog.replaceTail(o.delete, o.insert);
            } else {
                hangul.reset();
                dialog.insertText(String.valueOf(c));
            }
            return true;
        }
        // 창이 떠 있는 동안에는 어떤 글쇠도 뒤 화면을 건드리지 않는다.
        return true;
    }

    private void closeSpecialView() {
        Panel p = cur();
        if (p.scanMode()) {
            String what = p.scanLabel();
            p.closeScan();
            loadPanel(active);
            setMsg(what + " 목록을 닫았습니다");
        } else if (p.searchMode) {
            p.searchMode = false;
            loadPanel(active);
            setMsg("검색 결과를 닫았습니다");
        } else {
            setMsg("Esc — 창을 닫거나 [..] 로 상위 폴더 (베이지 키보드)");
        }
    }

    /** F1 도움말 — MDIR 설명과 사용법을 도스 창으로 띄운다 (v1.0.9 · v1.0.18 부터 풀 키보드, v1.0.29 키보드 4종). */
    private void help() {
        String[] lines = {
                "",
                "▌ MDIR 모바일 " + VERSION_NAME + " — 도스 MDIR III 감성 2패널 파일 관리자",
                "  왼쪽/오른쪽 두 패널을 번갈아 보며 복사·이동을 합니다.",
                "",
                "▌ 손가락",
                "  · 한 번 탭 = 커서 이동, 커서가 있는 줄을 한 번 더 탭 = 폴더 진입 / 파일 열기",
                "  · **파일을 길게 누르기 = 메뉴** (열기·연결 프로그램·복사·잘라내기·붙여넣기·이름·삭제·공유·선택·새 폴더)",
                "  · 위아래로 밀기 = 목록 스크롤 (손을 떼면 관성으로 쭉)",
                "  · 두 손가락 벌리기/오므리기 = 글자 크기 (아이콘 보기에서는 열 수)",
                "",
                "▌ 상단 버튼",
                "  [내장][외장][최근파일][최근폴더][다운로드][사진][문서][연결][파일정보] — 자리를 바로 열기",
                "  [최근폴더] — 파일이 최근에 추가·수정된 폴더부터 (탭하면 그 폴더로 들어갑니다)",
                "  [연결] — 확장자별 '늘 이렇게 열기' 를 보고 다시 정하기 (닫기 단추 있음)",
                "  [파일정보] — 커서 항목의 아이콘·경로·크기·날짜 (넓으면 오른쪽 패널)",
                "  [∨] 안 [사진파일][사진폴더][음악파일][음악폴더][영상파일][영상폴더] —",
                "    저장소 전체에서 그 종류 파일만 / 그 종류가 든 폴더만 최신순 (뒤에서 훑어 화면이 멈추지 않음)",
                "  [버튼 설정] — 툴바 단추를 체크상자로 켜고 끄기 (앱을 다시 켜도 유지)",
                "  [1칸][상·하][좌·우] — 패널 배치   [테마] 파랑↔블랙",
                "  [키보드] — 누르면 바로 아래에 [없음] [기본] [두 줄] [쿼티] 네 칸이 뜨고, 고르면 바로 바뀝니다",
                "    · 없음 = 키보드·기능키 줄 없이 목록 100%  · 기본 = 파란 도스 기능키 줄  · 두 줄 = 베이지 키보드  · 쿼티 = 6행 풀 키보드",
                "  [붙여넣기] — 클립보드에 담아 둔 항목을 지금 폴더에 (담긴 개수가 글자에 나옴)",
                "  [자세히][간단] — 목록 모양   [가·-][가·+] — 글자 크기 (지금 크기는 맨 아래 상태줄)",
                "  [아이콘] — 바로 아이콘 보기 켜기/끄기 (창 없음)",
                "  [아·-][아·+] — 아이콘 타일 크게/작게 (2·3·4·5·6·8열, 목록에서 눌러도 그대로 바뀜)",
                "",
                "▌ 기능키",
                "  [음성 명령] (두 줄 키보드 1행 2칸) — 말로 파일 찾기·실행",
                "  F1 도움말 (쿼티 6행 키보드)   F2 이름   F3 보기(내장 줄·헥사·그림)   F5 복사   F6 이동",
                "  F7 새폴더   F8 삭제   F9 찾기   F10 정렬   Space 선택   Tab 패널 전환",
                "  PgUp/PgDn 페이지   Enter 열기   ZIP 묶기   ▲◀▼▶ 커서",
                "",
                "▌ 복사·잘라내기 → 붙여넣기 (v1.0.29)",
                "  · F5 복사 / F6 이동 창에서 [복사 실행][이동 실행] = 반대편 패널로 바로",
                "  · [복사만 해 두기][잘라내기만 해 두기] = 클립보드에 담기 → 폴더를 옮긴 뒤 [붙여넣기]",
                "  · 1칸 모드에서도 복사 → 다른 폴더 → 붙여넣기 가 됩니다",
                "  · [공유] — 카카오톡·메시지·메일 등 다른 앱으로 파일 보내기 (ACTION_SEND)",
                "",
                "▌ 파일 열기 — 모든 확장자 (v1.0.29)",
                "  · 파일을 열면 [MDIR 보기] ↔ [다른 앱 선택] 을 묻습니다 (사진·동영상·글 .txt .md .json …)",
                "  · .pdf .hwp .mp3 처럼 MDIR 이 못 여는 형식은 설치된 앱 중에서 골라 **패키지명까지 기억**합니다",
                "  · '이 확장자를 늘 이렇게 열기'를 체크하면 다음부터 묻지 않고 바로 엽니다 ([연결] 에서 초기화)",
                "",
                "▌ 사진 — [MDIR 사진 뷰어]",
                "  · 사진을 열면 [MDIR 사진 뷰어] ↔ [다른 앱으로 열기] 를 먼저 묻습니다",
                "    ('이 확장자를 늘 이렇게 열기'를 체크하면 기억 · [연결] 에서 초기화)",
                "  · 한 번 탭 = 상·하단 바 보이기/숨기기 (전체화면에서도), 두 번 탭 = 2.5배",
                "  · 양끝 20% 탭 = 이전/다음, 가운데 60% 탭 = 바 보이기/숨기기, 좌우로 밀어도 넘어갑니다",
                "  · [회전] 0°→90°→180°→270°   [고정] 각도 유지   [자동맞춤] 여백 없이   [자동] 꺼짐→3초→5초",
                "  · [전체] 화면 가득   [종료]·[✕]·뒤로 가기 = 닫기",
                "",
                "▌ 동영상 — [MDIR 동영상 플레이어]",
                "  · 한 번 탭 = 제어 바 (3초 뒤 자동 숨김)   재생/일시정지 · 시크바 · -10초/+10초",
                "  · 1줄 [-10초][◀ 이전][재생][16 / 1965][다음 ▶][+10초] — 가운데는 위치 표시 (v1.0.33)",
                "  · 2줄 [배속][비율][화면 회전][잠금][소리][밝기][종료]   [화면 회전] 은 90°씩, 각도는 짧은 안내로",
                "  · [배속]·[비율] 을 누르면 위에 칩 목록 — 한 번에 고르기, 같은 단추를 다시 누르면 다음 값",
                "  · [소리]·[밝기] 단추 바탕이 지금 값 게이지 — 좌우로 끌거나 왼쪽/오른쪽을 탭",
                "  · 화면 왼쪽 절반을 위아래로 끌면 소리, 오른쪽 절반은 밝기 (잠금 중에는 안 됩니다)",
                "  · [잠금] 잠그면 잠금 해제 단추만 남습니다   [종료]·[✕] 닫기",
                "  · 같은 폴더·영상 목록·최근 목록·검색 결과의 동영상으로 [◀ 이전]/[다음 ▶] (v1.0.29)",
                "",
                "▌ [파일 정보] — 좁은 화면은 아래 상자, 560dp 이상은 오른쪽 세로 패널",
                "  · 넓은 화면: 패널 왼쪽 경계선을 좌우로 끌어 폭 조절, 두 번 탭 = 기본 폭 (v1.0.24)",
                "  · 좁은 화면: 상자 위 경계선을 위아래로 끌어 높이 조절, 두 번 탭 = 기본 높이 (v1.0.33)",
                "▌ [파일 정보] 안에서 바로 재생 (v1.0.24b · v1.0.28)",
                "  · 영상 썸네일을 탭하면 그 자리에서 재생 — 처음엔 무음입니다",
                "  · 영상 오른쪽 아래 [스피커] 단추 = 무음 ↔ 소리   영상 탭 = 재생/일시정지",
                "  · 다른 파일로 옮기거나 창을 닫으면 멈추고, 다음 영상도 다시 무음으로 시작합니다",
                "",
                "▌ 외장 메모리 (SD카드·USB OTG)",
                "  · [외장] — 꽂힌 볼륨을 찾습니다. '모든 파일 접근'이 꺼져 있으면",
                "    안드로이드 폴더 선택으로 그 볼륨의 맨 위 폴더를 골라 주세요 (한 번 고르면 기억).",
                "",
                "  [닫기] 또는 뒤로 가기로 창을 닫습니다.",
        };
        dialog = DosDialog.show(this, dialogHost(), "F1 — MDIR 사용법", lines, null,
                new String[]{"닫기"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        setMsg("도움말을 닫았습니다 — F1 을 다시 누르면 언제든 볼 수 있습니다");
                    }
                });
        setMsg("F1 — MDIR 설명과 사용법을 열었습니다 (아래로 밀어 끝까지 보세요)");
    }

    // ────────────────────────────────────────────── F5 / F6

    private void doCopyMove(final boolean copy) {
        final Panel src = cur();
        final Panel dst = other();
        final ArrayList<String> targets = src.targets();
        if (targets.isEmpty()) {
            setMsg("복사/이동할 항목이 없습니다 — Space 로 선택하세요");
            return;
        }
        // v1.0.7 — 폴더 접근(SAF) 모드에서는 스트림 복사를 하지 않는다.
        //  모든 파일 접근 권한을 켜면 /storage/<볼륨ID> 를 직접 열어 Rust 엔진으로 복사·이동한다.
        if (src.safMode() || dst.safMode()) {
            dialog = DosDialog.show(this, dialogHost(),
                    (copy ? "F5 복사" : "F6 이동") + " — 외장 폴더 접근 모드",
                    new String[]{
                            "외장을 '폴더 접근(SAF)'으로 열어 두었습니다.",
                            "이 모드에서는 둘러보기·열기·이름·",
                            "새 폴더·삭제만 됩니다.",
                            "[모든 파일 권한]을 켜면 SD카드·USB 를",
                            "직접 열어 복사·이동까지 됩니다.",
                    }, null, new String[]{"모든 파일 권한 켜기", "취소"}, new DosDialog.OnResult() {
                        @Override
                        public void onChoose(int index, String input) {
                            dialog = null;
                            if (index == 0) {
                                pendingExternal = true;
                                openAllFilesSettings();
                            } else {
                                setMsg("복사·이동을 취소했습니다");
                            }
                        }
                    });
            return;
        }
        String title = (copy ? "F5 복사" : "F6 이동") + " — MDIR 방식";
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < targets.size() && i < 6; i++) {
            if (i > 0) names.append(", ");
            names.append(nameOf(targets.get(i)));
        }
        if (targets.size() > 6) names.append(" ...");
        String[] lines = new String[]{
                "출발: " + src.path + (src.scanMode() ? "  " + src.scanLabel() : ""),
                "   \u2192 " + names + " (" + targets.size() + "개" + (src.marks.isEmpty() ? ", 커서 항목" : ", 선택") + ")",
                "도착: " + dst.path + "   (반대편 패널)",
                "같은 이름이 있으면 덮어씁니다.",
                "",
                "[클립보드에 담기] — 반대편으로 보내지 않고 담아 두었다가, 옮길 폴더로 가서 [붙여넣기] (v1.0.29)",
        };
        final String[] srcCopy = targets.toArray(new String[0]);
        dialog = DosDialog.show(this, dialogHost(), title, lines, null,
                new String[]{copy ? "복사 실행" : "이동 실행",
                        Clip.keepLabel(copy, srcCopy.length), "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        if (index == 1) {                      // v1.0.29 — 클립보드에 담기
                            clip.set(java.util.Arrays.asList(srcCopy), !copy);
                            rebuildToolBar();
                            setMsg(Clip.keptMessage(copy, srcCopy.length));
                            return;
                        }
                        if (index != 0) {
                            setMsg("취소했습니다");
                            return;
                        }
                        final String dpath = dst.path;
                        runBg(copy ? "복사" : "이동", new Callable<String>() {
                            @Override
                            public String call() {
                                if (copy) return MdirCore.copy(srcCopy, dpath, true);
                                return MdirCore.moveItems(srcCopy, dpath, true);
                            }
                        });
                    }
                });
    }

    // ────────────────────────────────────────────── 클립보드 붙여넣기 (v1.0.29)

    /**
     * [붙여넣기] — 클립보드에 담아 둔 것을 **지금 패널의 폴더**에 넣는다.
     * 잘라내기로 담았으면 이동하고, 성공하면 클립보드를 비운다(복사는 그대로 둔다 — 여러 번 쓸 수 있게).
     * 자기 자신이나 그 안의 폴더에는 넣지 않는다({@link Clip#allowed}).
     */
    private void pasteClip() {
        final Panel p = cur();
        if (clip.isEmpty()) {
            setMsg("클립보드가 비었습니다 — F5 복사·F6 이동 창에서 [클립보드에 담기] 를 고르세요");
            return;
        }
        if (p.safMode()) {
            setMsg("외장 폴더 접근(SAF) 모드에는 붙여넣을 수 없습니다 — 모든 파일 권한을 켜고 다시 해 보세요");
            return;
        }
        final String dest = p.path;
        if (!clip.allAllowed(dest)) {
            setMsg("자기 자신이나 그 안의 폴더에는 붙여넣을 수 없습니다 — 다른 폴더에서 눌러 주세요");
            return;
        }
        final String[] paths = clip.paths();
        final boolean cut = clip.isCut();
        runBg(cut ? "이동(붙여넣기)" : "복사(붙여넣기)", new Callable<String>() {
            @Override
            public String call() {
                if (cut) return MdirCore.moveItems(paths, dest, true);
                return MdirCore.copy(paths, dest, true);
            }
        }, new Runnable() {
            @Override
            public void run() {
                if (cut) {
                    clip.clear();
                    rebuildToolBar();
                }
            }
        });
    }

    /** 담기 — 롱탭 메뉴의 [복사]/[잘라내기]. */
    private void keepToClip(boolean cut) {
        Panel p = cur();
        ArrayList<String> targets = p.targets();
        if (targets.isEmpty()) {
            setMsg(cut ? "잘라낼 항목이 없습니다" : "복사할 항목이 없습니다");
            return;
        }
        clip.set(targets, cut);
        rebuildToolBar();
        setMsg(Clip.keptMessage(!cut, targets.size()));
    }

    // ────────────────────────────────────────────── F2 / F7 / F8

    private void doRename() {
        final Panel p = cur();
        final Panel.Row r = p.current();
        if (r == null || r.parent) {
            setMsg("이름을 바꿀 항목이 없습니다");
            return;
        }
        dialog = DosDialog.show(this, dialogHost(), "F2 이름 바꾸기",
                new String[]{"현재: " + r.name, (p.safMode() ? "(외장 폴더 접근 모드) " : "") + "새 이름을 입력하세요."},
                r.name, new String[]{"이름 바꾸기", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        if (index != 0 || input == null) return;
                        final boolean saf = p.safMode();
                        final String path = r.fullPath;
                        final String name = input.trim();
                        if (name.isEmpty() || name.equals(r.name)) {
                            setMsg("이름이 바뀌지 않았습니다");
                            return;
                        }
                        runBg("이름 바꾸기", new Callable<String>() {
                            @Override
                            public String call() {
                                if (saf) return ExtStorage.rename(MainActivity.this, path, name);
                                return MdirCore.renameItem(path, name);
                            }
                        });
                    }
                });
    }

    private void doMkdir() {
        final Panel p = cur();
        final String dir = p.path;
        final boolean saf = p.safMode();
        final String safParent = saf ? ExtStorage.docUri(p.safTree, p.safDocId) : null;
        dialog = DosDialog.show(this, dialogHost(), "F7 새 폴더",
                new String[]{"현재: " + dir + (p.scanMode() ? "  (" + p.scanLabel() + " 목록이 아니라 현재 폴더에 만듭니다)" : "")},
                "새 폴더", new String[]{"만들기", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        if (index != 0 || input == null) return;
                        final String name = input.trim();
                        runBg("새 폴더", new Callable<String>() {
                            @Override
                            public String call() {
                                if (saf) {
                                    if (safParent == null) {
                                        return "{\"ok\":false,\"err\":\"폴더 위치를 알 수 없습니다\"}";
                                    }
                                    return ExtStorage.makeDir(MainActivity.this, safParent, name);
                                }
                                return MdirCore.makeDir(dir, name);
                            }
                        });
                    }
                });
    }

    private void doDelete() {
        final Panel p = cur();
        final ArrayList<String> targets = p.targets();
        if (targets.isEmpty()) {
            setMsg("삭제할 항목이 없습니다");
            return;
        }
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < targets.size() && i < 5; i++) {
            if (i > 0) names.append(", ");
            names.append(safNameOf(targets.get(i)));
        }
        if (targets.size() > 5) names.append(" ...");
        final boolean saf = p.safMode();
        String[] lines = new String[]{
                "위치: " + (saf ? p.safDisplayPath() : p.path),
                "지울 항목: " + names,
                "대상 " + targets.size() + "개 — 폴더는 안의 내용까지 모두 지웁니다.",
                saf ? "(외장 폴더 접근 모드) 이 작업은 되돌릴 수 없습니다."
                        : "이 작업은 되돌릴 수 없습니다.",
        };
        final String[] srcCopy = targets.toArray(new String[0]);
        dialog = DosDialog.show(this, dialogHost(), "F8 삭제", lines, null,
                new String[]{"삭제 실행", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        if (index != 0) {
                            setMsg("삭제를 취소했습니다");
                            return;
                        }
                        runBg("삭제", new Callable<String>() {
                            @Override
                            public String call() {
                                if (saf) return ExtStorage.delete(MainActivity.this, srcCopy);
                                return MdirCore.deleteItems(srcCopy);
                            }
                        });
                    }
                });
    }

    /** 대상 목록의 이름 — SAF 모드에서는 URI 대신 파일 이름을 보여 준다. */
    private static String safNameOf(String pathOrUri) {
        String s = String.valueOf(pathOrUri);
        int slash = s.lastIndexOf('/');
        int colon = s.lastIndexOf(':');
        int cut = Math.max(slash, colon);
        return cut < 0 || cut == s.length() - 1 ? s : s.substring(cut + 1);
    }

    // ────────────────────────────────────────────── F3 / F9 / ZIP / 정렬

    private void doView() {
        Panel.Row r = cur().current();
        if (cur().safMode()) {       // v1.0.7 — SAF 에서 F3 는 그 형식의 앱으로 연다
            openCursor(active);
            return;
        }
        if (r == null) return;
        if (r.parent || r.isDir) {
            openCursor(active);
            return;
        }
        viewFile(r.fullPath);
    }

    private void doSearch() {
        final Panel p = cur();
        if (p.safMode()) {
            setMsg("외장 폴더 접근(SAF) 모드에서는 [찾기]를 쓸 수 없습니다 — [내장]으로 돌아가거나 모든 파일 권한을 켜세요");
            return;
        }
        dialog = DosDialog.show(this, dialogHost(), "F9 찾기",
                new String[]{
                        "기준 폴더: " + p.path,
                        "이름 일부 또는 *.확장자 로 찾습니다.",
                        "말로 시켜도 됩니다 — \"사진 파일만\" · \"2000년대 동영상\" · \"어제 받은 apk\"",
                },
                "*.jpg", new String[]{"찾기", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        if (index != 0 || input == null || input.trim().isEmpty()) return;
                        final String rootPath = p.path;
                        final String pat = input.trim();
                        final int idx = active;
                        if (BrainPlan.looksLikeCommand(pat)) {
                            // v1.0.15 — 두 낱말 이상·시키는 말이면 두뇌가 알아듣는다
                            setMsg("[🎤] \"" + pat + "\"");
                            runBrain(pat);
                            return;
                        }
                        runBgSearch(idx, rootPath, pat);
                    }
                });
    }

    /**
     * F9 찾기 — `뒤에서 훑기 전에 자연어 명령인지 본다 (v1.0.15: `looksLikeCommand`).
     * `보고서` 처럼 낱말 하나만 친 경우는 예전 그대로 지금 폴더에서 이름 찾기.
     */
    private void runBgSearch(final int idx, final String rootPath, final String pat) {
        final DosDialog busy = DosDialog.show(this, dialogHost(), "F9 찾기",
                new String[]{"\"" + pat + "\" 를 찾는 중...", rootPath}, null, null, null);
        new Thread(new Runnable() {
            public void run() {
                final String res = MdirCore.searchFiles(rootPath, pat, 2000, showHidden);
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy.dismiss();
                        applySearch(idx, res, rootPath, pat);
                    }
                });
            }
        }).start();
    }

    private void applySearch(int idx, String json, String rootPath, String pat) {
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) {
                setMsg("찾기 실패: " + o.optString("err"));
                return;
            }
            Panel p = panels[idx];
            p.rows.clear();
            p.marks.clear();
            p.searchMode = true;
            p.closeScan();
            p.searchPattern = pat;
            p.searchRoot = rootPath;
            p.clearVoice();
            JSONArray arr = o.optJSONArray("items");
            if (arr != null) {
                for (int k = 0; k < arr.length(); k++) {
                    JSONObject e = arr.getJSONObject(k);
                    Panel.Row r = new Panel.Row();
                    r.fullPath = e.optString("p");
                    r.name = e.optString("n");
                    r.isDir = e.optBoolean("d", false);
                    r.size = e.optLong("s", 0);
                    r.mtime = e.optLong("t", 0);
                    r.fromRoot = rootPath;
                    p.rows.add(r);
                }
            }
            p.cursor = 0;
            p.top = 0;
            if (views[idx] != null) {
                views[idx].setPanel(p, idx == active);
                views[idx].ensureCursorVisible();
            }
            int n = p.rows.size();
            setMsg("찾기 \"" + pat + "\" — " + n + "건" + (o.optBoolean("truncated") ? " (2000건에서 끊음)" : ""));
            updateInfo();
        } catch (Exception e) {
            setMsg("찾기 결과를 읽지 못했습니다: " + e.getMessage());
        }
    }

    private void doZip() {
        final Panel p = cur();
        if (p.safMode()) {
            setMsg("외장 폴더 접근(SAF) 모드에서는 ZIP 을 만들 수 없습니다 — 모든 파일 권한을 켜면 됩니다");
            return;
        }
        final Panel.Row r = p.current();
        if (r != null && !r.parent && !r.isDir && "zip".equalsIgnoreCase(r.ext)) {
            zipDialog(r.fullPath);
            return;
        }
        final ArrayList<String> targets = p.targets();
        if (targets.isEmpty()) {
            setMsg("압축할 항목이 없습니다");
            return;
        }
        String baseName = targets.size() == 1 ? nameOf(targets.get(0)) : "선택항목";
        int dot = baseName.lastIndexOf('.');
        if (dot > 0 && targets.size() == 1) baseName = baseName.substring(0, dot);
        final String zipPath = Panel.join(p.path, baseName + ".zip");
        String[] lines = {
                "압축 위치: " + p.path,
                "파일 이름: " + nameOf(zipPath),
                "대상 " + targets.size() + "개를 ZIP 으로 묶습니다.",
        };
        final String[] srcCopy = targets.toArray(new String[0]);
        final String base = p.path;
        dialog = DosDialog.show(this, dialogHost(), "ZIP 압축", lines, null,
                new String[]{"압축", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        if (index != 0) return;
                        final int tz = java.util.TimeZone.getDefault().getOffset(System.currentTimeMillis()) / 60000;
                        runBg("ZIP 압축", new Callable<String>() {
                            @Override
                            public String call() {
                                return MdirCore.zipCreate(srcCopy, base, zipPath, tz);
                            }
                        });
                    }
                });
    }

    private void zipDialog(final String zipPath) {
        ArrayList<String> ls = new ArrayList<>();
        ls.add("ZIP 파일: " + nameOf(zipPath) + "   " + Dos.size(new File(zipPath).length()));
        ls.add("위치: " + pathOf(zipPath));
        try {
            JSONObject o = new JSONObject(MdirCore.zipList(zipPath));
            if (o.optBoolean("ok", false)) {
                JSONArray arr = o.optJSONArray("items");
                int n = arr == null ? 0 : arr.length();
                ls.add("들어 있는 항목: " + n + "개");
                for (int i = 0; i < Math.min(n, 7); i++) {
                    JSONObject e = arr.getJSONObject(i);
                    String nm = e.optString("n");
                    if (nm.length() > 34) nm = nm.substring(0, 34) + "\u2026";
                    ls.add("  " + nm + (e.optBoolean("d", false) ? "" : "   " + Dos.size(e.optLong("s", 0))));
                }
                if (n > 7) ls.add("  ... " + (n - 7) + "개 더");
            } else {
                ls.add("! " + o.optString("err"));
            }
        } catch (Exception e) {
            ls.add("! ZIP 목록을 읽지 못했습니다");
        }
        ls.add("어디에 풀까요?");
        String[] lines = ls.toArray(new String[0]);
        dialog = DosDialog.show(this, dialogHost(), "ZIP 풀기", lines, null,
                new String[]{"여기 풀기", "반대 패널", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        if (index == 2) return;
                        final String dst = index == 0 ? pathOf(zipPath) : other().path;
                        runBg("ZIP 풀기", new Callable<String>() {
                            @Override
                            public String call() {
                                return MdirCore.zipExtract(zipPath, dst);
                            }
                        });
                    }
                });
    }

    private static String pathOf(String path) {
        int i = path.lastIndexOf('/');
        if (i < 0) return "/";
        if (i == 0) return "/";
        return path.substring(0, i);
    }

    private void doSort() {
        final String[] items = {
                "이름 \u25B2", "이름 \u25BC", "크기 \u25B2", "크기 \u25BC",
                "날짜 \u25B2", "날짜 \u25BC", "확장자 \u25B2", "확장자 \u25BC",
                showHidden ? "숨김 파일 숨기기" : "숨김 파일 보기",
                "닫기",
        };
        dialog = DosDialog.show(this, dialogHost(), "정렬 / 보기",
                new String[]{"현재: " + sortName() + (sortDesc ? " 내림차순" : " 오름차순")
                        + (showHidden ? ", 숨김 파일 표시" : "")},
                null, items, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        switch (index) {
                            case 0:
                                sortKey = MdirCore.SORT_NAME;
                                sortDesc = false;
                                break;
                            case 1:
                                sortKey = MdirCore.SORT_NAME;
                                sortDesc = true;
                                break;
                            case 2:
                                sortKey = MdirCore.SORT_SIZE;
                                sortDesc = false;
                                break;
                            case 3:
                                sortKey = MdirCore.SORT_SIZE;
                                sortDesc = true;
                                break;
                            case 4:
                                sortKey = MdirCore.SORT_TIME;
                                sortDesc = false;
                                break;
                            case 5:
                                sortKey = MdirCore.SORT_TIME;
                                sortDesc = true;
                                break;
                            case 6:
                                sortKey = MdirCore.SORT_EXT;
                                sortDesc = false;
                                break;
                            case 7:
                                sortKey = MdirCore.SORT_EXT;
                                sortDesc = true;
                                break;
                            case 8:
                                showHidden = !showHidden;
                                break;
                            default:
                                return;
                        }
                        savePrefs();
                        loadBoth();
                        setMsg("정렬: " + sortName() + (sortDesc ? " \u25BC" : " \u25B2")
                                + (showHidden ? ", 숨김 표시" : ""));
                    }
                });
    }

    // ────────────────────────────────────────────── 백그라운드 실행

    private void runBg(String label, final Callable<String> job) {
        runBg(label, job, null);
    }

    /**
     * 백그라운드 작업 — 끝나면 결과를 보여 주고 목록을 다시 읽는다.
     * `after` 가 있으면 그 뒤에 한 번 더 부른다 (v1.0.29 — 클립보드 비우기 같은 후처리).
     */
    private void runBg(String label, final Callable<String> job, final Runnable after) {
        final DosDialog busy = DosDialog.show(this, dialogHost(), label,
                new String[]{"작업 중... 잠시 기다려 주세요."}, null, null, null);
        new Thread(new Runnable() {
            public void run() {
                String res = null;
                String err = null;
                try {
                    res = job.call();
                } catch (Throwable t) {
                    err = String.valueOf(t);
                }
                final String fRes = res;
                final String fErr = err;
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy.dismiss();
                        if (fErr != null) {
                            setMsg("실패: " + fErr);
                        } else {
                            showOpResult(fRes);
                            if (after != null && opOk(fRes)) after.run();
                        }
                        loadBoth();
                        updateInfo();
                    }
                });
            }
        }).start();
    }

    /** Rust 연산 결과 JSON 이 성공인가 — `{"ok":true,...}`. */
    private static boolean opOk(String json) {
        if (json == null) return false;
        try {
            return new JSONObject(json).optBoolean("ok", false);
        } catch (Exception e) {
            return false;
        }
    }

    private void showOpResult(String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) {
                setMsg("실패: " + o.optString("err"));
                return;
            }
            String msg = o.optString("msg", "완료");
            JSONArray failed = o.optJSONArray("failed");
            if (failed != null && failed.length() > 0) {
                String first = failed.optJSONObject(0).optString("e");
                msg = msg + " — " + first;
            }
            setMsg(msg);
        } catch (Exception e) {
            setMsg("결과를 읽지 못했습니다");
        }
    }

    // ────────────────────────────────────────────── 입력

    @Override
    public boolean dispatchKeyEvent(KeyEvent e) {
        if (dialog != null && dialog.isShowing()) return super.dispatchKeyEvent(e);
        if (imagePopup != null) {        // 사진 크게 보기 팝업이 떠 있으면 뒤 화면은 건드리지 않는다
            if (e.getAction() == KeyEvent.ACTION_DOWN && e.getKeyCode() == KeyEvent.KEYCODE_BACK) {
                imagePopup.back();       // 자동 넘김을 멈추고 커서까지 맞춘다
            }
            return true;
        }
        if (e.getAction() == KeyEvent.ACTION_DOWN) {
            switch (e.getKeyCode()) {
                case KeyEvent.KEYCODE_DPAD_UP:
                    moveCursor(-1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_DOWN:
                    moveCursor(1);
                    return true;
                case KeyEvent.KEYCODE_PAGE_UP:
                    page(-1);
                    return true;
                case KeyEvent.KEYCODE_PAGE_DOWN:
                    page(1);
                    return true;
                case KeyEvent.KEYCODE_DPAD_LEFT:
                    if (simpleView) {
                        moveColumn(-1);
                        return true;
                    }
                    if (wide) {
                        setActive(0);
                        return true;
                    }
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
                    if (simpleView) {
                        moveColumn(1);
                        return true;
                    }
                    if (wide) {
                        setActive(1);
                        return true;
                    }
                    break;
                case KeyEvent.KEYCODE_DPAD_CENTER:
                case KeyEvent.KEYCODE_ENTER:
                case KeyEvent.KEYCODE_NUMPAD_ENTER:
                    openCursor(active);
                    return true;
                case KeyEvent.KEYCODE_SPACE:
                    markAndDown();
                    return true;
                case KeyEvent.KEYCODE_TAB:
                    switchActive();
                    return true;
                case KeyEvent.KEYCODE_F2:
                    doRename();
                    return true;
                case KeyEvent.KEYCODE_F3:
                    doView();
                    return true;
                case KeyEvent.KEYCODE_F5:
                    doCopyMove(true);
                    return true;
                case KeyEvent.KEYCODE_F6:
                    doCopyMove(false);
                    return true;
                case KeyEvent.KEYCODE_F7:
                    doMkdir();
                    return true;
                case KeyEvent.KEYCODE_F8:
                    doDelete();
                    return true;
                case KeyEvent.KEYCODE_F9:
                    doSearch();
                    return true;
                default:
                    break;
            }
        }
        return super.dispatchKeyEvent(e);
    }

    @Override
    public void onBackPressed() {
        // v1.0.29 — [키보드] 4종 선택 팝업이 떠 있으면 그것부터 닫는다.
        if (keyPicker != null) {
            closeKeyPicker();
            return;
        }
        // v1.0.20 — [버튼 설정]·[순서 변경] 창이 떠 있으면 그것부터 닫는다.
        if (barSetup != null && barSetup.isShowing()) {
            barSetup.dismiss();
            barSetup = null;
            setMsg("[버튼 설정] 창을 닫았습니다 (바뀐 것은 없습니다)");
            return;
        }
        if (barOrderDialog != null && barOrderDialog.isShowing()) {
            barOrderDialog.dismiss();
            barOrderDialog = null;
            setMsg("[순서 변경] 창을 닫았습니다 (바꾼 순서는 저장되어 있습니다)");
            return;
        }
        if (videoPlayer != null) {      // v1.0.9 — 동영상 플레이어를 먼저 닫는다
            videoPlayer.back();
            return;
        }
        if (imagePopup != null) {       // v1.0.7 — 사진 크게 보기를 먼저 닫는다
            imagePopup.back();
            return;
        }
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
            dialog = null;
            return;
        }
        Panel p = cur();
        if (p.safMode()) {          // v1.0.7 — 폴더 접근(SAF) 모드의 한 단계 위
            goParent();
            return;
        }
        if (p.scanMode()) {
            String what = p.scanLabel();
            p.closeScan();
            loadPanel(active);
            setMsg(what + " 목록을 닫았습니다");
            return;
        }
        if (p.searchMode) {
            p.searchMode = false;
            loadPanel(active);
            setMsg("검색 결과를 닫았습니다");
            return;
        }
        String parent = p.parentPath();
        if (parent != null && !parent.equals(p.path)) {
            navigate(active, parent);
            return;
        }
        super.onBackPressed();
    }

    // ────────────────────────────────────────────── DirPanelView.Listener

    @Override
    public void onPanelActivate(DirPanelView v) {
        for (int i = 0; i < 2; i++) {
            if (views[i] == v) setActive(i);
        }
    }

    @Override
    public void onPanelCursor(DirPanelView v) {
        hangul.reset();
        updateInfo();
    }

    @Override
    public void onPanelOpen(DirPanelView v) {
        for (int i = 0; i < 2; i++) {
            if (views[i] == v) {
                setActive(i);
                openCursor(i);
                return;
            }
        }
    }

    /** 목록에서 두 손가락을 벌리거나 모으면 글자 크기가 따라온다. */
    @Override
    public void onPanelZoom(DirPanelView v, float textSp) {
        setFontSp(textSp, false);
    }

    /** 아이콘 보기에서 핀치로 열 수가 바뀌었다 — 저장하고 나머지 패널도 맞춘다 (v1.0.9). */
    @Override
    public void onPanelIconCols(DirPanelView v, int cols) {
        iconCols = IconGrid.clampCols(cols);
        iconAuto = false;
        iconView = true;
        savePrefs();
        for (int i = 0; i < 2; i++) {
            if (views[i] != null && views[i] != v) views[i].setIconCols(iconCols);
        }
        updateIconLabel();
        setMsg("아이콘 " + iconCols + "열 — 두 손가락으로 열 수를 바꿨습니다");
    }

    // ────────────────────────────────────────────── 길게 누르기 메뉴 (v1.0.29)

    /**
     * 파일·폴더를 길게 누르면 롱탭 메뉴를 띄운다.
     * 키보드를 [없음] 으로 꺼 두어도 열기·복사·잘라내기·붙여넣기·이름·삭제·공유·선택·새 폴더를
     * 모두 할 수 있게 하는 것이 목적이다 (일반 파일 탐색기의 길게 누르기와 같다).
     */
    @Override
    public void onPanelLongPress(DirPanelView v, int index) {
        int which = active;
        for (int i = 0; i < 2; i++) {
            if (views[i] == v) which = i;
        }
        setActive(which);
        Panel p = panels[which];
        if (index < 0 || index >= p.rows.size()) return;
        p.cursor = index;
        if (views[which] != null) views[which].ensureCursorVisible();
        updateInfo();
        final Panel.Row r = p.rows.get(index);
        final String name = r.parent ? ".. (상위 폴더)" : r.display();
        if (r.parent) {
            // `..` 는 열기·붙여넣기·새 폴더만
            dialog = DosDialog.show(this, dialogHost(), "[길게 누르기] " + name,
                    new String[]{"현재: " + p.path}, null,
                    new String[]{"열기", clip.menuLabel(), "새 폴더", "닫기"},
                    new DosDialog.OnResult() {
                        @Override
                        public void onChoose(int index2, String input) {
                            dialog = null;
                            if (index2 == 0) openCursor(active);
                            else if (index2 == 1) pasteClip();
                            else if (index2 == 2) doMkdir();
                        }
                    });
            return;
        }
        String[] lines = new String[]{
                (r.isDir ? "폴더" : "파일") + ": " + name,
                (r.isDir ? "" : Dos.size(r.size) + "  ·  " + Dos.date(r.mtime / 1000L)) + (r.isDir ? Dos.date(r.mtime / 1000L) : ""),
                "키보드를 [없음] 으로 꺼 두어도 여기서 모두 할 수 있습니다.",
        };
        String[] buttons = {
                "열기", "연결 프로그램", "복사", "잘라내기", clip.menuLabel(),
                "이름 바꾸기", "삭제", "공유", "선택", "새 폴더", "닫기",
        };
        dialog = DosDialog.show(this, dialogHost(), "[길게 누르기] " + name, lines, null, buttons,
                new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index2, String input) {
                        dialog = null;
                        hangul.reset();
                        if (index2 < 0) return;
                        switch (index2) {
                            case 0:
                                openCursor(active);
                                break;
                            case 1:
                                if (r.isDir) {
                                    setMsg("폴더는 연결 프로그램을 고를 수 없습니다 — 열기를 누르세요");
                                } else {
                                    askOpenWith(r.fullPath);
                                }
                                break;
                            case 2:
                                keepToClip(false);
                                break;
                            case 3:
                                keepToClip(true);
                                break;
                            case 4:
                                pasteClip();
                                break;
                            case 5:
                                doRename();
                                break;
                            case 6:
                                doDelete();
                                break;
                            case 7:
                                shareItems();
                                break;
                            case 8:
                                cur().toggleMark();
                                if (views[active] != null) {
                                    views[active].invalidate();
                                }
                                updateInfo();
                                setMsg(cur().isMarked(r) ? "선택했습니다 — 반대편에서 [붙여넣기] 로 옮길 수 있습니다"
                                        : "선택을 풀었습니다");
                                break;
                            case 9:
                                doMkdir();
                                break;
                            default:
                                break;
                        }
                    }
                });
    }

    /** [연결 프로그램] — 기억해 둔 것이 있어도 이 파일만 다시 고르게 한다. */
    private void askOpenWith(String path) {
        if (path == null || !path.startsWith("/")) {
            setMsg("이 항목은 다른 앱으로만 열 수 있습니다");
            openWithApp(path);
            return;
        }
        if (OpenRule.kindOf(path) == OpenRule.OPEN_INSTALL) {
            installApk(path);
            return;
        }
        if (OpenRule.kindOf(path) == OpenRule.OPEN_ZIP) {
            zipDialog(path);
            return;
        }
        // 기억해 둔 것은 그대로 두고, 이 파일만 다시 묻는다.
        openFileChoice(path, true);
    }

    /**
     * 외부 앱으로 공유하기 (v1.0.29) — ACTION_SEND / ACTION_SEND_MULTIPLE + content:// URI.
     * 카카오톡·메시지·메일 등 설치된 공유 앱 목록이 뜬다.
     */
    private void shareItems() {
        Panel p = cur();
        ArrayList<String> targets = p.targets();
        if (targets.isEmpty()) {
            setMsg("공유할 항목이 없습니다");
            return;
        }
        java.util.ArrayList<Uri> uris = new java.util.ArrayList<>();
        for (String t : targets) {
            if (t == null) continue;
            uris.add(t.startsWith("/") ? FileOpen.uriFor(t) : Uri.parse(t));
        }
        if (uris.isEmpty()) {
            setMsg("공유할 수 없는 항목입니다");
            return;
        }
        boolean many = uris.size() > 1;
        Intent it = new Intent(many ? Intent.ACTION_SEND_MULTIPLE : Intent.ACTION_SEND);
        it.setType(many ? "*/*" : OpenRule.mimeOf(targets.get(0)));
        if (many) it.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
        else it.putExtra(Intent.EXTRA_STREAM, uris.get(0));
        it.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        try {
            startActivity(Intent.createChooser(it, "공유하기 — " + targets.size() + "개"));
            setMsg("공유 — " + targets.size() + "개를 보낼 앱을 고르세요");
        } catch (RuntimeException e) {
            setMsg("공유할 앱을 열지 못했습니다");
        }
    }
}
