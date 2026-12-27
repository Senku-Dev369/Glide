package app.glide;

import android.accessibilityservice.AccessibilityService;
import android.accessibilityservice.GestureDescription;
import android.content.Intent;
import android.content.pm.ResolveInfo;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.view.Gravity;
import android.view.WindowManager;
import android.view.accessibility.AccessibilityEvent;
import android.view.accessibility.AccessibilityNodeInfo;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;
import org.json.JSONObject;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.regex.Pattern;

public class GlideService extends AccessibilityService {
    static volatile GlideService instance;
    private static final int MAX_STEPS = 25;
    private static final Pattern RISKY = Pattern.compile(
            "\\b(send|delete|remove|pay|buy|order|purchase|transfer|post|publish|share|install|uninstall|call|confirm|submit|reset|erase)\\b",
            Pattern.CASE_INSENSITIVE);

    private final Handler ui = new Handler(Looper.getMainLooper());
    private volatile Thread worker;
    private LinearLayout panel;
    private Bubble bubble;
    private TextView status;

    @Override protected void onServiceConnected() {
        instance = this;
        if (VoiceService.instance != null) showBubble();
    }
    @Override public void onAccessibilityEvent(AccessibilityEvent event) { }
    @Override public void onInterrupt() { stop(); }

    @Override
    public boolean onUnbind(Intent intent) {
        stop();
        hideBubble();
        instance = null;
        return false;
    }

    void run(String task) {
        ui.post(() -> {
            stop();
            if (quick(task)) return;
            String key = getSharedPreferences("glide", MODE_PRIVATE).getString("key", "");
            showPanel();
            status.setText("\"" + task + "\"");
            mode(Bubble.WORKING);
            Thread t = new Thread(() -> loop(key, task));
            worker = t;
            t.start();
        });
    }

    /** Simple commands run at once, without the AI. */
    private boolean quick(String task) {
        String t = task.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N} ]", "").trim()
                .replaceFirst("^(hey )?(glide|jarvis) ", "");
        boolean done;
        if (t.equals("go home") || t.equals("home")) done = performGlobalAction(GLOBAL_ACTION_HOME);
        else if (t.equals("go back") || t.equals("back")) done = performGlobalAction(GLOBAL_ACTION_BACK);
        else if (t.equals("scroll down") || t.equals("scroll up")) done = act(new JSONObject(), t.replace(' ', '_'), null);
        else if (t.startsWith("open ")) {
            String name = t.substring(5).trim();
            Intent i = getPackageManager().getLaunchIntentForPackage(packageFor(name));
            if (i == null) return false;
            startActivity(i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            done = true;
        } else return false;
        if (done) flash("Done: " + t);
        return done;
    }

    void showBubble() {
        ui.post(() -> {
            if (bubble != null) return;
            WindowManager windows = getSystemService(WindowManager.class);
            WindowManager.LayoutParams p = new WindowManager.LayoutParams(Ui.dp(this, 68), Ui.dp(this, 68),
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
            p.gravity = Gravity.TOP | Gravity.LEFT;
            p.x = Ui.dp(this, 12);
            p.y = Ui.dp(this, 220);
            bubble = new Bubble(this, windows, p, () -> {
                if (worker != null) stop();
                else if (VoiceService.instance != null) VoiceService.instance.listen();
            });
            windows.addView(bubble, p);
        });
    }

    void hideBubble() {
        ui.post(() -> {
            if (bubble != null) getSystemService(WindowManager.class).removeView(bubble);
            bubble = null;
        });
    }

    void mode(int m) {
        ui.post(() -> { if (bubble != null) bubble.mode(m); });
    }

    /** Shows a message while no task is running. */
    void status(String text) {
        ui.post(() -> {
            if (panel == null) showPanel();
            status.setText(text);
        });
    }

    void flash(String text) {
        ui.post(() -> {
            if (panel == null) showPanel();
            status.setText(text);
            LinearLayout shown = panel;
            ui.postDelayed(() -> { if (panel == shown && worker == null) hidePanel(); }, 4000);
        });
    }

    private void stop() {
        Thread t = worker;
        worker = null;
        if (t != null) t.interrupt();
        mode(Bubble.IDLE);
        if (Looper.myLooper() == Looper.getMainLooper()) hidePanel();
        else ui.post(this::hidePanel);
    }

    private boolean active() { return worker == Thread.currentThread(); }

    private void loop(String key, String task) {
        StringBuilder history = new StringBuilder();
        String result = "Stopped: too many steps";
        try {
            Thread.sleep(1200);
            for (int step = 1; step <= MAX_STEPS && active(); step++) {
                List<AccessibilityNodeInfo> nodes = new ArrayList<>();
                String screen = describe(nodes);
                say("Step " + step + ": thinking...");
                JSONObject a = Ai.next(key, task, screen, apps(), history.toString());
                if (!active()) return;
                String action = a.optString("action");
                if (action.equals("done")) {
                    result = a.optString("why", "Done");
                    break;
                }
                say("Step " + step + ": " + a.optString("why", action));
                int id = a.optInt("id", -1);
                AccessibilityNodeInfo node = id >= 0 && id < nodes.size() ? nodes.get(id) : null;
                if (needsApproval(a, action, node) && !approve(action + ": " + label(node) + "\n" + a.optString("why"))) {
                    result = "Cancelled";
                    break;
                }
                if (!active()) return;
                boolean ok = act(a, action, node);
                history.append(step).append(". ").append(action).append(' ')
                        .append(label(node)).append(' ').append(a.optString("text"))
                        .append(ok ? " ok\n" : " FAILED\n");
                Thread.sleep(1500);
            }
        } catch (InterruptedException e) {
            return;
        } catch (Exception e) {
            result = "Error: " + e.getMessage();
        }
        if (!active()) return;
        String message = result;
        Thread me = Thread.currentThread();
        ui.post(() -> {
            if (worker != me) return;
            worker = null;
            mode(Bubble.IDLE);
            flash(message);
        });
    }

    private String describe(List<AccessibilityNodeInfo> nodes) {
        StringBuilder out = new StringBuilder();
        AccessibilityNodeInfo root = getRootInActiveWindow();
        if (root != null) {
            out.append("app: ").append(root.getPackageName()).append('\n');
            walk(root, out, nodes, 0);
        }
        return out.toString();
    }

    private void walk(AccessibilityNodeInfo n, StringBuilder out, List<AccessibilityNodeInfo> nodes, int depth) {
        if (n == null || depth > 40 || nodes.size() >= 100) return;
        if (n.isVisibleToUser()) {
            String text = label(n);
            if (n.isClickable() || n.isEditable() || n.isScrollable() || !text.isEmpty()) {
                out.append('[').append(nodes.size()).append("] ").append(text);
                if (n.isClickable()) out.append(" (tap)");
                if (n.isEditable()) out.append(" (input)");
                if (n.isScrollable()) out.append(" (scroll)");
                if (n.isCheckable()) out.append(n.isChecked() ? " (on)" : " (off)");
                out.append('\n');
                nodes.add(n);
            }
        }
        for (int i = 0; i < n.getChildCount(); i++) walk(n.getChild(i), out, nodes, depth + 1);
    }

    private static String label(AccessibilityNodeInfo n) {
        if (n == null) return "";
        if (n.isPassword()) return "password field";
        CharSequence s = n.getText();
        if (s == null || s.length() == 0) s = n.getContentDescription();
        if ((s == null || s.length() == 0) && n.getViewIdResourceName() != null && (n.isClickable() || n.isEditable())) {
            s = n.getViewIdResourceName().replaceAll(".*/", "");
        }
        if (s == null) return "";
        String t = s.toString().replace('\n', ' ');
        return t.length() > 60 ? t.substring(0, 60) : t;
    }

    private boolean needsApproval(JSONObject a, String action, AccessibilityNodeInfo node) {
        if (a.optBoolean("risky")) return true;
        if (action.equals("enter")) return true;
        if (!action.equals("tap")) return false;
        // Buttons often keep their text in a child view.
        StringBuilder all = new StringBuilder(label(node));
        for (int i = 0; node != null && i < node.getChildCount(); i++) all.append(' ').append(label(node.getChild(i)));
        return RISKY.matcher(all).find();
    }

    private boolean act(JSONObject a, String action, AccessibilityNodeInfo node) {
        switch (action) {
            case "open":
                Intent i = getPackageManager().getLaunchIntentForPackage(packageFor(a.optString("text")));
                if (i == null) return false;
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
                startActivity(i);
                return true;
            case "tap":
                if (node == null) return false;
                for (AccessibilityNodeInfo n = node; n != null; n = n.getParent()) {
                    if (n.isClickable() && n.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true;
                }
                Rect r = new Rect();
                node.getBoundsInScreen(r);
                return gesture(r.centerX(), r.centerY(), r.centerX(), r.centerY(), 60);
            case "type":
                if (node == null || node.isPassword()) return false;
                Bundle b = new Bundle();
                b.putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, a.optString("text"));
                return node.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, b);
            case "enter":
                return node != null && node.performAction(
                        AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.getId());
            case "scroll_down":
            case "scroll_up":
                int w = getResources().getDisplayMetrics().widthPixels;
                int h = getResources().getDisplayMetrics().heightPixels;
                boolean down = action.equals("scroll_down");
                return gesture(w / 2, h * (down ? 7 : 3) / 10, w / 2, h * (down ? 3 : 7) / 10, 350);
            case "back":
                return performGlobalAction(GLOBAL_ACTION_BACK);
            case "home":
                return performGlobalAction(GLOBAL_ACTION_HOME);
            case "wait":
                return true;
            default:
                return false;
        }
    }

    private boolean gesture(int x1, int y1, int x2, int y2, long ms) {
        if (x1 < 0 || y1 < 0 || x2 < 0 || y2 < 0) return false;
        Path p = new Path();
        p.moveTo(x1, y1);
        p.lineTo(x2, y2);
        return dispatchGesture(new GestureDescription.Builder()
                .addStroke(new GestureDescription.StrokeDescription(p, 0, ms)).build(), null, null);
    }

    private List<ResolveInfo> launchable() {
        return getPackageManager().queryIntentActivities(
                new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0);
    }

    private String apps() {
        StringBuilder s = new StringBuilder();
        for (ResolveInfo r : launchable()) s.append(r.loadLabel(getPackageManager())).append(", ");
        return s.toString();
    }

    private String packageFor(String name) {
        for (ResolveInfo r : launchable()) {
            if (r.loadLabel(getPackageManager()).toString().equalsIgnoreCase(name.trim())) {
                return r.activityInfo.packageName;
            }
        }
        return name;
    }

    private void showPanel() {
        hidePanel();
        panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(Ui.round(this, 24, 0xF2151A2E));
        int pad = Ui.dp(this, 16);
        panel.setPadding(pad, pad, pad, pad);
        status = Ui.text(this, "Glide is starting", 16, 0xFFFFFFFF);
        panel.addView(status);
        Ui.add(panel, button("Stop", this::stop, Ui.RED), 10);
        WindowManager.LayoutParams p = new WindowManager.LayoutParams(
                WindowManager.LayoutParams.MATCH_PARENT, WindowManager.LayoutParams.WRAP_CONTENT,
                WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT);
        p.gravity = Gravity.BOTTOM;
        getSystemService(WindowManager.class).addView(panel, p);
    }

    private void hidePanel() {
        if (panel != null) getSystemService(WindowManager.class).removeView(panel);
        panel = null;
    }

    private Button button(String text, Runnable action, int color) {
        return Ui.button(this, text, v -> action.run(), color);
    }

    private void say(String text) {
        ui.post(() -> { if (panel != null) status.setText(text); });
    }

    private boolean approve(String question) throws InterruptedException {
        CountDownLatch latch = new CountDownLatch(1);
        AtomicBoolean yes = new AtomicBoolean();
        List<Button> buttons = new ArrayList<>();
        ui.post(() -> {
            if (panel == null) return;
            status.setText("Allow this?\n" + question);
            for (boolean allow : new boolean[] {true, false}) {
                Button b = button(allow ? "Allow" : "Cancel", () -> {
                    yes.set(allow);
                    for (Button x : buttons) if (panel != null) panel.removeView(x);
                    latch.countDown();
                }, allow ? Ui.VIOLET : Ui.FIELD);
                buttons.add(b);
                Ui.add(panel, b, 8);
            }
        });
        return latch.await(60, TimeUnit.SECONDS) && yes.get();
    }
}
