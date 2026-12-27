package app.glide;

import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Eight voices made from the phone's offline speech engine. */
final class Voices {
    static final String[] NAMES = {"Jarvis (British, deep)", "British", "American", "American, deep",
            "Indian English", "Australian", "Bright", "Robot"};
    private static final String[] COUNTRY = {"GB", "GB", "US", "US", "IN", "AU", "US", "US"};
    private static final float[] PITCH = {0.8f, 1.05f, 1.0f, 0.75f, 1.0f, 1.0f, 1.4f, 0.5f};

    static void apply(TextToSpeech tts, int index) {
        if (index < 0 || index >= NAMES.length) index = 0;
        tts.setLanguage(new Locale("en", COUNTRY[index]));
        Set<Voice> all = tts.getVoices();
        if (all != null) {
            List<String> names = new ArrayList<>();
            for (Voice v : all) {
                if (v.getLocale().getLanguage().equals("en") && v.getLocale().getCountry().equals(COUNTRY[index])
                        && !v.isNetworkConnectionRequired()) {
                    names.add(v.getName());
                }
            }
            Collections.sort(names);
            if (!names.isEmpty()) {
                String pick = names.get(index % names.size());
                for (Voice v : all) if (v.getName().equals(pick)) tts.setVoice(v);
            }
        }
        tts.setPitch(PITCH[index]);
        tts.setSpeechRate(index == 7 ? 0.9f : 1.0f);
    }
}
