package app.glide;

import android.Manifest;
import android.app.Activity;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.provider.Settings;
import android.text.InputType;
import android.view.WindowInsets;
import android.widget.*;

public class MainActivity extends Activity {
    private EditText key, task;
    private TextView state;
    private Switch handsFree, floating, online;
    private SharedPreferences prefs;

    @Override
    protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = getSharedPreferences("glide", MODE_PRIVATE);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        int pad = Ui.dp(this, 20);
        page.setPadding(pad, pad, pad, pad);

        TextView title = Ui.text(this, "Glide", 40, 0xFFFFFFFF);
        title.setTypeface(null, android.graphics.Typeface.BOLD);
        Ui.add(page, title, 8);
        Ui.add(page, Ui.text(this, "Say it. Glide does it.", 15, Ui.MUTED), 0);

        LinearLayout voice = card(page);
        state = Ui.text(this, "", 14, Ui.MUTED);
        Ui.add(voice, state, 0);
        Ui.add(voice, Ui.button(this, "Start Glide", v -> startVoice(), Ui.VIOLET, Ui.CYAN), 12);
        Ui.add(voice, Ui.button(this, "Speak now", v -> {
            startVoice();
            if (GlideService.instance != null
                    && checkSelfPermission(Manifest.permission.RECORD_AUDIO) == PackageManager.PERMISSION_GRANTED) {
                startForegroundService(new Intent(this, VoiceService.class).setAction("speak"));
                moveTaskToBack(true);
            }
        }, Ui.FIELD), 12);
        floating = toggle(voice, "Floating icon", "floating", true);
        handsFree = toggle(voice, "Hands-free: say \"Glide\" or \"Jarvis\"", "handsfree", false);
        online = toggle(voice, "Online hearing (Groq key, more accurate)", "online_hearing", true);
        Ui.add(voice, Ui.button(this, "Turn Glide off", v -> {
            stopService(new Intent(this, VoiceService.class));
            state.setText("Glide is off");
        }, Ui.FIELD), 12);

        LinearLayout type = card(page);
        task = field(type, "e.g. open YouTube and search Minecraft", "");
        Ui.add(type, Ui.button(this, "Run", v -> runTyped(), Ui.VIOLET), 12);

        LinearLayout setup = card(page);
        Ui.add(setup, Ui.text(this, "Setup", 18, 0xFFFFFFFF), 0);
        key = field(setup, "Gemini or Groq API key", prefs.getString("key", ""));
        key.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        Ui.add(setup, Ui.button(this, "Save and test key", v -> testKey(), Ui.VIOLET), 12);
        Ui.add(setup, Ui.button(this, "Accessibility settings",
                v -> startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)), Ui.FIELD), 12);
        Ui.add(setup, Ui.text(this, "Wake word is detected on your phone. Commands and screen text go to "
                + "your AI provider. Don't use it on banking or private screens.", 12, Ui.MUTED), 12);

        ScrollView scroll = new ScrollView(this);
        scroll.setBackgroundColor(Ui.BG);
        scroll.addView(page);
        scroll.setOnApplyWindowInsetsListener((v, insets) -> {
            android.graphics.Insets i = insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return insets;
        });
        setContentView(scroll);
    }

    @Override
    protected void onResume() {
        super.onResume();
        state.setText(GlideService.instance == null ? "Step 1: turn on Glide in Accessibility settings"
                : VoiceService.instance == null ? "Ready. Tap Start." : "Glide is on");
    }

    private Switch toggle(LinearLayout box, String label, String pref, boolean fallback) {
        Switch s = new Switch(this);
        s.setText(label);
        s.setTextColor(0xFFFFFFFF);
        s.setChecked(prefs.getBoolean(pref, fallback));
        s.setOnCheckedChangeListener((v, on) -> {
            prefs.edit().putBoolean(pref, on).apply();
            if (VoiceService.instance != null) startVoice();
        });
        Ui.add(box, s, 16);
        return s;
    }

    private LinearLayout card(LinearLayout page) {
        LinearLayout c = new LinearLayout(this);
        c.setOrientation(LinearLayout.VERTICAL);
        int p = Ui.dp(this, 16);
        c.setPadding(p, p, p, p);
        c.setBackground(Ui.round(this, 24, Ui.CARD));
        Ui.add(page, c, 16);
        return c;
    }

    private EditText field(LinearLayout box, String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine();
        e.setTextColor(0xFFFFFFFF);
        e.setHintTextColor(Ui.MUTED);
        int p = Ui.dp(this, 14);
        e.setBackground(Ui.round(this, 14, Ui.FIELD));
        e.setPadding(p, p, p, p);
        Ui.add(box, e, 8);
        return e;
    }

    private void saveKey() {
        prefs.edit().putString("key", key.getText().toString().trim()).apply();
    }

    private void startVoice() {
        saveKey();
        if (checkSelfPermission(Manifest.permission.RECORD_AUDIO) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(new String[] {Manifest.permission.RECORD_AUDIO,
                    "android.permission.POST_NOTIFICATIONS"}, 2);
        } else if (GlideService.instance == null) {
            toast("Turn on Glide in Accessibility settings first");
        } else {
            startForegroundService(new Intent(this, VoiceService.class));
            state.setText("Glide is on");
        }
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
        String k = prefs.getString("key", "");
        state.setText("Testing key...");
        new Thread(() -> {
            String result;
            try {
                Ai.next(k, "Reply done", "", "", "");
                result = "Key works (" + Ai.name(k) + ")";
            } catch (Exception e) {
                result = e.getMessage();
            }
            String r = result;
            runOnUiThread(() -> {
                state.setText(r);
                toast(r);
            });
        }).start();
    }

    private void toast(String s) {
        Toast.makeText(this, s, Toast.LENGTH_LONG).show();
    }
}
