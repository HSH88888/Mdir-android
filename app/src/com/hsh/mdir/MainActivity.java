package com.hsh.mdir;

import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.hardware.Sensor;
import android.hardware.SensorEvent;
import android.hardware.SensorEventListener;
import android.hardware.SensorManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.util.ArrayList;
import java.util.concurrent.Callable;

/**
 * MDIR v1.0.2 — 정통 도스 MDIR III 스타일 2패널 파일 관리자.
 *
 * 조작 흐름(도스 그대로):
 *   탭 한 번 = 커서 이동, 커서가 있는 줄을 한 번 더 탭(또는 Enter) = 폴더 진입 / F3 보기
 *   Space = 선택(여러 개 찍기) 후 커서 아래로
 *   F5/F6 = 선택한 것(없으면 커서 항목)을 반대편 패널 폴더로 복사/이동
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

    private final Panel[] panels = new Panel[2];
    private final DirPanelView[] views = new DirPanelView[2];
    private final Hangul hangul = new Hangul();

    private int active = 0;
    private int sortKey = MdirCore.SORT_NAME;
    private boolean sortDesc = false;
    private boolean showHidden = false;
    private boolean bigActive = false;
    private boolean wide = false;
    private int lastPermState = -1;

    // ── v1.0.2 상태
    private boolean blackTheme = false;
    private boolean keyboardOn = false;
    private boolean laptopManual = false;
    private boolean halfFold = false;
    private boolean koreanInput = false;
    private SensorManager sensorMgr;
    private Sensor hingeSensor;

    private FrameLayout root;
    /** 창(확인·이름 입력)이 겹치는 영역 — 베이지 키보드는 이 영역 밖에 두어 가리지 않는다. */
    private FrameLayout stage;
    private LinearLayout panelsBox;
    private TextView statusMsg;
    private TextView statusInfo;
    private TextView activeBadge;
    private DosDialog dialog;
    private FullKeyboard fullKb;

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
        buildUi();

        loadPanel(0);
        loadPanel(1);
        setMsg("MDIR v1.0.2 — 탭=커서, 한 번 더 탭=진입, Space=선택, F5/F6=반대편으로");
    }

    @Override
    protected void onResume() {
        super.onResume();
        int state = hasAllFiles() ? 1 : 0;
        if (lastPermState != -1 && state != lastPermState) {
            buildUi();
            loadPanel(0);
            loadPanel(1);
        }
        lastPermState = state;
        registerHinge();
    }

    @Override
    protected void onPause() {
        unregisterHinge();
        super.onPause();
    }

    @Override
    public void onConfigurationChanged(Configuration cfg) {
        super.onConfigurationChanged(cfg);
        buildUi();
    }

    private void loadPrefs() {
        SharedPreferences p = getSharedPreferences(PREF, MODE_PRIVATE);
        sortKey = p.getInt("sort", MdirCore.SORT_NAME);
        sortDesc = p.getBoolean("desc", false);
        showHidden = p.getBoolean("hidden", false);
        bigActive = p.getBoolean("big", false);
        blackTheme = p.getBoolean("black", false);
        keyboardOn = p.getBoolean("keys", false);
        laptopManual = p.getBoolean("laptop", false);
    }

    private void savePrefs() {
        getSharedPreferences(PREF, MODE_PRIVATE).edit()
                .putInt("sort", sortKey)
                .putBoolean("desc", sortDesc)
                .putBoolean("hidden", showHidden)
                .putBoolean("big", bigActive)
                .putBoolean("black", blackTheme)
                .putBoolean("keys", keyboardOn)
                .putBoolean("laptop", laptopManual)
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

    /** 노트북 모드인가 — 손으로 켰거나, 폴드가 70°~145° 로 반쯤 접혔거나. */
    private boolean laptopMode() {
        return laptopManual || halfFold;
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
                setMsg(halfFold ? "반접힘 감지 — 노트북 모드 (아래 절반은 풀 키보드)"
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
        Dos.applyTheme(blackTheme);
        Window win = getWindow();
        win.setStatusBarColor(Dos.BG);
        win.setNavigationBarColor(Dos.BG);

        boolean laptop = laptopMode();
        wide = getResources().getConfiguration().screenWidthDp >= 600 || laptop;
        root.setBackgroundColor(Dos.BG);
        root.removeAllViews();

        LinearLayout col = new LinearLayout(this);
        col.setOrientation(LinearLayout.VERTICAL);
        int pad = Dos.dp(this, 3);
        col.setPadding(pad, pad, pad, pad);

        col.addView(buildTitleBar(), lp(-1, -2, 0));

        if (!laptop) {
            col.addView(scrolling(buildQuickBar()), lp(-1, -2, 0));
        }
        col.addView(scrolling(buildModeBar()), lp(-1, -2, 0));

        if (!hasAllFiles()) {
            col.addView(buildPermBar(), lp(-1, -2, 0));
            lastPermState = 0;
        } else {
            lastPermState = 1;
        }

        stage = new FrameLayout(this);
        col.addView(stage, lp(-1, 0, 1));

        panelsBox = new LinearLayout(this);
        panelsBox.setOrientation(wide ? LinearLayout.HORIZONTAL : LinearLayout.VERTICAL);
        for (int i = 0; i < 2; i++) {
            if (i == 1) {
                View sep = new View(this);
                sep.setBackgroundColor(Dos.CYAN);
                if (wide) {
                    panelsBox.addView(sep, lp(Dos.dp(this, 1), -1, 0));
                } else {
                    panelsBox.addView(sep, lp(-1, Dos.dp(this, 1), 0));
                }
            }
            DirPanelView v = new DirPanelView(this);
            v.setPanel(panels[i], i == active);
            v.setListener(this);
            views[i] = v;
            LinearLayout.LayoutParams plp = wide
                    ? new LinearLayout.LayoutParams(0, -1, weightOf(i))
                    : new LinearLayout.LayoutParams(-1, 0, weightOf(i));
            panelsBox.addView(v, plp);
        }
        stage.addView(panelsBox, new FrameLayout.LayoutParams(-1, -1));

        if (laptop) {
            // 위 절반 2패널 / 아래 절반 6행 풀 키보드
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
        } else if (keyboardOn) {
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
        } else {
            DosDialog.IME_OFF = false;
            fullKb = null;
            col.addView(scrolling(buildKeyBar()), lp(-1, -2, 0));
            col.addView(scrolling(buildFnBar()), lp(-1, -2, 0));
        }

        col.addView(buildStatusBar(), lp(-1, -2, 0));

        root.addView(col, new FrameLayout.LayoutParams(-1, -1));
        updateInfo();
        updateBadge();
    }

    private View scrolling(View inner) {
        HorizontalScrollView h = new HorizontalScrollView(this);
        h.setHorizontalScrollBarEnabled(false);
        h.addView(inner);
        return h;
    }

    private float weightOf(int i) {
        if (wide) return 1f;
        if (!bigActive) return 1f;
        return i == active ? 2.6f : 1f;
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

        TextView title = Dos.label(this, "MDIR v1.0.2", Dos.CYAN, 13.5f);
        row.addView(title, lp(-2, -2, 0));

        String sub;
        if (laptopMode()) {
            sub = "  노트북 모드 (반접힘)";
        } else {
            sub = wide ? "  2-PANEL (좌·우)" : "  2-PANEL (상·하)";
        }
        TextView subT = Dos.label(this, sub, Dos.PALE, 10.5f);
        subT.setPadding(Dos.dp(this, 4), 0, 0, 0);
        row.addView(subT, lp(-2, -2, 0));

        View spacer = new View(this);
        row.addView(spacer, lp(0, 1, 1f));

        activeBadge = Dos.label(this, "패널 A", Dos.YELLOW, 12f);
        row.addView(activeBadge, lp(-2, -2, 0));
        return row;
    }

    private View buildQuickBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, Dos.dp(this, 3), 0, 0);

        row.addView(Dos.key(this, "내장", new Runnable() {
            public void run() {
                navigate(active, ROOT_PATH);
            }
        }), keyLp());
        row.addView(Dos.key(this, "다운로드", new Runnable() {
            public void run() {
                navigate(active, dirExists(DOWNLOAD_PATH) ? DOWNLOAD_PATH : ROOT_PATH);
            }
        }), keyLp());
        row.addView(Dos.key(this, "사진", new Runnable() {
            public void run() {
                navigate(active, firstDir(ROOT_PATH + "/DCIM", ROOT_PATH + "/Pictures"));
            }
        }), keyLp());
        row.addView(Dos.key(this, "문서", new Runnable() {
            public void run() {
                navigate(active, firstDir(ROOT_PATH + "/Documents", ROOT_PATH));
            }
        }), keyLp());
        row.addView(Dos.key(this, "최근 파일", new Runnable() {
            public void run() {
                doRecent();
            }
        }), keyLp());
        if (!wide) {
            row.addView(Dos.key(this, bigActive ? "반씩 보기" : "1칸 크게", new Runnable() {
                public void run() {
                    bigActive = !bigActive;
                    savePrefs();
                    buildUi();
                    setMsg(bigActive ? "활성 패널을 크게 봅니다" : "두 패널을 같은 크기로 봅니다");
                }
            }), keyLp());
        }
        return row;
    }

    private View buildModeBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setPadding(0, Dos.dp(this, 3), 0, 0);

        row.addView(Dos.toggle(this, "테마 " + Dos.themeName(), blackTheme, new Runnable() {
            public void run() {
                toggleTheme();
            }
        }), keyLp());
        row.addView(Dos.toggle(this, "키보드 " + (keyboardOn ? "ON" : "OFF"), keyboardOn, new Runnable() {
            public void run() {
                toggleKeyboard();
            }
        }), keyLp());
        row.addView(Dos.toggle(this, "노트북 " + (laptopMode() ? "ON" : "OFF"), laptopMode(), new Runnable() {
            public void run() {
                toggleLaptop();
            }
        }), keyLp());
        return row;
    }

    private void toggleTheme() {
        blackTheme = !blackTheme;
        savePrefs();
        buildUi();
        setMsg(blackTheme
                ? "테마: 블랙 — OLED 리얼 블랙(#0A0C10) + 시안·앰버"
                : "테마: 파랑 — MDIR 코발트 블루(#0000AA)");
    }

    private void toggleKeyboard() {
        keyboardOn = !keyboardOn;
        savePrefs();
        buildUi();
        setMsg(keyboardOn
                ? "2줄 베이지 키보드를 화면 아래에 도킹했습니다 (Tab·Space·F2~F9·ZIP)"
                : "도킹 키보드를 껐습니다 — 도스 기능키 줄을 씁니다");
    }

    private void toggleLaptop() {
        laptopManual = !laptopManual;
        savePrefs();
        buildUi();
        setMsg(laptopMode()
                ? "노트북 모드 — 위 절반 2패널, 아래 절반 6행 풀 키보드"
                : (halfFold ? "반접힘 감지 중이라 노트북 모드는 그대로입니다" : "노트북 모드를 껐습니다"));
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

    private View buildPermBar() {
        LinearLayout row = new LinearLayout(this);
        row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);
        row.setPadding(0, Dos.dp(this, 3), 0, 0);

        TextView warn = Dos.label(this, "! 모든 파일 접근 권한이 꺼져 있습니다", Dos.YELLOW, 11f);
        row.addView(warn, lp(-2, -2, 0));

        TextView btn = Dos.key(this, "모든 파일 권한 켜기", new Runnable() {
            public void run() {
                openAllFilesSettings();
            }
        });
        LinearLayout.LayoutParams plp = new LinearLayout.LayoutParams(-2, -2);
        plp.leftMargin = Dos.dp(MainActivity.this, 6);
        row.addView(btn, plp);
        return row;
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
        if (p.recentMode) {
            // 최근 파일 목록은 사용자가 다시 누를 때만 새로 훑는다.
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
        if (statusInfo == null) return;
        Panel a = panels[0];
        Panel b = panels[1];
        String sort = sortName() + (sortDesc ? "\u25BC" : "\u25B2");
        statusInfo.setText("A " + countText(a) + "  B " + countText(b)
                + "  |  " + sort + (showHidden ? " 숨김ON" : "")
                + "  |  테마 " + Dos.themeName()
                + "  |  여유 " + Dos.freeSpace(panels[active].path));
    }

    private String countText(Panel p) {
        String s = String.valueOf(p.count());
        if (p.marks.size() > 0) s += "(선택" + p.marks.size() + ")";
        if (p.recentMode) s = "최근" + s;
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
        updateBadge();
        updateInfo();
    }

    private void switchActive() {
        setActive(1 - active);
        setMsg("패널 " + (active == 0 ? "A" : "B") + " 활성 — " + cur().path
                + (cur().recentMode ? "  [최근 파일]" : ""));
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
        int rows = views[active] == null ? 10 : views[active].visibleRows();
        p.page(d, rows);
        if (views[active] != null) views[active].ensureCursorVisible();
        updateInfo();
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
        p.path = path;
        p.searchMode = false;
        p.searchPattern = "";
        p.recentMode = false;
        p.cursor = 0;
        p.top = 0;
        p.marks.clear();
        loadPanel(i);
        setMsg((i == 0 ? "A" : "B") + ": " + p.path);
    }

    private void goParent() {
        Panel p = cur();
        if (p.recentMode) {
            p.recentMode = false;
            loadPanel(active);
            setMsg("최근 파일 목록을 닫았습니다");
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
        Panel.Row r = p.current();
        if (r == null) return;
        if (p.recentMode) {
            if (r.isDir) {
                navigate(i, r.fullPath);
            } else {
                viewFile(r.fullPath);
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
            viewFile(r.fullPath);
        }
    }

    private static String nameOf(String path) {
        int i = path.lastIndexOf('/');
        return i < 0 ? path : path.substring(i + 1);
    }

    private void viewFile(String path) {
        String ext = "";
        int dot = path.lastIndexOf('.');
        if (dot >= 0 && dot > path.lastIndexOf('/')) ext = path.substring(dot + 1).toLowerCase();
        if (ext.equals("zip")) {
            zipDialog(path);
            return;
        }
        Intent it = new Intent(this, ViewerActivity.class);
        it.putExtra("path", path);
        startActivity(it);
    }

    // ────────────────────────────────────────────── [최근 파일]

    private void doRecent() {
        final int idx = active;
        final DosDialog busy = DosDialog.show(this, stage, "[최근 파일]",
                new String[]{
                        "사용자 폴더에서 최근에 고친 파일을 찾는 중...",
                        ROOT_PATH,
                        "Android/data · Android/obb · 숨김 폴더는 건너뜁니다.",
                }, null, null, null);
        new Thread(new Runnable() {
            public void run() {
                final String json = MdirCore.recentFiles(ROOT_PATH, 60);
                runOnUiThread(new Runnable() {
                    public void run() {
                        busy.dismiss();
                        applyRecent(idx, json);
                    }
                });
            }
        }).start();
    }

    private void applyRecent(int idx, String json) {
        try {
            JSONObject o = new JSONObject(json);
            if (!o.optBoolean("ok", false)) {
                setMsg("최근 파일을 읽지 못했습니다: " + o.optString("err"));
                return;
            }
            Panel p = panels[idx];
            p.rows.clear();
            p.marks.clear();
            p.searchMode = false;
            p.searchPattern = "";
            p.recentMode = true;
            JSONArray arr = o.optJSONArray("items");
            int n = arr == null ? 0 : arr.length();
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
                p.rows.add(r);
            }
            p.cursor = 0;
            p.top = 0;
            if (views[idx] != null) {
                views[idx].setPanel(p, idx == active);
                views[idx].ensureCursorVisible();
            }
            setMsg("[최근 파일] " + n + "개 — 최근에 고친 순 (F3 보기 · F5/F6 반대편으로"
                    + (o.optBoolean("truncated", false) ? " · 훑는 도중 멈춤)" : ")"));
            updateInfo();
        } catch (Exception e) {
            setMsg("최근 파일 목록을 읽지 못했습니다: " + e.getMessage());
        }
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
            moveCursor(-1);
            hangul.reset();
        } else if ("DOWN".equals(token)) {
            moveCursor(1);
            hangul.reset();
        } else if ("LEFT".equals(token)) {
            setActive(0);
            setMsg("패널 A 활성 — " + cur().path);
        } else if ("RIGHT".equals(token)) {
            setActive(1);
            setMsg("패널 B 활성 — " + cur().path);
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
        if (p.recentMode) {
            p.recentMode = false;
            loadPanel(active);
            setMsg("최근 파일 목록을 닫았습니다");
        } else if (p.searchMode) {
            p.searchMode = false;
            loadPanel(active);
            setMsg("검색 결과를 닫았습니다");
        } else {
            setMsg("Esc — 창을 닫거나 [..] 로 상위 폴더 (베이지 키보드)");
        }
    }

    private void help() {
        setMsg("키: ▲▼ 커서 · PgUp/PgDn 페이지 · Tab 패널 · Space 선택 · Enter 열기 · F2 이름 · F3 보기 · F5 복사 · F6 이동 · F7 새폴더 · F8 삭제 · F9 찾기 · ZIP · F10 정렬 · 최근파일");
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
        String title = (copy ? "F5 복사" : "F6 이동") + " — MDIR 방식";
        StringBuilder names = new StringBuilder();
        for (int i = 0; i < targets.size() && i < 6; i++) {
            if (i > 0) names.append(", ");
            names.append(nameOf(targets.get(i)));
        }
        if (targets.size() > 6) names.append(" ...");
        String[] lines = new String[]{
                "출발: " + src.path + (src.recentMode ? "  [최근 파일]" : ""),
                "   \u2192 " + names + " (" + targets.size() + "개" + (src.marks.isEmpty() ? ", 커서 항목" : ", 선택") + ")",
                "도착: " + dst.path + "   (반대편 패널)",
                "같은 이름이 있으면 덮어씁니다.",
        };
        final String[] srcCopy = targets.toArray(new String[0]);
        dialog = DosDialog.show(this, stage, title, lines, null,
                new String[]{copy ? "복사 실행" : "이동 실행", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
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

    // ────────────────────────────────────────────── F2 / F7 / F8

    private void doRename() {
        final Panel p = cur();
        final Panel.Row r = p.current();
        if (r == null || r.parent) {
            setMsg("이름을 바꿀 항목이 없습니다");
            return;
        }
        dialog = DosDialog.show(this, stage, "F2 이름 바꾸기",
                new String[]{"현재: " + r.name, "새 이름을 입력하세요."},
                r.name, new String[]{"이름 바꾸기", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        if (index != 0 || input == null) return;
                        final String path = r.fullPath;
                        final String name = input.trim();
                        if (name.isEmpty() || name.equals(r.name)) {
                            setMsg("이름이 바뀌지 않았습니다");
                            return;
                        }
                        runBg("이름 바꾸기", new Callable<String>() {
                            @Override
                            public String call() {
                                return MdirCore.renameItem(path, name);
                            }
                        });
                    }
                });
    }

    private void doMkdir() {
        final Panel p = cur();
        final String dir = p.path;
        dialog = DosDialog.show(this, stage, "F7 새 폴더",
                new String[]{"현재: " + dir + (p.recentMode ? "  (최근 파일 목록이 아니라 현재 폴더에 만듭니다)" : "")},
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
            names.append(nameOf(targets.get(i)));
        }
        if (targets.size() > 5) names.append(" ...");
        String[] lines = new String[]{
                "위치: " + p.path,
                "지울 항목: " + names,
                "대상 " + targets.size() + "개 — 폴더는 안의 내용까지 모두 지웁니다.",
                "이 작업은 되돌릴 수 없습니다.",
        };
        final String[] srcCopy = targets.toArray(new String[0]);
        dialog = DosDialog.show(this, stage, "F8 삭제", lines, null,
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
                                return MdirCore.deleteItems(srcCopy);
                            }
                        });
                    }
                });
    }

    // ────────────────────────────────────────────── F3 / F9 / ZIP / 정렬

    private void doView() {
        Panel.Row r = cur().current();
        if (r == null) return;
        if (r.parent || r.isDir) {
            openCursor(active);
            return;
        }
        viewFile(r.fullPath);
    }

    private void doSearch() {
        final Panel p = cur();
        dialog = DosDialog.show(this, stage, "F9 찾기",
                new String[]{"기준 폴더: " + p.path, "이름 일부 또는 *.확장자 로 찾습니다."},
                "*.jpg", new String[]{"찾기", "취소"}, new DosDialog.OnResult() {
                    @Override
                    public void onChoose(int index, String input) {
                        dialog = null;
                        hangul.reset();
                        if (index != 0 || input == null || input.trim().isEmpty()) return;
                        final String rootPath = p.path;
                        final String pat = input.trim();
                        final int idx = active;
                        runBgSearch(idx, rootPath, pat);
                    }
                });
    }

    private void runBgSearch(final int idx, final String rootPath, final String pat) {
        final DosDialog busy = DosDialog.show(this, stage, "F9 찾기",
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
            p.recentMode = false;
            p.searchPattern = pat;
            p.searchRoot = rootPath;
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
        dialog = DosDialog.show(this, stage, "ZIP 압축", lines, null,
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
        dialog = DosDialog.show(this, stage, "ZIP 풀기", lines, null,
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
        dialog = DosDialog.show(this, stage, "정렬 / 보기",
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
        final DosDialog busy = DosDialog.show(this, stage, label,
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
                        }
                        loadBoth();
                    }
                });
            }
        }).start();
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
                    if (wide) {
                        setActive(0);
                        return true;
                    }
                    break;
                case KeyEvent.KEYCODE_DPAD_RIGHT:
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
        if (dialog != null && dialog.isShowing()) {
            dialog.dismiss();
            dialog = null;
            return;
        }
        Panel p = cur();
        if (p.recentMode) {
            p.recentMode = false;
            loadPanel(active);
            setMsg("최근 파일 목록을 닫았습니다");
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
}
