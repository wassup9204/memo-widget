package com.wassup.memowidget;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.Intent;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.provider.Settings;
import android.text.Editable;
import android.text.InputType;
import android.text.TextUtils;
import android.text.TextWatcher;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.Window;
import android.view.inputmethod.InputMethodManager;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.function.Consumer;

/** 메모 붙여넣기 → 정리 → 할 일 / 완료 목록. 화면은 코드로 그림. */
public class MainActivity extends Activity {
    // 색: 휴대폰 다크 모드 설정에 따라 onCreate에서 정함
    int BG, PAPER, INK, MUTE, LINE, TEAL, CLARET, TSOFT, SOFT, HINT, ON_INK, VIOLET, VSOFT;
    static final int WHITE = 0xFFFFFFFF;

    private void initColors() {
        boolean dark = (getResources().getConfiguration().uiMode
                & android.content.res.Configuration.UI_MODE_NIGHT_MASK)
                == android.content.res.Configuration.UI_MODE_NIGHT_YES;
        if (dark) {
            BG = 0xFF121214; PAPER = 0xFF1F1F22; INK = 0xFFF2EEEC; MUTE = 0xFFA39C9A; LINE = 0xFF35353B;
            TEAL = 0xFF2A9BA5; CLARET = 0xFFD63D68; TSOFT = 0xFF16333A; SOFT = 0xFF3B2129;
            HINT = 0xFF6F6A6A; ON_INK = 0xFF121214; VIOLET = 0xFF9D8CFF; VSOFT = 0xFF26223D;
        } else {
            BG = 0xFFFBEFEA; PAPER = 0xFFFFFFFF; INK = 0xFF1A1817; MUTE = 0xFF6E625C; LINE = 0xFFECD8CF;
            TEAL = 0xFF0D7680; CLARET = 0xFF990F3D; TSOFT = 0xFFDFF0F0; SOFT = 0xFFFFE3DC;
            HINT = 0xFFA89D97; ON_INK = 0xFFFFFFFF; VIOLET = 0xFF5B45B0; VSOFT = 0xFFEDE8FF;
        }
    }

    private List<Task> tasks = new ArrayList<>();
    private final List<Task> drafts = new ArrayList<>();
    private String editId = null, query = "", detailId = null;
    /** 목록 탭: 0 일정, 1 할 일, 2 완료 */
    private int tab = 0;
    /** 완료 탭 거르기: 0 전체, 1 일정, 2 할 일 */
    private int doneFilter = 0;
    /** 입력칸: false 일정 메모 붙여넣기, true 할 일 */
    private boolean todoMode = false;

    private ScrollView scroll;
    private EditText memo;
    private LinearLayout draftBox, listBox;
    private TextView stats;
    private Button tabSched, tabTodo, tabDone, backBtn, modeSched, modeTodo;
    private Button[] doneChips = new Button[3];
    private LinearLayout memoPane, todoPane, doneFilterRow;
    private EditText todoInput;
    private CheckBox todoUrgent;
    private LinearLayout syncBox;
    private View inputBox, tabsRow, searchBox;
    private LinearLayout updateBar;
    private TextView updateText, versionText;
    private Button updateBtn;
    private Updater.Info latest;
    private long lastCheck = 0;
    private boolean installing = false;
    private boolean pendingNote = false;

    private boolean crashMode = false;

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        // 지난번에 꺼졌으면, 화면을 그리기 전에 원인부터 보여줌 (화면 그리기에서 꺼지는 경우에도 볼 수 있게)
        String crash = getSharedPreferences(App.PREF, Context.MODE_PRIVATE).getString("last", null);
        if (crash != null) {
            crashMode = true;
            showCrashScreen(crash);
            return;
        }
        initColors();
        Window w = getWindow();
        w.setStatusBarColor(BG);
        w.setNavigationBarColor(BG);
        if (INK != 0xFFF2EEEC) w.getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
        buildUi();
        tasks = Store.load(this);
        handleIntent(getIntent());
        render();
    }

    private void showCrashScreen(String text) {
        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(40, 80, 40, 40);
        TextView h = new TextView(this);
        h.setText("앱이 꺼진 원인을 기록했어요\n아래 '복사하기'를 눌러 Claude에게 보내 주세요.");
        h.setTextSize(18);
        box.addView(h);
        LinearLayout row = new LinearLayout(this);
        Button copy = new Button(this);
        copy.setText("복사하기");
        Button go = new Button(this);
        go.setText("기록 지우고 앱 열기");
        row.addView(copy);
        row.addView(go);
        box.addView(row);
        TextView t = new TextView(this);
        t.setText(text);
        t.setTextSize(11);
        t.setTextIsSelectable(true);
        ScrollView sv = new ScrollView(this);
        sv.addView(t);
        box.addView(sv);
        setContentView(box);
        copy.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("오류 기록", text));
            Toast.makeText(this, "복사했어요. Claude에게 붙여넣어 보내 주세요", Toast.LENGTH_LONG).show();
        });
        go.setOnClickListener(v -> {
            getSharedPreferences(App.PREF, Context.MODE_PRIVATE).edit().remove("last").commit();
            recreate();
        });
    }


    @Override
    protected void onResume() {
        super.onResume();
        if (crashMode) return;
        reload(); // 위젯에서 완료한 것 반영
        render();
        MemoWidget.updateAll(this); // 앱을 열 때마다 위젯도 다시 연결·갱신
        // 다른 기기(PC)에서 바뀐 내용 받아오기
        Sync.listener = () -> { reload(); render(); renderSync(); };
        try {
            if (Sync.loggedIn(this)) {
                Sync.schedule(this);
                Sync.syncAsync(this);
            }
        } catch (Throwable e) {
            toast("동기화 예약 실패: " + e.getMessage());
        }
        renderSync();
        if (System.currentTimeMillis() - lastCheck > 10 * 60 * 1000) checkUpdate(false);
    }

    // ---------------- PC와 동기화 ----------------

    private void renderSync() {
        if (syncBox == null) return;
        syncBox.removeAllViews();
        syncBox.addView(tv("PC와 같이 쓰기 (동기화)", 16, INK, true));
        if (!Config.ready()) {
            TextView x = tv("준비 중이에요. 다음 업데이트부터 쓸 수 있어요.", 14, MUTE, false);
            x.setPadding(0, dp(6), 0, 0);
            syncBox.addView(x);
            return;
        }
        if (Sync.loggedIn(this)) {
            long last = Sync.lastSync(this);
            String err = Sync.lastError(this);
            TextView st = tv(Sync.email(this) + "\n" + (last == 0 ? "아직 동기화 전" : "마지막 동기화: " + when(last))
                    + (err.isEmpty() ? "" : "\n⚠ " + err), 14, err.isEmpty() ? MUTE : CLARET, false);
            st.setPadding(0, dp(6), 0, dp(8));
            syncBox.addView(st);
            LinearLayout r = hbox();
            Button now = btn("지금 동기화", TEAL, WHITE);
            Button out = btn("로그아웃", PAPER, INK);
            r.addView(now, weight(0));
            r.addView(out, weight(dp(6)));
            syncBox.addView(r);
            now.setOnClickListener(v -> {
                now.setEnabled(false);
                now.setText("동기화 중…");
                new Thread(() -> {
                    String e2 = null;
                    try {
                        Sync.syncNow(getApplicationContext());
                    } catch (Exception e) {
                        e2 = e.getMessage();
                    }
                    final String fe = e2;
                    runOnUiThread(() -> {
                        reload();
                        render();
                        renderSync();
                        MemoWidget.updateAll(this);
                        toast(fe == null ? "동기화했어요" : "동기화 실패: " + fe);
                    });
                }).start();
            });
            out.setOnClickListener(v -> new AlertDialog.Builder(this)
                    .setMessage("로그아웃할까요? 휴대폰에 있는 메모는 그대로 남고, PC와 동기화만 멈춰요.")
                    .setPositiveButton("로그아웃", (d, w) -> { Sync.signOut(this); renderSync(); })
                    .setNegativeButton("취소", null)
                    .show());
            return;
        }
        TextView ex = tv("PC 웹페이지와 같은 계정으로 로그인하면 메모 목록이 자동으로 맞춰져요. 처음이면 이메일과 비밀번호(6자 이상)를 정하고 '처음이면 가입'을 누르세요.", 14, MUTE, false);
        ex.setPadding(0, dp(6), 0, dp(8));
        syncBox.addView(ex);
        EditText em = input(Sync.email(this), "이메일");
        em.setSingleLine(true);
        em.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS);
        syncBox.addView(em, lp(-1, -2, 0, 0, 0, dp(6)));
        EditText pw = input("", "비밀번호");
        pw.setSingleLine(true);
        pw.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        syncBox.addView(pw, lp(-1, -2, 0, 0, 0, dp(8)));
        LinearLayout r = hbox();
        Button in = btn("로그인", TEAL, WHITE);
        Button up = btn("처음이면 가입", PAPER, INK);
        r.addView(in, weight(0));
        r.addView(up, weight(dp(6)));
        syncBox.addView(r);
        View.OnClickListener go = v -> {
            boolean signUp = v == up;
            String e1 = em.getText().toString().trim(), p1 = pw.getText().toString();
            if (e1.isEmpty() || p1.isEmpty()) {
                toast("이메일과 비밀번호를 입력해 주세요");
                return;
            }
            in.setEnabled(false);
            up.setEnabled(false);
            toast(signUp ? "가입하는 중…" : "로그인하는 중…");
            new Thread(() -> {
                String err = null;
                try {
                    Sync.signIn(getApplicationContext(), e1, p1, signUp);
                    Sync.syncNow(getApplicationContext());
                } catch (Exception e) {
                    err = e.getMessage();
                }
                final String fe = err;
                runOnUiThread(() -> {
                    in.setEnabled(true);
                    up.setEnabled(true);
                    reload();
                    render();
                    renderSync();
                    MemoWidget.updateAll(this);
                    toast(fe == null ? "연결됐어요! 이제 PC와 목록이 맞춰져요" : fe);
                });
            }).start();
        };
        in.setOnClickListener(go);
        up.setOnClickListener(go);
    }

    // ---------------- 업데이트 ----------------

    private void checkUpdate(boolean manual) {
        lastCheck = System.currentTimeMillis();
        if (manual) toast("새 버전을 확인하는 중…");
        new Thread(() -> {
            Updater.Info info = Updater.fetchLatest();
            runOnUiThread(() -> {
                int cur = Updater.currentBuild(this);
                if (info != null && info.build > cur) {
                    latest = info;
                    updateText.setText("새 버전 v1." + info.build + "이 나왔어요 (지금 v1." + cur + ")");
                    updateBar.setVisibility(View.VISIBLE);
                } else {
                    updateBar.setVisibility(View.GONE);
                    if (manual) toast(info == null ? "확인하지 못했어요. 인터넷 연결을 확인해 주세요." : "최신 버전이에요 (v1." + cur + ")");
                }
            });
        }).start();
    }

    private void startUpdate() {
        if (latest == null || installing) return;
        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
            new AlertDialog.Builder(this)
                    .setTitle("처음 한 번만 허용이 필요해요")
                    .setMessage("다음 화면에서 '이 출처 허용'을 켜고 뒤로 돌아온 다음, 업데이트를 다시 눌러 주세요.")
                    .setPositiveButton("허용하러 가기", (d, w) -> startActivity(new Intent(
                            Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:" + getPackageName()))))
                    .setNegativeButton("취소", null)
                    .show();
            return;
        }
        installing = true;
        updateBtn.setText("받는 중…");
        updateBtn.setEnabled(false);
        final String url = latest.url;
        new Thread(() -> {
            String err = null;
            try {
                Updater.install(getApplicationContext(), url);
            } catch (Exception e) {
                err = e.getMessage();
            }
            final String fe = err;
            runOnUiThread(() -> {
                installing = false;
                updateBtn.setEnabled(true);
                updateBtn.setText("업데이트");
                if (fe != null) toast("업데이트 실패: " + fe);
            });
        }).start();
    }

    @Override
    protected void onNewIntent(Intent i) {
        super.onNewIntent(i);
        if (crashMode) return;
        setIntent(i);
        handleIntent(i);
        render();
    }

    private void handleIntent(Intent i) {
        if (i == null) return;
        if (Intent.ACTION_SEND.equals(i.getAction())) {
            String text = i.getStringExtra(Intent.EXTRA_TEXT);
            if (text != null) {
                setMode(false);
                memo.setText(text);
                parseMemo();
            }
        }
        String f = i.getStringExtra("focus");
        if (f != null) {
            detailId = f;          // 위젯에서 메모를 누름 → 그 메모 화면
            pendingNote = i.getBooleanExtra("addNote", false); // 위젯의 '메모' 버튼
            i.removeExtra("addNote");
        } else if (i.hasExtra("tab")) {
            detailId = null;       // 위젯의 빈칸 → 앱 목록 (위젯에서 보던 탭)
            tab = i.getIntExtra("tab", 0);
            setMode(tab == 1);
            i.removeExtra("tab");
            scroll.post(() -> scroll.scrollTo(0, 0));
        } else if (i.getBooleanExtra("compose", false)) {
            detailId = null;       // 위젯의 + → 입력칸 (탭에 따라 일정/할 일)
            boolean todo = i.getBooleanExtra("todo", false);
            setMode(todo);
            tab = todo ? 1 : 0;
            final EditText target = todo ? todoInput : memo;
            scroll.post(() -> {
                scroll.scrollTo(0, 0);
                target.requestFocus();
                InputMethodManager im = (InputMethodManager) getSystemService(Context.INPUT_METHOD_SERVICE);
                im.showSoftInput(target, InputMethodManager.SHOW_IMPLICIT);
            });
        }
    }

    @Override
    public void onBackPressed() {
        if (crashMode) { super.onBackPressed(); return; }
        if (detailId != null) {
            detailId = null;
            render();
            return;
        }
        super.onBackPressed();
    }

    // ---------------- 화면 구성 ----------------

    private void buildUi() {
        scroll = new ScrollView(this);
        scroll.setBackgroundColor(BG);
        scroll.setFillViewport(true);
        LinearLayout root = vbox();
        root.setPadding(dp(16), dp(20), dp(16), dp(48));
        scroll.addView(root);
        setContentView(scroll);

        root.addView(tv("일정 수정 메모함", 28, INK, true));
        stats = tv("", 14, MUTE, false);
        stats.setPadding(0, dp(4), 0, dp(14));
        root.addView(stats);
        updateBar = hbox();
        updateBar.setGravity(Gravity.CENTER_VERTICAL);
        updateBar.setBackground(round(SOFT, CLARET, 14));
        updateBar.setPadding(dp(14), dp(10), dp(10), dp(10));
        updateText = tv("", 15, INK, true);
        updateBar.addView(updateText, new LinearLayout.LayoutParams(0, -2, 1));
        updateBtn = btn("업데이트", CLARET, WHITE);
        updateBtn.setOnClickListener(v -> startUpdate());
        updateBar.addView(updateBtn, lp(-2, -2, dp(8), 0, 0, 0));
        updateBar.setVisibility(View.GONE);
        root.addView(updateBar, lp(-1, -2, 0, 0, 0, dp(12)));

        backBtn = btn("← 전체 목록으로", PAPER, INK);
        backBtn.setOnClickListener(v -> { detailId = null; render(); });
        root.addView(backBtn, lp(-1, -2, 0, 0, 0, dp(12)));

        LinearLayout box = card(PAPER, LINE);
        inputBox = box;
        root.addView(box, lp(-1, -2, 0, 0, 0, dp(16)));
        LinearLayout modes = hbox();
        modeSched = btn("일정 메모", INK, ON_INK);
        modeTodo = btn("할 일", PAPER, INK);
        modes.addView(modeSched, weight(0));
        modes.addView(modeTodo, weight(dp(6)));
        box.addView(modes, lp(-1, -2, 0, 0, 0, dp(10)));
        modeSched.setOnClickListener(v -> setMode(false));
        modeTodo.setOnClickListener(v -> setMode(true));

        // 할 일 입력: 한 줄 적고 추가
        todoPane = vbox();
        LinearLayout trow = hbox();
        trow.setGravity(Gravity.CENTER_VERTICAL);
        todoInput = input("", "할 일 입력 (예: 견적서 보내기)");
        todoInput.setSingleLine(true);
        todoInput.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_DONE);
        trow.addView(todoInput, new LinearLayout.LayoutParams(0, -2, 1));
        Button tadd = btn("추가", VIOLET, WHITE);
        trow.addView(tadd, lp(-2, -2, dp(6), 0, 0, 0));
        todoPane.addView(trow);
        todoUrgent = new CheckBox(this);
        todoUrgent.setText("긴급 (맨 위에 표시)");
        todoUrgent.setTextSize(15);
        todoUrgent.setTextColor(INK);
        todoPane.addView(todoUrgent, lp(-2, dp(44), 0, dp(4), 0, 0));
        TextView th = tv("적고 추가를 누르면 '할 일' 탭에 쌓여요. 키보드의 완료 버튼으로도 추가돼요.", 13, MUTE, false);
        th.setPadding(0, dp(8), 0, 0);
        todoPane.addView(th);
        box.addView(todoPane);
        tadd.setOnClickListener(v -> addTodo());
        todoInput.setOnEditorActionListener((v, actionId, ev) -> { addTodo(); return true; });

        memoPane = vbox();
        box.addView(memoPane);
        box = memoPane; // 아래 일정 메모 입력 요소는 memoPane 안으로
        box.addView(tv("받은 메모 붙여넣기", 16, INK, true));
        memo = input("", "413-3942(정기1) 유초현장입니다. 검사일정 빨리 잡아주세요 010-2737-7157\n여러 건은 줄을 바꿔 한 번에 넣어도 돼요.");
        memo.setMinLines(3);
        memo.setGravity(Gravity.TOP);
        memo.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        box.addView(memo, lp(-1, -2, 0, dp(8), 0, dp(8)));

        LinearLayout row = hbox();
        Button paste = btn("붙여넣기", PAPER, INK);
        Button parse = btn("정리하기", TEAL, WHITE);
        Button clear = btn("지우기", PAPER, INK);
        row.addView(paste, weight(0));
        row.addView(parse, weight(dp(6)));
        row.addView(clear, weight(dp(6)));
        box.addView(row);
        TextView hint = tv("문자·카톡에서 메모를 길게 눌러 '공유 → 일정 메모'로 보내도 바로 정리돼요.", 13, MUTE, false);
        hint.setPadding(0, dp(8), 0, 0);
        box.addView(hint);
        draftBox = vbox();
        box.addView(draftBox);

        paste.setOnClickListener(v -> {
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            ClipData cd = cm.getPrimaryClip();
            if (cd == null || cd.getItemCount() == 0) {
                toast("복사된 내용이 없어요");
                return;
            }
            CharSequence s = cd.getItemAt(0).coerceToText(this);
            String cur = memo.getText().toString().trim();
            memo.setText(cur.isEmpty() ? s : cur + "\n" + s);
            parseMemo();
        });
        parse.setOnClickListener(v -> parseMemo());
        clear.setOnClickListener(v -> {
            memo.setText("");
            drafts.clear();
            editId = null;
            renderDrafts();
        });

        LinearLayout tabs = hbox();
        tabSched = btn("일정", INK, ON_INK);
        tabTodo = btn("할 일", PAPER, INK);
        tabDone = btn("완료", PAPER, INK);
        tabs.addView(tabSched, weight(0));
        tabs.addView(tabTodo, weight(dp(6)));
        tabs.addView(tabDone, weight(dp(6)));
        root.addView(tabs, lp(-1, -2, 0, 0, 0, dp(10)));
        tabsRow = tabs;
        tabSched.setOnClickListener(v -> { tab = 0; setMode(false); render(); });
        tabTodo.setOnClickListener(v -> { tab = 1; setMode(true); render(); });
        tabDone.setOnClickListener(v -> { tab = 2; render(); });

        doneFilterRow = hbox();
        String[] fl = {"전체", "일정", "할 일"};
        for (int k = 0; k < 3; k++) {
            final int idx = k;
            doneChips[k] = btn(fl[k], PAPER, INK);
            doneChips[k].setTextSize(14);
            doneChips[k].setMinHeight(dp(38));
            doneChips[k].setMinimumHeight(dp(38));
            doneChips[k].setOnClickListener(v -> { doneFilter = idx; render(); });
            doneFilterRow.addView(doneChips[k], weight(k == 0 ? 0 : dp(6)));
        }
        root.addView(doneFilterRow, lp(-1, -2, 0, 0, 0, dp(10)));

        EditText search = input("", "검색 (관리번호, 건물명, 연락처, 할 일, 메모)");
        search.setSingleLine(true);
        search.addTextChangedListener(new Watcher(s -> { query = s.trim(); render(); }));
        root.addView(search, lp(-1, -2, 0, 0, 0, dp(12)));
        searchBox = search;

        listBox = vbox();
        root.addView(listBox);

        syncBox = card(PAPER, LINE);
        root.addView(syncBox, lp(-1, -2, 0, dp(24), 0, 0));

        versionText = tv("일정 메모 v1." + Updater.currentBuild(this) + " · 업데이트 확인", 13, MUTE, false);
        versionText.setGravity(Gravity.CENTER);
        versionText.setPadding(0, dp(20), 0, dp(8));
        versionText.setOnClickListener(v -> checkUpdate(true));
        root.addView(versionText, lp(-1, -2, 0, 0, 0, 0));
    }

    /** 저장된 목록을 다시 불러오되, 이미 화면에 있는 항목은 같은 객체를 유지(내용만 갱신). */
    private void reload() {
        java.util.Map<String, Task> cur = new java.util.HashMap<>();
        for (Task t : tasks) cur.put(t.id, t);
        List<Task> out = new ArrayList<>();
        for (Task f : Store.load(this)) {
            Task e = cur.get(f.id);
            if (e != null) {
                e.copyFrom(f);
                out.add(e);
            } else {
                out.add(f);
            }
        }
        tasks = out;
    }

    // ---------------- 입력 모드 / 할 일 ----------------

    private void setMode(boolean todo) {
        todoMode = todo;
        if (memoPane == null) return;
        memoPane.setVisibility(todo ? View.GONE : View.VISIBLE);
        todoPane.setVisibility(todo ? View.VISIBLE : View.GONE);
        modeSched.setBackground(round(todo ? PAPER : INK, todo ? LINE : INK, 10));
        modeSched.setTextColor(todo ? INK : ON_INK);
        modeTodo.setBackground(round(todo ? VIOLET : PAPER, todo ? VIOLET : LINE, 10));
        modeTodo.setTextColor(todo ? WHITE : INK);
    }

    private void addTodo() {
        String s = todoInput.getText().toString().trim();
        if (s.isEmpty()) {
            toast("할 일을 입력해 주세요");
            return;
        }
        Task t = new Task();
        t.id = UUID.randomUUID().toString();
        t.cat = "todo";
        t.title = s;
        t.type = "할 일";
        t.urgent = todoUrgent.isChecked();
        t.created = System.currentTimeMillis();
        tasks.add(t);
        todoInput.setText("");
        todoUrgent.setChecked(false);
        tab = 1;
        save();
        toast("할 일에 추가했어요");
    }

    private void editTodoDialog(Task t) {
        LinearLayout wrap = vbox();
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        EditText e = input(t.title, "");
        e.setSelection(e.getText().length());
        wrap.addView(e);
        CheckBox ub = new CheckBox(this);
        ub.setText("긴급 (맨 위에 표시)");
        ub.setTextSize(15);
        ub.setTextColor(INK);
        ub.setChecked(t.urgent);
        wrap.addView(ub, lp(-2, dp(44), 0, dp(6), 0, 0));
        new AlertDialog.Builder(this)
                .setTitle("할 일 수정")
                .setView(wrap)
                .setPositiveButton("저장", (d, w) -> {
                    String s2 = e.getText().toString().trim();
                    if (s2.isEmpty()) return;
                    t.title = s2;
                    t.urgent = ub.isChecked();
                    save();
                    toast("수정했어요");
                })
                .setNegativeButton("취소", null)
                .show();
        e.requestFocus();
    }

    // ---------------- 메모 정리 (초안) ----------------

    private void parseMemo() {
        List<String> parts = MemoParser.split(memo.getText().toString());
        if (parts.isEmpty()) {
            toast("메모를 붙여넣어 주세요");
            return;
        }
        editId = null;
        drafts.clear();
        for (String p : parts) drafts.add(MemoParser.parse(p));
        renderDrafts();
    }

    private void renderDrafts() {
        draftBox.removeAllViews();
        for (int i = 0; i < drafts.size(); i++) draftBox.addView(draftCard(drafts.get(i)), lp(-1, -2, 0, dp(12), 0, 0));
        if (drafts.size() > 1 && editId == null) {
            Button all = btn(drafts.size() + "건 모두 추가", TEAL, WHITE);
            all.setOnClickListener(v -> {
                int n = drafts.size();
                for (Task d : drafts) addTask(d);
                drafts.clear();
                memo.setText("");
                renderDrafts();
                save();
                toast(n + "건 추가했어요");
            });
            draftBox.addView(all, lp(-1, -2, 0, dp(12), 0, 0));
        }
    }

    private View draftCard(Task d) {
        LinearLayout c = card(d.urgent ? SOFT : TSOFT, d.urgent ? CLARET : TEAL);
        TextView raw = tv(d.raw, 13, MUTE, false);
        c.addView(raw);

        field(c, "관리번호", d.mgmt, s -> d.mgmt = s);
        field(c, "건물명 (메모에 없으면 전산 조회 후 입력)", d.building, s -> d.building = s);
        field(c, "연락처", d.phone, s -> d.phone = s);
        field(c, "검사구분", d.kind, s -> d.kind = s);

        TextView tl = tv("요청 내용", 13, MUTE, false);
        tl.setPadding(0, dp(8), 0, dp(2));
        c.addView(tl);
        Spinner sp = new Spinner(this);
        ArrayAdapter<String> ad = new ArrayAdapter<>(this, android.R.layout.simple_spinner_dropdown_item, MemoParser.TYPES);
        sp.setAdapter(ad);
        for (int i = 0; i < MemoParser.TYPES.length; i++) if (MemoParser.TYPES[i].equals(d.type)) sp.setSelection(i);
        sp.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) { d.type = MemoParser.TYPES[pos]; }
            @Override public void onNothingSelected(AdapterView<?> p) {}
        });
        sp.setBackground(round(PAPER, LINE, 10));
        c.addView(sp, lp(-1, dp(48), 0, 0, 0, 0));

        field(c, "희망 일정", d.wish, s -> d.wish = s);
        field(c, "기타사항", d.note, s -> d.note = s);

        CheckBox cb = new CheckBox(this);
        cb.setText("긴급 (유효기간 초과 등 · 맨 위에 표시)");
        cb.setTextSize(15);
        cb.setTextColor(INK);
        cb.setChecked(d.urgent);
        cb.setOnCheckedChangeListener((v, on) -> {
            d.urgent = on;
            c.setBackground(round(on ? SOFT : TSOFT, on ? CLARET : TEAL, 14));
        });
        c.addView(cb, lp(-1, dp(48), 0, dp(4), 0, 0));

        LinearLayout row = hbox();
        Button add = btn(editId != null ? "수정 저장" : "일정에 추가", TEAL, WHITE);
        Button drop = btn("빼기", PAPER, INK);
        row.addView(add, weight(0));
        row.addView(drop, weight(dp(6)));
        c.addView(row, lp(-1, -2, 0, dp(6), 0, 0));

        add.setOnClickListener(v -> {
            if (editId != null) {
                Task t = Store.find(tasks, editId);
                if (t != null) {
                    t.mgmt = d.mgmt.trim(); t.building = d.building.trim(); t.phone = d.phone.trim();
                    t.kind = d.kind.trim(); t.type = d.type; t.wish = d.wish.trim(); t.note = d.note.trim();
                    t.urgent = d.urgent;
                }
                editId = null;
                toast("수정했어요");
            } else {
                addTask(d);
                toast("추가했어요");
            }
            drafts.remove(d);
            if (drafts.isEmpty()) memo.setText("");
            renderDrafts();
            save();
        });
        drop.setOnClickListener(v -> {
            drafts.remove(d);
            if (drafts.isEmpty()) editId = null;
            renderDrafts();
        });
        return c;
    }

    private void addTask(Task d) {
        Task t = d.copy();
        t.id = UUID.randomUUID().toString();
        t.mgmt = t.mgmt.trim(); t.building = t.building.trim(); t.phone = t.phone.trim();
        t.kind = t.kind.trim(); t.wish = t.wish.trim(); t.note = t.note.trim();
        t.created = System.currentTimeMillis();
        t.done = false;
        tasks.add(t);
    }

    private void save() {
        Store.save(this, tasks);
        render();
    }

    // ---------------- 목록 ----------------

    private boolean match(Task t) {
        if (query.isEmpty()) return true;
        StringBuilder nb = new StringBuilder();
        for (Task.Note n : t.notes) nb.append(' ').append(n.text);
        String hay = (t.title + " " + t.mgmt + " " + t.building + " " + t.phone + " " + t.raw + " " + t.result + nb).toLowerCase(Locale.ROOT);
        if (hay.contains(query.toLowerCase(Locale.ROOT))) return true;
        String qd = query.replaceAll("\\D", "");
        return qd.length() >= 3 && t.phone.replaceAll("\\D", "").contains(qd);
    }

    private void render() {
        if (listBox == null) return;
        List<Task> sched = Store.pendingOf(tasks, false), todos = Store.pendingOf(tasks, true), done = Store.done(tasks);
        int urgent = 0, today = 0;
        for (Task t : sched) if (t.urgent) urgent++;
        for (Task t : done) if (isToday(t.doneAt)) today++;
        stats.setText("일정 " + sched.size() + "건 (긴급 " + urgent + ") · 할 일 " + todos.size() + "건 · 오늘 완료 " + today + "건");
        tabSched.setText("일정 " + sched.size());
        tabTodo.setText("할 일 " + todos.size());
        tabDone.setText("완료 " + done.size());
        Button[] tb = {tabSched, tabTodo, tabDone};
        for (int k = 0; k < 3; k++) {
            boolean on = tab == k;
            int bg = on ? (k == 1 ? VIOLET : INK) : PAPER;
            tb[k].setBackground(round(bg, on ? bg : LINE, 10));
            tb[k].setTextColor(on ? (k == 1 ? WHITE : ON_INK) : INK);
        }
        for (int k = 0; k < 3; k++) {
            boolean on = doneFilter == k;
            doneChips[k].setBackground(round(on ? TSOFT : PAPER, on ? TEAL : LINE, 99));
            doneChips[k].setTextColor(on ? TEAL : MUTE);
        }
        setMode(todoMode);

        listBox.removeAllViews();
        Task detail = Store.find(tasks, detailId);
        if (detailId != null && detail == null) detailId = null;
        boolean inDetail = detail != null;
        backBtn.setVisibility(inDetail ? View.VISIBLE : View.GONE);
        inputBox.setVisibility(inDetail ? View.GONE : View.VISIBLE);
        tabsRow.setVisibility(inDetail ? View.GONE : View.VISIBLE);
        doneFilterRow.setVisibility(!inDetail && tab == 2 ? View.VISIBLE : View.GONE);
        searchBox.setVisibility(inDetail ? View.GONE : View.VISIBLE);
        if (inDetail) {
            listBox.addView(detail.isTodo() ? todoCard(detail, true) : taskCard(detail, true), lp(-1, -2, 0, 0, 0, dp(12)));
            if (pendingNote) {
                pendingNote = false;
                final Task dt = detail;
                scroll.post(() -> noteDialog(dt));
            }
            scroll.post(() -> scroll.scrollTo(0, 0));
            return;
        }

        if (tab == 0) {
            int n = 0;
            for (Task t : sched) {
                if (!match(t)) continue;
                listBox.addView(taskCard(t, false), lp(-1, -2, 0, 0, 0, dp(12)));
                n++;
            }
            if (n == 0) listBox.addView(empty(query.isEmpty() ? "처리할 일정 메모가 없어요.\n위에 메모를 붙여넣어 보세요." : "검색 결과가 없어요"));
        } else if (tab == 1) {
            int n = 0;
            for (Task t : todos) {
                if (!match(t)) continue;
                listBox.addView(todoCard(t, false), lp(-1, -2, 0, 0, 0, dp(10)));
                n++;
            }
            if (n == 0) listBox.addView(empty(query.isEmpty() ? "할 일이 없어요.\n위의 '할 일'에서 추가해 보세요." : "검색 결과가 없어요"));
        } else {
            String last = "";
            int n = 0;
            SimpleDateFormat df = new SimpleDateFormat("yyyy.MM.dd (E)", Locale.KOREA);
            for (Task t : done) {
                if (!match(t)) continue;
                if (doneFilter == 1 && t.isTodo()) continue;
                if (doneFilter == 2 && !t.isTodo()) continue;
                String k = df.format(new Date(t.doneAt));
                if (!k.equals(last)) {
                    TextView h = tv(k, 13, MUTE, true);
                    h.setPadding(dp(2), dp(6), 0, dp(8));
                    listBox.addView(h);
                    last = k;
                }
                listBox.addView(t.isTodo() ? todoCard(t, false) : taskCard(t, false), lp(-1, -2, 0, 0, 0, dp(12)));
                n++;
            }
            if (n == 0) listBox.addView(empty(query.isEmpty() ? "완료한 항목이 여기에 쌓여요." : "검색 결과가 없어요"));
        }
    }

    /** 할 일 카드: 왼쪽 동그라미를 누르면 바로 완료. */
    private View todoCard(Task t, boolean full) {
        LinearLayout outer = hbox();
        outer.setBackground(round(PAPER, LINE, 14));
        View strip = new View(this);
        int accent = t.done ? LINE : (t.urgent ? CLARET : VIOLET);
        strip.setBackground(round(accent, accent, 14));
        outer.addView(strip, new LinearLayout.LayoutParams(dp(6), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout c = vbox();
        c.setPadding(dp(10), dp(10), dp(14), dp(10));
        outer.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView check = tv(t.done ? "✓" : "○", 26, t.done ? WHITE : VIOLET, true);
        check.setGravity(Gravity.CENTER);
        if (t.done) check.setBackground(round(VIOLET, VIOLET, 99));
        top.addView(check, new LinearLayout.LayoutParams(dp(44), dp(44)));
        TextView title = tv(t.title, 17, t.done ? MUTE : INK, true);
        if (t.done) title.setPaintFlags(title.getPaintFlags() | android.graphics.Paint.STRIKE_THRU_TEXT_FLAG);
        title.setPadding(dp(8), 0, 0, 0);
        title.setOnClickListener(v -> { if (!full) { detailId = t.id; render(); } });
        top.addView(title, new LinearLayout.LayoutParams(0, -2, 1));
        if (t.urgent) top.addView(tag("긴급", CLARET, WHITE));
        top.addView(tag("할 일", VSOFT, VIOLET));
        c.addView(top);

        TextView when = tv(t.done ? "✓ 완료  " + when(t.doneAt) : "추가  " + when(t.created), 13, t.done ? TEAL : MUTE, t.done);
        when.setPadding(dp(52), 0, 0, 0);
        c.addView(when);

        LinearLayout notes = vbox();
        notes.setPadding(dp(52), 0, 0, 0);
        addNotes(notes, t, full);
        c.addView(notes);

        check.setOnClickListener(v -> {
            if (t.done) {
                t.done = false;
                t.doneAt = 0;
                save();
                toast("할 일로 되돌렸어요");
            } else {
                t.done = true;
                t.doneAt = System.currentTimeMillis();
                save();
                toast("완료! 완료 탭에서 되돌릴 수 있어요");
            }
        });

        LinearLayout acts = hbox();
        acts.setGravity(Gravity.END);
        TextView memoB = smallAct("메모", VIOLET);
        TextView edit = smallAct("수정", TEAL);
        TextView del = smallAct("삭제", CLARET);
        if (!t.done) acts.addView(memoB);
        if (!t.done) acts.addView(edit);
        acts.addView(del);
        c.addView(acts, lp(-1, -2, 0, dp(2), 0, 0));
        memoB.setOnClickListener(v -> noteDialog(t));
        edit.setOnClickListener(v -> editTodoDialog(t));
        del.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage("'" + t.title + "' 할 일을 삭제할까요?")
                .setPositiveButton("삭제", (d, w) -> {
                    tasks.remove(t);
                    save();
                })
                .setNegativeButton("취소", null)
                .show());
        outer.setTag(t.id);
        return outer;
    }

    private View taskCard(Task t, boolean full) {
        int accent = t.done ? LINE : (t.urgent ? CLARET : TEAL);
        LinearLayout outer = hbox();
        outer.setBackground(round(PAPER, LINE, 14));
        View strip = new View(this);
        strip.setBackground(round(accent, accent, 14));
        outer.addView(strip, new LinearLayout.LayoutParams(dp(6), ViewGroup.LayoutParams.MATCH_PARENT));
        LinearLayout c = vbox();
        c.setPadding(dp(14), dp(12), dp(14), dp(12));
        outer.addView(c, new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1));

        LinearLayout top = hbox();
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView mg = tv(t.mgmt.isEmpty() ? "관리번호 미입력" : t.mgmt, t.mgmt.isEmpty() ? 18 : 24, t.mgmt.isEmpty() ? MUTE : INK, true);
        top.addView(mg, new LinearLayout.LayoutParams(0, -2, 1));
        if (t.done) top.addView(tag("일정", TSOFT, TEAL));
        if (t.urgent) top.addView(tag("긴급", CLARET, WHITE));
        top.addView(tag(t.type, TSOFT, TEAL));
        c.addView(top);
        if (t.done) {
            // 완료 시간을 카드 맨 위에 크게
            TextView dt = tv("✓ 완료  " + when(t.doneAt), 15, TEAL, true);
            dt.setBackground(round(TSOFT, TSOFT, 8));
            dt.setPadding(dp(10), dp(4), dp(10), dp(4));
            c.addView(dt, lp(-2, -2, 0, dp(6), 0, dp(2)));
        }
        if (!t.kind.isEmpty()) {
            TextView k = tv(t.kind, 13, MUTE, false);
            c.addView(k);
        }

        TextView bld = t.building.isEmpty()
                ? tv("건물명 미입력 — 전산에서 조회", 15, MUTE, false)
                : tv(t.building, 18, INK, true);
        bld.setPadding(0, dp(4), 0, dp(2));
        c.addView(bld);

        if (!t.phone.isEmpty()) {
            TextView ph = tv(t.phone, 17, TEAL, true);
            ph.setOnClickListener(v -> dial(t));
            c.addView(ph);
        }

        if (t.done) {
            if (!t.result.isEmpty()) c.addView(meta("처리 내용", t.result));
        }
        if (!t.wish.isEmpty()) c.addView(meta("희망 일정", t.wish));
        if (!t.note.isEmpty()) c.addView(meta("기타", t.note));
        c.addView(meta("접수", when(t.created)));

        addNotes(c, t, full);

        TextView raw = tv("원본: " + t.raw, full ? 16 : 13, full ? INK : MUTE, false);
        if (full) raw.setBackground(round(BG, LINE, 10));
        if (full) raw.setPadding(dp(12), dp(10), dp(12), dp(10));
        raw.setMaxLines(full ? 30 : 1);
        raw.setEllipsize(TextUtils.TruncateAt.END);
        if (!full) raw.setPadding(0, dp(6), 0, 0);
        if (!full) raw.setOnClickListener(v -> raw.setMaxLines(raw.getMaxLines() == 1 ? 20 : 1));
        c.addView(raw, lp(-1, -2, 0, full ? dp(10) : 0, 0, 0));

        if (!t.done) {
            LinearLayout r1 = hbox();
            Button done = btn("완료", TEAL, WHITE);
            Button call = btn("전화", PAPER, INK);
            Button note = btn("메모", PAPER, INK);
            r1.addView(done, weight(0));
            r1.addView(note, weight(dp(6)));
            if (!t.phone.isEmpty()) r1.addView(call, weight(dp(6)));
            c.addView(r1, lp(-1, -2, 0, dp(10), 0, 0));
            done.setOnClickListener(v -> completeDialog(t));
            note.setOnClickListener(v -> noteDialog(t));
            call.setOnClickListener(v -> dial(t));
        }
        LinearLayout r2 = hbox();
        Button copy = btn("번호 복사", PAPER, INK);
        Button second = btn(t.done ? "되돌리기" : "수정", PAPER, INK);
        Button del = btn("삭제", PAPER, CLARET);
        r2.addView(copy, weight(0));
        r2.addView(second, weight(dp(6)));
        r2.addView(del, weight(dp(6)));
        c.addView(r2, lp(-1, -2, 0, dp(6), 0, 0));

        copy.setOnClickListener(v -> {
            String s = t.mgmt.isEmpty() ? t.building : t.mgmt;
            ClipboardManager cm = (ClipboardManager) getSystemService(Context.CLIPBOARD_SERVICE);
            cm.setPrimaryClip(ClipData.newPlainText("관리번호", s));
            toast(s + " 복사했어요");
        });
        second.setOnClickListener(v -> {
            if (t.done) {
                t.done = false;
                t.doneAt = 0;
                save();
                toast("할 일로 되돌렸어요");
            } else {
                editId = t.id;
                detailId = null;
                drafts.clear();
                drafts.add(t.copy());
                renderDrafts();
                render();
                scroll.post(() -> scroll.smoothScrollTo(0, 0));
            }
        });
        del.setOnClickListener(v -> new AlertDialog.Builder(this)
                .setMessage((t.mgmt.isEmpty() ? t.building : t.mgmt) + " 메모를 삭제할까요?")
                .setPositiveButton("삭제", (dlg, w) -> {
                    tasks.remove(t);
                    save();
                })
                .setNegativeButton("취소", null)
                .show());
        outer.setTag(t.id);
        return outer;
    }

    /** 통화·진행 기록 남기기. */
    private void noteDialog(Task t) {
        LinearLayout wrap = vbox();
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        EditText e = input("", "예: 내일 오전에 다시 전화 달라고 함");
        e.setMinLines(2);
        e.setGravity(Gravity.TOP);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        wrap.addView(e);

        new AlertDialog.Builder(this)
                .setTitle(t.label() + " 메모")
                .setView(wrap)
                .setPositiveButton("저장", (d, w) -> {
                    String text = e.getText().toString().trim();
                    if (text.isEmpty()) return;
                    {
                        Task.Note n = new Task.Note();
                        n.t = System.currentTimeMillis();
                        n.text = text;
                        t.notes.add(n);
                    }
                    save();
                    toast("메모했어요");
                })
                .setNegativeButton("취소", null)
                .show();
        e.requestFocus();
    }

    /** 남긴 메모 목록 (최근 것이 위), 각각 수정/삭제. */
    private void addNotes(LinearLayout c, Task t, boolean full) {
        if (!t.notes.isEmpty()) {
            TextView h = tv("메모", 13, MUTE, true);
            h.setPadding(0, dp(8), 0, dp(2));
            c.addView(h);
            int shown = 0;
            for (int k = t.notes.size() - 1; k >= 0; k--) {   // 최근 메모가 위로
                if (!full && shown == 2) {
                    TextView more = tv("… 이전 메모 " + (k + 1) + "개 더 보기", 13, TEAL, true);
                    more.setPadding(0, dp(4), 0, 0);
                    more.setOnClickListener(v -> { detailId = t.id; render(); });
                    c.addView(more);
                    break;
                }
                Task.Note n = t.notes.get(k);
                int noteBg = SOFT == 0xFF3B2129 ? 0xFF2A2620 : 0xFFFFF6E0;
                LinearLayout row = vbox();
                row.setBackground(round(noteBg, noteBg, 6));
                row.setPadding(dp(10), dp(6), dp(6), dp(4));
                TextView nt = tv(Task.noteTime(n.t) + "  " + n.text, 15, INK, false);
                row.addView(nt);
                // 메모마다 수정 / 삭제
                LinearLayout acts = hbox();
                acts.setGravity(Gravity.END);
                TextView ed = smallAct("수정", TEAL);
                TextView rm = smallAct("삭제", CLARET);
                acts.addView(ed);
                acts.addView(rm);
                row.addView(acts, lp(-1, -2, 0, 0, 0, 0));
                ed.setOnClickListener(v -> editNoteDialog(t, n));
                rm.setOnClickListener(v -> new AlertDialog.Builder(this)
                        .setMessage("이 메모를 삭제할까요?\n\n" + n.text)
                        .setPositiveButton("삭제", (d, w) -> {
                            t.notes.remove(n);
                            save();
                            toast("메모를 삭제했어요");
                        })
                        .setNegativeButton("취소", null)
                        .show());
                c.addView(row, lp(-1, -2, 0, dp(4), 0, 0));
                shown++;
            }
        }
    }

    private TextView smallAct(String label, int color) {
        TextView x = tv(label, 14, color, true);
        x.setPadding(dp(12), dp(8), dp(12), dp(8));   // 누르기 쉬운 크기
        x.setMinHeight(dp(36));
        return x;
    }

    /** 남긴 메모 고치기. */
    private void editNoteDialog(Task t, Task.Note n) {
        LinearLayout wrap = vbox();
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        EditText e = input(n.text, "");
        e.setMinLines(2);
        e.setGravity(Gravity.TOP);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        e.setSelection(e.getText().length());
        wrap.addView(e);
        new AlertDialog.Builder(this)
                .setTitle("메모 수정")
                .setView(wrap)
                .setPositiveButton("저장", (d, w) -> {
                    String text = e.getText().toString().trim();
                    if (text.isEmpty()) return;
                    n.text = text;
                    save();
                    toast("메모를 수정했어요");
                })
                .setNegativeButton("취소", null)
                .show();
        e.requestFocus();
    }

    private void completeDialog(Task t) {
        EditText e = input("", "처리 내용 (선택) 예: 12/3 10시로 변경");
        LinearLayout wrap = vbox();
        wrap.setPadding(dp(20), dp(8), dp(20), 0);
        wrap.addView(e);
        new AlertDialog.Builder(this)
                .setTitle((t.mgmt.isEmpty() ? t.building : t.mgmt) + " 완료")
                .setView(wrap)
                .setPositiveButton("완료로 옮기기", (d, w) -> {
                    t.result = e.getText().toString().trim();
                    t.done = true;
                    t.doneAt = System.currentTimeMillis();
                    save();
                    toast("완료 목록으로 옮겼어요");
                })
                .setNegativeButton("취소", null)
                .show();
    }

    private void dial(Task t) {
        String d = t.firstPhoneDigits();
        if (d.isEmpty()) return;
        startActivity(new Intent(Intent.ACTION_DIAL, Uri.parse("tel:" + d)));
    }

    // ---------------- 작은 도우미 ----------------

    private boolean isToday(long ms) {
        Calendar a = Calendar.getInstance(), b = Calendar.getInstance();
        b.setTimeInMillis(ms);
        return a.get(Calendar.YEAR) == b.get(Calendar.YEAR) && a.get(Calendar.DAY_OF_YEAR) == b.get(Calendar.DAY_OF_YEAR);
    }

    private String when(long ms) {
        if (ms == 0) return "";
        String t = new SimpleDateFormat("HH:mm", Locale.KOREA).format(new Date(ms));
        return isToday(ms) ? "오늘 " + t : new SimpleDateFormat("M/d", Locale.KOREA).format(new Date(ms)) + " " + t;
    }

    private TextView meta(String k, String v) {
        TextView x = tv(k + "  " + v, 15, INK, false);
        x.setPadding(0, dp(3), 0, 0);
        return x;
    }

    private TextView tag(String s, int bg, int fg) {
        TextView x = tv(s, 12, fg, true);
        x.setBackground(round(bg, bg, 99));
        x.setPadding(dp(8), dp(2), dp(8), dp(2));
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-2, -2);
        p.setMarginStart(dp(6));
        x.setLayoutParams(p);
        return x;
    }

    private TextView empty(String s) {
        TextView x = tv(s, 15, MUTE, false);
        x.setGravity(Gravity.CENTER);
        x.setPadding(0, dp(36), 0, dp(36));
        return x;
    }

    private void field(LinearLayout p, String label, String val, Consumer<String> set) {
        TextView l = tv(label, 13, MUTE, false);
        l.setPadding(0, dp(8), 0, dp(2));
        p.addView(l);
        EditText e = input(val, "");
        e.setSingleLine(true);
        e.addTextChangedListener(new Watcher(set));
        p.addView(e, lp(-1, -2, 0, 0, 0, 0));
    }

    private EditText input(String val, String hint) {
        EditText e = new EditText(this);
        e.setText(val);
        e.setHint(hint);
        e.setTextSize(16);
        e.setTextColor(INK);
        e.setHintTextColor(HINT);
        e.setBackground(round(PAPER, LINE, 10));
        e.setPadding(dp(12), dp(10), dp(12), dp(10));
        return e;
    }

    private TextView tv(String s, float sp, int color, boolean bold) {
        TextView x = new TextView(this);
        x.setText(s);
        x.setTextSize(TypedValue.COMPLEX_UNIT_SP, sp);
        x.setTextColor(color);
        if (bold) x.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        return x;
    }

    private Button btn(String s, int bg, int fg) {
        Button x = new Button(this);
        x.setText(s);
        x.setAllCaps(false);
        x.setTextSize(15);
        x.setTextColor(fg);
        x.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
        x.setBackground(round(bg, bg == PAPER ? LINE : bg, 10));
        x.setMinHeight(dp(46));
        x.setMinimumHeight(dp(46));
        x.setStateListAnimator(null);
        x.setPadding(dp(8), 0, dp(8), 0);
        return x;
    }

    private LinearLayout card(int bg, int stroke) {
        LinearLayout c = vbox();
        c.setBackground(round(bg, stroke, 14));
        c.setPadding(dp(14), dp(14), dp(14), dp(14));
        return c;
    }

    private GradientDrawable round(int bg, int stroke, int radiusDp) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(bg);
        g.setCornerRadius(dp(radiusDp));
        g.setStroke(dp(1), stroke);
        return g;
    }

    private LinearLayout vbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.VERTICAL);
        return l;
    }

    private LinearLayout hbox() {
        LinearLayout l = new LinearLayout(this);
        l.setOrientation(LinearLayout.HORIZONTAL);
        return l;
    }

    private LinearLayout.LayoutParams lp(int w, int h, int l, int t, int r, int b) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(w, h);
        p.setMargins(l, t, r, b);
        return p;
    }

    private LinearLayout.LayoutParams weight(int marginStart) {
        LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1);
        p.setMarginStart(marginStart);
        return p;
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_SHORT).show();
    }

    static class Watcher implements TextWatcher {
        private final Consumer<String> f;
        Watcher(Consumer<String> f) { this.f = f; }
        @Override public void beforeTextChanged(CharSequence s, int a, int b, int c) {}
        @Override public void onTextChanged(CharSequence s, int a, int b, int c) {}
        @Override public void afterTextChanged(Editable s) { f.accept(s.toString()); }
    }
}
