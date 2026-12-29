package app.glide;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.*;
import java.util.ArrayList;
import java.util.List;

public class MainActivity extends Activity {
    private EditText task;
    private LinearLayout slots;
    private final List<EditText> keys = new ArrayList<>();
    private TextView state, hello;
    private LinearLayout settings;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("glide", MODE_PRIVATE);
        LinearLayout page = column();
        int pad = Ui.dp(this, 24);
        page.setPadding(pad, pad, pad, pad);

        hello = Ui.text(this, "", 28, 0xFFFFFFFF);
        hello.setGravity(Gravity.CENTER);
        Ui.add(page, hello, 40);

        TextView orb = Ui.text(this, "Speak", 22, 0xFFFFFFFF);
        orb.setGravity(Gravity.CENTER);
        orb.setBackground(Ui.round(this, 90, Ui.VIOLET, Ui.CYAN));
        orb.setOnClickListener(v -> speak());
        LinearLayout.LayoutParams round = new LinearLayout.LayoutParams(Ui.dp(this, 180), Ui.dp(this, 180));
        round.gravity = Gravity.CENTER_HORIZONTAL;
        round.topMargin = Ui.dp(this, 40);
        page.addView(orb, round);

        state = Ui.text(this, "", 14, Ui.MUTED);
        state.setGravity(Gravity.CENTER);
        Ui.add(page, state, 20);

        task = field(page, "Or type a command", "");
        Ui.add(page, Ui.button(this, "Run", v -> runTyped(), Ui.FIELD), 8);
        Ui.add(page, Ui.button(this, "Settings",
                v -> settings.setVisibility(settings.getVisibility() == View.GONE ? View.VISIBLE : View.GONE), Ui.BG), 24);

        settings = column();
        int inner = Ui.dp(this, 16);
        settings.setPadding(inner, inner, inner, inner);
        settings.setBackground(Ui.round(this, 24, Ui.CARD));
        Ui.add(settings, Ui.text(this, "API keys (Groq or Gemini). Glide switches by itself.", 14, Ui.MUTED), 0);
        slots = column();
        keys.clear();
        for (String k : Ai.keys(prefs.getString("key", ""))) addSlot(k);
        if (keys.isEmpty()) addSlot("");
        Ui.add(settings, slots, 0);
        Ui.add(settings, Ui.button(this, "+ Add another key", v -> addSlot(""), Ui.FIELD), 8);
        Ui.add(settings, Ui.button(this, "Save and test keys", v -> testKey(), Ui.VIOLET), 8);
        toggle("Full auto (asks only to pay or delete)", "auto", true);
        toggle("Floating icon", "floating", true);
        toggle("Hands-free: \"Glide\" or \"Jarvis\"", "handsfree", false);
        Ui.add(settings, Ui.button(this, "Voice", v -> chooseVoice(), Ui.FIELD), 16);
        toggle("Type with my keyboard", "keyboard", true);
        toggle("Online hearing (Groq key)", "online_hearing", true);
        Ui.add(settings, Ui.button(this, "Accessibility settings",
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)), Ui.FIELD), 16);
        Ui.add(settings, Ui.button(this, "Sir or Ma'am", v -> askGender(), Ui.FIELD), 8);
        Ui.add(settings, Ui.button(this, "Turn Glide off", v -> {
            stopService(new Intent(this, VoiceService.class));
            state.setText("Glide is off");
        }, Ui.FIELD), 8);
        settings.setVisibility(prefs.getString("key", "").isEmpty() ? View.VISIBLE : View.GONE);
        Ui.add(page, settings, 8);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        setContentView(scroll);
        greet();
        if (!prefs.contains("title")) askGender();
    }

    private void chooseVoice() {
        String[] choices = new String[Voices.NAMES.length + 1];
        System.arraycopy(Voices.NAMES, 0, choices, 0, Voices.NAMES.length);
        choices[Voices.NAMES.length] = "Voice off";
        int now = prefs.getBoolean("speak", true) ? prefs.getInt("voice", 0) : Voices.NAMES.length;
        new AlertDialog.Builder(this)
                .setTitle("Glide's voice")
                .setSingleChoiceItems(choices, now, (d, which) -> {
                    boolean on = which < Voices.NAMES.length;
                    prefs.edit().putBoolean("speak", on).putInt("voice", on ? which : 0).apply();
                    if (GlideService.instance == null) return;
                    if (on) GlideService.instance.preview();
                    else GlideService.instance.hush();
                })
                .setPositiveButton("Done", null)
                .show();
    }

    private void askGender() {
        new AlertDialog.Builder(this)
                .setTitle("Your gender")
                .setCancelable(false)
                .setItems(new String[] {"Male", "Female"}, (d, which) -> {
                    prefs.edit().putString("title", which == 0 ? "sir" : "ma'am").apply();
                    greet();
                })
                .show();
    }

    private void greet() {
        String t = prefs.getString("title", "");
        hello.setText(t.isEmpty() ? "Hello" : "Hello, " + t);
    }

    @Override
    protected void onResume() {
        super.onResume();
        state.setText(GlideService.instance == null ? "Turn on Glide in Settings > Accessibility settings"
                : VoiceService.instance == null ? "Ready" : "Glide is on");
    }

    private void speak() {
        if (!startVoice()) return;
        startForegroundService(new Intent(this, VoiceService.class).setAction("speak"));
        moveTaskToBack(true);
    }

    private boolean startVoice() {
        saveKey();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO,
                    "android.permission.POST_NOTIFICATIONS"}, 2);
            return false;
        }
        if (GlideService.instance == null) {
            toast("Turn on Glide in Accessibility settings first");
            return false;
        }
        startForegroundService(new Intent(this, VoiceService.class));
        state.setText("Glide is on");
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int code, String[] names, int[] results) {
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) startVoice();
        else toast("Glide needs the microphone to hear you");
    }

    private void runTyped() {
        saveKey();
        String t = task.getText().toString().trim();
        if (t.isEmpty()) toast("Type a command");
        else if (GlideService.instance == null) toast("Turn on Glide in Accessibility settings first");
        else {
            moveTaskToBack(true);
            GlideService.instance.run(t);
        }
    }

    private void testKey() {
        saveKey();
        List<String> all = Ai.keys(prefs.getString("key", ""));
        if (all.isEmpty()) {
            toast("Add a key first");
            return;
        }
        state.setText("Testing keys...");
        new Thread(() -> {
            StringBuilder result = new StringBuilder();
            for (int i = 0; i < all.size(); i++) {
                String k = all.get(i);
                result.append("Key ").append(i + 1).append(" (").append(Ai.name(k)).append("): ");
                try {
                    Ai.one(k, "Reply with JSON {\"action\":\"done\"}", "test");
                    result.append("works\n");
                } catch (Exception e) {
                    result.append(e.getMessage()).append('\n');
                }
            }
            String r = result.toString().trim();
            runOnUiThread(() -> state.setText(r));
        }).start();
    }

    private void addSlot(String value) {
        EditText e = field(slots, "API key " + (keys.size() + 1), value);
        e.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        keys.add(e);
    }

    private LinearLayout column() {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        return c;
    }

    private void toggle(String label, String pref, boolean fallback) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(0xFFFFFFFF);
        s.setChecked(prefs.getBoolean(pref, fallback));
        s.setOnCheckedChangeListener((v, on) -> {
            prefs.edit().putBoolean(pref, on).apply();
            if (VoiceService.instance != null || (on && pref.equals("handsfree"))) startVoice();
        });
        Ui.add(settings, s, 16);
    }

    private EditText field(LinearLayout box, String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine();
        e.setTextColor(0xFFFFFFFF);
        e.setHintTextColor(Ui.MUTED);
        int p = Ui.dp(this, 14);
        e.setBackground(Ui.round(this, 16, Ui.FIELD));
        e.setPadding(p, p, p, p);
        Ui.add(box, e, 16);
        return e;
    }

    private void saveKey() {
        StringBuilder all = new StringBuilder();
        for (EditText e : keys) all.append(e.getText().toString().trim()).append('\n');
        prefs.edit().putString("key", all.toString().trim()).apply();
        Ai.reset();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
