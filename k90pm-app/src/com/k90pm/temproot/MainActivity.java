package com.k90pm.temproot;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;
import android.view.View;
import android.view.WindowManager;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;

import rikka.shizuku.Shizuku;

public class MainActivity extends Activity {
    static final int REQ = 4001;
    static final String MODEL = "25102RKBEC";
    static final String DEVICE = "myron";
    static final String KERNEL = "6.12.69-android16-6-g43b5ab7e247d-abogki561813157-4k";
    static final String SHIZUKU_PKG = "moe.shizuku.privileged.api";

    final Handler ui = new Handler(Looper.getMainLooper());
    final StringBuilder logText = new StringBuilder();

    TextView statusView;
    TextView logView;
    Button runBtn;
    Button openBtn;
    ScrollView scroller;

    volatile IRootService svc;
    Shizuku.UserServiceArgs args;
    volatile boolean busy = false;
    boolean binding = false;
    boolean wantRun = false;
    boolean auto = true;
    final Shizuku.OnRequestPermissionResultListener perm = (code, result) -> {
        if (code != REQ) return;
        if (result == PackageManager.PERMISSION_GRANTED) {
            log("Shizuku permission granted");
            ui.postDelayed(this::attempt, 200);
        } else {
            status("Shizuku permission denied");
        }
    };

    final Shizuku.OnBinderReceivedListener gotBinder = () -> ui.post(this::onBinder);

    final Shizuku.OnBinderDeadListener lostBinder = () -> ui.post(() -> {
        svc = null;
        binding = false;
        log("Shizuku binder dead");
        updateUi();
    });

    final ServiceConnection conn = new ServiceConnection() {
        @Override
        public void onServiceConnected(ComponentName name, IBinder binder) {
            svc = IRootService.Stub.asInterface(binder);
            binding = false;
            log("shell channel connected uid=" + Shizuku.getUid());
            if (wantRun && !busy) startFlow();
        }

        @Override
        public void onServiceDisconnected(ComponentName name) {
            svc = null;
            binding = false;
            log("shell channel disconnected");
        }
    };

    @Override
    protected void onCreate(Bundle b) {
        super.onCreate(b);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setStatusBarColor(Color.rgb(11, 18, 32));
        getWindow().setNavigationBarColor(Color.rgb(11, 18, 32));
        setContentView(buildUi());
        Shizuku.addRequestPermissionResultListener(perm);
        Shizuku.addBinderReceivedListenerSticky(gotBinder);
        Shizuku.addBinderDeadListener(lostBinder);
        ui.postDelayed(this::maybeAuto, 700);
    }

    @Override
    protected void onResume() {
        super.onResume();
        maybeAuto();
    }

    @Override
    protected void onDestroy() {
        Shizuku.removeRequestPermissionResultListener(perm);
        Shizuku.removeBinderReceivedListener(gotBinder);
        Shizuku.removeBinderDeadListener(lostBinder);
        super.onDestroy();
    }
    int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density + 0.5f);
    }

    GradientDrawable bg(int color, int radius, int strokeColor, int strokeWidth) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(radius));
        if (strokeWidth > 0) g.setStroke(dp(strokeWidth), strokeColor);
        return g;
    }

    View buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20), dp(18), dp(20), dp(14));
        root.setBackgroundColor(Color.rgb(11, 18, 32));

        TextView title = new TextView(this);
        title.setText("K90PM 临时 Root");
        title.setTextColor(Color.rgb(230, 247, 255));
        title.setTextSize(27);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        root.addView(title);

        TextView sub = new TextView(this);
        sub.setText("Redmi K90 Pro Max / myron · 仅本次开机有效");
        sub.setTextColor(Color.rgb(130, 160, 185));
        sub.setTextSize(12);
        sub.setPadding(0, dp(4), 0, dp(14));
        root.addView(sub);

        statusView = new TextView(this);
        statusView.setText("检查 Shizuku 状态...");
        statusView.setTextColor(Color.rgb(200, 235, 250));
        statusView.setTextSize(15);
        statusView.setPadding(dp(16), dp(14), dp(16), dp(14));
        statusView.setBackground(bg(Color.rgb(19, 32, 51), 16, Color.rgb(43, 74, 102), 1));
        root.addView(statusView);
        runBtn = new Button(this);
        runBtn.setText("一键获取临时 Root");
        runBtn.setAllCaps(false);
        runBtn.setTextSize(19);
        runBtn.setTextColor(Color.rgb(4, 18, 27));
        runBtn.setTypeface(Typeface.DEFAULT_BOLD);
        runBtn.setBackground(bg(Color.rgb(56, 225, 255), 16, Color.TRANSPARENT, 0));
        runBtn.setOnClickListener(v -> attempt());
        LinearLayout.LayoutParams rlp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(62));
        rlp.topMargin = dp(16);
        root.addView(runBtn, rlp);

        openBtn = new Button(this);
        openBtn.setText("打开 Shizuku");
        openBtn.setAllCaps(false);
        openBtn.setTextSize(13);
        openBtn.setTextColor(Color.rgb(150, 200, 225));
        openBtn.setBackground(bg(Color.rgb(16, 30, 48), 12, Color.rgb(40, 65, 90), 1));
        openBtn.setOnClickListener(v -> openShizuku());
        LinearLayout.LayoutParams olp = new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, dp(44));
        olp.topMargin = dp(8);
        root.addView(openBtn, olp);

        TextView logTitle = new TextView(this);
        logTitle.setText("运行日志");
        logTitle.setTextColor(Color.rgb(120, 150, 175));
        logTitle.setTextSize(12);
        logTitle.setPadding(dp(2), dp(14), 0, dp(6));
        root.addView(logTitle);

        scroller = new ScrollView(this);
        logView = new TextView(this);
        logView.setTextColor(Color.rgb(159, 179, 200));
        logView.setTextSize(10);
        logView.setTypeface(Typeface.MONOSPACE);
        logView.setTextIsSelectable(true);
        scroller.addView(logView);
        root.addView(scroller, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));
        return root;
    }
    void maybeAuto() {
        if (!auto || busy || binding || svc != null) return;
        if (!Shizuku.pingBinder()) {
            updateUi();
            return;
        }
        auto = false;
        attempt();
    }

    void onBinder() {
        log("Shizuku service connected");
        updateUi();
        maybeAuto();
    }

    void updateUi() {
        if (Shizuku.pingBinder()) {
            openBtn.setVisibility(View.GONE);
            if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) {
                if (!busy) status("Shizuku 已就绪，等待一键执行");
            } else {
                status("Shizuku 已连接，需要授权");
            }
        } else {
            status("Shizuku 未运行");
            openBtn.setVisibility(View.VISIBLE);
        }
    }

    void openShizuku() {
        try {
            Intent i = getPackageManager().getLaunchIntentForPackage(SHIZUKU_PKG);
            if (i == null) {
                log("Shizuku not installed: " + SHIZUKU_PKG);
                return;
            }
            startActivity(i);
        } catch (Throwable t) {
            log("openShizuku failed: " + t);
        }
    }

    void attempt() {
        if (busy) return;
        if (!Shizuku.pingBinder()) {
            status("Shizuku 未运行");
            openBtn.setVisibility(View.VISIBLE);
            log("Shizuku 未运行：先启动 Shizuku 服务，再回到本应用");
            return;
        }
        if (Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) {
            log("requesting Shizuku permission...");
            Shizuku.requestPermission(REQ);
            return;
        }
        wantRun = true;
        if (svc != null) {
            startFlow();
            return;
        }
        if (binding) return;
        binding = true;
        openBtn.setVisibility(View.GONE);
        if (args == null) {
            args = new Shizuku.UserServiceArgs(
                    new ComponentName(getPackageName(), RootService.class.getName()))
                    .daemon(true)
                    .processNameSuffix("root")
                    .debuggable(false)
                    .version(1);
        }
        log("connecting shell channel...");
        try {
            Shizuku.bindUserService(args, conn);
        } catch (Throwable t) {
            binding = false;
            log("bind failed: " + t);
            return;
        }
        ui.postDelayed(() -> {
            if (binding) {
                binding = false;
                log("shell channel bind timeout");
            }
        }, 15000);
    }
    void startFlow() {
        wantRun = false;
        if (busy) return;
        busy = true;
        ui.post(() -> {
            runBtn.setEnabled(false);
            runBtn.setText("执行中...");
        });
        new Thread(this::runFlow, "k90-root-flow").start();
    }

    void log(String s) {
        ui.post(() -> {
            String line = "[" + new SimpleDateFormat("HH:mm:ss", Locale.US).format(new Date()) + "] " + s + "\n";
            logText.append(line);
            if (logText.length() > 12000) logText.delete(0, logText.length() - 8000);
            logView.setText(logText);
            scroller.post(() -> scroller.fullScroll(View.FOCUS_DOWN));
        });
    }

    void status(String s) {
        ui.post(() -> statusView.setText(s));
    }

    String sh(IRootService s, String cmd) {
        try {
            String out = s.exec(cmd);
            return out == null ? "" : out;
        } catch (Throwable t) {
            return "ERROR: " + t;
        }
    }
    void runFlow() {
        IRootService s = svc;
        try {
            if (s == null) {
                fail("通道未连接", "shell channel is null");
                return;
            }
            status("检测设备...");
            String model = sh(s, "getprop ro.product.model").trim();
            String device = sh(s, "getprop ro.product.device").trim();
            String rel = sh(s, "uname -r").trim();
            log("device " + model + "/" + device + " kernel " + rel);
            if (!MODEL.equals(model) || !DEVICE.equals(device)) {
                fail("机型不匹配", "unsupported model: " + model + "/" + device);
                return;
            }
            if (!KERNEL.equals(rel)) {
                fail("内核不匹配", "unsupported kernel: " + rel);
                return;
            }

            String uid = sh(s, "su -c 'id -u' 2>/dev/null").trim();
            if ("0".equals(uid)) {
                String st = sh(s, "su -c 'id; id -Z; getenforce; grep kernelsu /proc/modules' 2>&1").trim();
                log(st);
                status("已获取临时 Root（重启后失效）");
                return;
            }

            String ps = sh(s, "ps -A -o NAME | grep -qx timer2 && echo RUNNING || echo CLEAR").trim();
            if (ps.contains("RUNNING")) {
                fail("需要先重启", "检测到残留 timer2 进程，不要 kill，硬重启后再试");
                return;
            }
            String kcmd = "[ -x /data/local/tmp/ksud ] && echo HAVE || { "
                    + "AP=$(pm path com.sukisu.nova 2>/dev/null | head -1 | cut -d: -f2); "
                    + "[ -n \"$AP\" ] || { echo NOPKG; exit 0; }; "
                    + "unzip -p \"$AP\" lib/arm64-v8a/liblaapkjdiji.so > /data/local/tmp/ksud "
                    + "&& chmod 755 /data/local/tmp/ksud && echo EXTRACTED; }";
            String ks = sh(s, kcmd).trim();
            log("ksud: " + ks.replace("\n", " "));
            if (!ks.contains("HAVE") && !ks.contains("EXTRACTED")) {
                fail("缺少 ksud", "cannot find or extract Nova ksud: " + ks);
                return;
            }

            byte[] data;
            try (InputStream in = getAssets().open("timer2")) {
                ByteArrayOutputStream bos = new ByteArrayOutputStream();
                byte[] buf = new byte[8192];
                int n;
                while ((n = in.read(buf)) > 0) bos.write(buf, 0, n);
                data = bos.toByteArray();
            }
            String staged = s.stageTimer(data);
            log("timer2: " + staged);
            if (staged == null || !staged.startsWith("staged:")) {
                fail("下发 timer2 失败", "stageTimer failed: " + staged);
                return;
            }

            s.startExploit();
            log("timer2 started, waiting for root (max 300s)");
            boolean finished = false;
            boolean failed = false;
            String last = "";
            for (int i = 0; i < 100; i++) {
                Thread.sleep(3000);
                String tail = sh(s, "tail -n 4 /data/local/tmp/t.log 2>/dev/null").replace("\r", "").trim();
                if (!tail.isEmpty() && !tail.equals(last)) {
                    last = tail;
                    log("t.log: " + tail.replace("\n", " | "));
                }
                if (tail.contains("KSU_LOADED") || tail.contains("late-load rc=0")
                        || tail.contains("fake cred page held")) {
                    finished = true;
                    break;
                }
                if (tail.contains("child did not reach euid 0")
                        || tail.contains("child uid is not 0")
                        || tail.contains("unsupported kernel")
                        || tail.contains("KSU_MISSING")) {
                    failed = true;
                    break;
                }
                final int sec = (i + 1) * 3;
                ui.post(() -> statusView.setText("利用执行中 " + sec + "s / 约 300s，保持前台"));
            }
            if (finished) log("exploit reported completion, verifying...");
            String verify = "";
            for (int i = 0; i < 15; i++) {
                verify = sh(s, "su -c 'id; id -Z; getenforce; grep kernelsu /proc/modules' 2>&1").trim();
                if (verify.contains("uid=0") && verify.contains("u:r:ksu:s0")) break;
                if (failed) break;
                Thread.sleep(500);
            }
            if (verify.contains("uid=0") && verify.contains("u:r:ksu:s0")) {
                log(verify);
                status("已获取临时 Root（重启后失效）");
                log("SUCCESS: temporary root is live until reboot");
            } else {
                if (!verify.isEmpty()) log(verify);
                fail("提权未成功", "root not obtained; do not kill timer2, hard reboot and retry");
            }
        } catch (Throwable t) {
            fail("执行异常", "error: " + t);
        } finally {
            busy = false;
            ui.post(() -> {
                runBtn.setEnabled(true);
                runBtn.setText("一键获取临时 Root");
            });
        }
    }

    void fail(String st, String msg) {
        status(st);
        log(msg);
    }
}
