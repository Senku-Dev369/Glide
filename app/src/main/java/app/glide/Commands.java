package app.glide;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Understands everyday commands on the phone itself, with no AI and no internet. */
final class Commands {
    static final class Step {
        final String verb, arg;
        Step(String verb, String arg) { this.verb = verb; this.arg = arg; }
        @Override public String toString() { return verb + "(" + arg + ")"; }
    }

    private static final String VERBS = "open|launch|search|play|scroll|go|type|write|tap|click|press";

    /** Returns null when any part needs the AI. */
    static List<Step> parse(String said) {
        String t = said.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N} ]", " ")
                .replaceAll("\\s+", " ").trim();
        t = t.replaceFirst("^(?:(?:hey|ok|okay|glide|jarvis|please|can you|could you) )+", "")
                .replaceFirst(" please$", "");
        if (t.isEmpty()) return null;
        String[] parts = t.split(" (?:and then|then|and) (?=(?:" + VERBS + ")\\b)"
                + "|(?<=^open [\\p{L}\\p{N}]{1,30}) (?=search )");
        List<Step> steps = new ArrayList<>();
        for (String part : parts) {
            Matcher m;
            if ((m = match(part, "(?:open|launch) (.+)")) != null) add(steps, "open", m.group(1));
            else if ((m = match(part, "(search|play)(?: for)? (.+?) (?:on|in) (youtube|you tube|chrome|google|play store|spotify)")) != null) {
                add(steps, "open", m.group(3));
                add(steps, m.group(1), m.group(2));
            } else if (match(part, "(?:click|tap|press)(?: on)?(?: the)? search(?: button| icon)?") != null) add(steps, "submit", "");
            else if ((m = match(part, "(search|play)(?: for)? (.+)")) != null) add(steps, m.group(1), m.group(2));
            else if ((m = match(part, "(?:type|write) (.+)")) != null) add(steps, "type", m.group(1));
            else if ((m = match(part, "(?:click|tap|press)(?: on)?(?: the)? (.+)")) != null) add(steps, "tap", m.group(1));
            else if ((m = match(part, "scroll (up|down)")) != null) add(steps, "scroll_" + m.group(1), "");
            else if (match(part, "(?:go )?back") != null) add(steps, "back", "");
            else if (match(part, "(?:go )?(?:to )?home(?: screen)?") != null) add(steps, "home", "");
            else return null;
        }
        return steps;
    }

    private static void add(List<Step> steps, String verb, String arg) {
        steps.add(new Step(verb, arg.trim()));
    }

    private static Matcher match(String s, String regex) {
        Matcher m = Pattern.compile(regex).matcher(s);
        return m.matches() ? m : null;
    }

    /** Index of the app name closest to what was heard, or -1. */
    static int bestMatch(String heard, List<String> names) {
        String want = squash(heard);
        if (want.isEmpty()) return -1;
        int best = -1, score = Integer.MAX_VALUE;
        for (int i = 0; i < names.size(); i++) {
            String name = squash(names.get(i));
            int s;
            if (name.equals(want)) s = 0;
            else if (want.length() >= 3 && name.startsWith(want)) s = 10 + name.length() - want.length();
            else if (want.length() >= 4 && name.contains(want)) s = 100 + name.length() - want.length();
            else {
                int d = distance(want, name);
                if (d > want.length() / 4) continue;
                s = 200 + d;
            }
            if (s < score) {
                score = s;
                best = i;
            }
        }
        return best;
    }

    private static String squash(String s) {
        return s.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{N}]", "");
    }

    private static int distance(String a, String b) {
        int[] row = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) row[j] = j;
        for (int i = 1; i <= a.length(); i++) {
            int diagonal = row[0];
            row[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int up = row[j];
                row[j] = Math.min(Math.min(row[j - 1], up) + 1,
                        diagonal + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1));
                diagonal = up;
            }
        }
        return row[b.length()];
    }
}
