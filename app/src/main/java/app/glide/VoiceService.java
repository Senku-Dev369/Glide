package app.glide;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioRecord;
import android.media.AudioTrack;
import android.media.MediaRecorder;
import android.media.audiofx.AutomaticGainControl;
import android.media.audiofx.NoiseSuppressor;
import android.os.IBinder;
import org.json.JSONObject;
import org.vosk.Model;
import org.vosk.Recognizer;
import org.vosk.android.StorageService;

/** Glide's own hearing: an offline wake word, then one spoken command. No system speech popup or beep. */
public class VoiceService extends Service {
    static volatile VoiceService instance;
    private static final int RATE = 16000;
    private volatile boolean running, listenNow;
    volatile boolean asking;
    private volatile Model model;
    private Thread thread;

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int startId) {
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("glide", "Glide", NotificationManager.IMPORTANCE_LOW));
        if (intent != null && "off".equals(intent.getAction())) {
            stopSelf();
            return START_NOT_STICKY;
        }
        PendingIntent open = PendingIntent.getActivity(this, 0, new Intent(this, MainActivity.class),
                PendingIntent.FLAG_IMMUTABLE);
        Notification note = new Notification.Builder(this, "glide")
                .setSmallIcon(R.drawable.plane).setContentTitle("Glide is on")
                .setContentText("Tap to open").setContentIntent(open)
                .addAction(action("Speak", "speak", 1))
                .addAction(action("Turn off", "off", 2))
                .build();
        try {
            startForeground(1, note, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE);
        } catch (Exception e) {
            stopSelf();
            return START_NOT_STICKY;
        }
        instance = this;
        if (GlideService.instance != null) {
            if (getSharedPreferences("glide", MODE_PRIVATE).getBoolean("floating", true)) {
                GlideService.instance.showBubble();
            } else GlideService.instance.hideBubble();
        }
        if (intent != null && "speak".equals(intent.getAction())) listenNow = true;
        if (thread == null) {
            running = true;
            StorageService.unpack(this, "model-en-us", "model", m -> {
                model = m;
                if (!running) return;
                thread = new Thread(this::hear);
                thread.start();
            }, e -> show("Voice model failed to load"));
        }
        return START_NOT_STICKY;
    }

    private Notification.Action action(String title, String name, int code) {
        PendingIntent p = PendingIntent.getService(this, code,
                new Intent(this, VoiceService.class).setAction(name), PendingIntent.FLAG_IMMUTABLE);
        return new Notification.Action.Builder(null, title, p).build();
    }

    @Override
    public void onDestroy() {
        running = false;
        instance = null;
        if (GlideService.instance != null) GlideService.instance.hideBubble();
        super.onDestroy();
    }

    void listen() {
        if (model == null) show("Voice is still loading, try again");
        listenNow = true;
    }

    private boolean handsFree() {
        return getSharedPreferences("glide", MODE_PRIVATE).getBoolean("handsfree", false);
    }

    private void hear() {
        short[] buffer = new short[1600];
        AudioRecord mic = null;
        Recognizer wake = null;
        try {
            wake = new Recognizer(model, RATE, "[\"glide\", \"hey glide\", \"jarvis\", \"hey jarvis\", \"[unk]\"]");
            while (running) {
                if (!listenNow && !asking && !handsFree()) {
                    mic = close(mic);
                    Thread.sleep(150);
                    continue;
                }
                if (mic == null) mic = open();
                if (asking) {
                    yesOrNo(mic);
                    wake.reset();
                    continue;
                }
                if (!listenNow) {
                    int n = mic.read(buffer, 0, buffer.length);
                    if (n <= 0) continue;
                    String heard = wake.acceptWaveForm(buffer, n)
                            ? new JSONObject(wake.getResult()).optString("text")
                            : new JSONObject(wake.getPartialResult()).optString("partial");
                    if (!heard.contains("glide") && !heard.contains("jarvis")) continue;
                }
                listenNow = false;
                command(mic);
                wake.reset();
                mic = close(mic);
            }
        } catch (InterruptedException e) {
            // service is stopping
        } catch (Exception e) {
            show("Microphone error: " + e.getMessage());
        } finally {
            close(mic);
            if (wake != null) wake.close();
            thread = null;
        }
    }

    private void yesOrNo(AudioRecord mic) throws Exception {
        short[] buffer = new short[1600];
        try (Recognizer words = new Recognizer(model, RATE,
                "[\"yes\", \"yeah\", \"yes read it\", \"sure\", \"read it\", \"send it\", \"no\", \"nope\", \"cancel\", \"stop\", \"[unk]\"]")) {
            while (running && asking) {
                int n = mic.read(buffer, 0, buffer.length);
                if (n <= 0 || !words.acceptWaveForm(buffer, n)) continue;
                String heard = new JSONObject(words.getResult()).optString("text");
                boolean no = heard.contains("no") || heard.contains("cancel") || heard.contains("stop");
                boolean yes = heard.contains("yes") || heard.contains("yeah") || heard.contains("sure")
                        || heard.contains("read") || heard.contains("send");
                if ((yes || no) && GlideService.instance != null) {
                    asking = false;
                    GlideService.instance.answers.offer(!no);
                }
            }
        }
    }

    private AudioRecord open() {
        int min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT);
        AudioRecord mic = new AudioRecord(MediaRecorder.AudioSource.MIC, RATE,
                AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, Math.max(min, RATE * 4));
        if (NoiseSuppressor.isAvailable()) NoiseSuppressor.create(mic.getAudioSessionId());
        if (AutomaticGainControl.isAvailable()) AutomaticGainControl.create(mic.getAudioSessionId());
        mic.startRecording();
        return mic;
    }

    private AudioRecord close(AudioRecord mic) {
        if (mic != null) mic.release();
        return null;
    }

    private void command(AudioRecord mic) throws Exception {
        GlideService glide = GlideService.instance;
        if (glide == null) return;
        glide.hush();
        glide.mode(Bubble.LISTENING);
        glide.status("Listening...");
        chime(660, 990);

        short[] buffer = new short[1600];
        short[] all = new short[RATE * 12];
        int length = 0, quiet = 0, peak = 1;
        double noise = Double.MAX_VALUE;
        boolean spoke = false;
        String local = "", heard = "";
        try (Recognizer words = new Recognizer(model, RATE)) {
            while (running && length + buffer.length <= all.length) {
                int n = mic.read(buffer, 0, buffer.length);
                if (n <= 0) break;
                System.arraycopy(buffer, 0, all, length, n);
                length += n;
                boolean changed = false;
                if (words.acceptWaveForm(buffer, n)) {
                    local += " " + new JSONObject(words.getResult()).optString("text");
                    heard = "";
                } else {
                    String partial = new JSONObject(words.getPartialResult()).optString("partial");
                    changed = !partial.equals(heard);
                    heard = partial;
                }
                double sum = 0;
                for (int i = 0; i < n; i++) sum += (double) buffer[i] * buffer[i];
                double level = Math.sqrt(sum / n);
                // The first moment holds our own chime, so it doesn't count.
                if (length <= RATE * 4 / 10) continue;
                for (int i = 0; i < n; i++) peak = Math.max(peak, Math.abs((int) buffer[i]));
                // The quietest moment so far is the room noise.
                noise = Math.min(noise, Math.max(level, 20));
                // Speech is either louder than the room, or words the recognizer picks up.
                if (changed || level > Math.max(90, noise * 2.5)) {
                    spoke = true;
                    quiet = 0;
                } else quiet += n;
                if (spoke && quiet > RATE * 14 / 10) break;
                if (!spoke && length > RATE * 8) break;
            }
            local += " " + new JSONObject(words.getFinalResult()).optString("text");
        }
        chime(990, 660);
        glide.mode(Bubble.IDLE);
        SharedPreferences prefs = getSharedPreferences("glide", MODE_PRIVATE);
        String key = prefs.getString("key", "");
        String said = local.trim();
        if (peak < 40) {
            show("The microphone is silent. Turn on Mic access, then open Glide and tap Speak.");
            return;
        }
        // Online hearing can pick up speech too quiet to detect here.
        spoke |= !said.isEmpty() || peak > 700;
        if (spoke && Ai.hasGroq(key) && prefs.getBoolean("online_hearing", true)) {
            glide.status("Understanding...");
            // Make quiet speech louder before sending it.
            float gain = Math.min(20f, 28000f / peak);
            for (int i = 0; i < length; i++) all[i] = (short) Math.max(-32768, Math.min(32767, all[i] * gain));
            try {
                said = Ai.transcribe(key, all, length, "Phone commands like: open YouTube and search Minecraft.");
            } catch (Exception e) {
                show("Using offline hearing: " + e.getMessage());
            }
        }
        if (!spoke || said.isEmpty()) show("I didn't hear a command");
        else glide.run(said);
    }

    private void show(String s) {
        if (GlideService.instance != null) GlideService.instance.flash(s);
    }

    private void chime(int first, int second) throws InterruptedException {
        short[] tone = new short[RATE / 5];
        for (int i = 0; i < tone.length; i++) {
            int half = tone.length / 2;
            double f = i < half ? first : second;
            double fade = Math.sin(Math.PI * (i % half) / half);
            tone[i] = (short) (Math.sin(2 * Math.PI * f * i / RATE) * fade * 9000);
        }
        AudioTrack t = new AudioTrack.Builder()
                .setAudioAttributes(new AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).build())
                .setAudioFormat(new AudioFormat.Builder().setSampleRate(RATE)
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_MONO).build())
                .setTransferMode(AudioTrack.MODE_STATIC)
                .setBufferSizeInBytes(tone.length * 2).build();
        t.write(tone, 0, tone.length);
        t.play();
        Thread.sleep(220);
        t.release();
    }
}
