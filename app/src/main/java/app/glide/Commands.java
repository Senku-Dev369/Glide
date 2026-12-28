package app.glide;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Understands everyday commands on the phone itself, with no AI. */
final class Commands {
    static final class Step {
        final String verb, arg, extra, app;
        Step(String verb, String arg, String extra, String app) {
            this.verb = verb;
            this.arg = arg;
            this.extra = extra;
            this.app = app;
        }
        @Override public String toString() {
            return verb + "(" + arg + (extra.isEmpty() ? "" : "|" + extra) + (app.isEmpty() ? "" : "|" + app) + ")";
        }
    }

    private static final String VERBS = "enable|disable|open|launch|search|play|pause|scroll|go|close|type|write|tap|click|press"
            + "|turn|switch|find|take|show|volume|increase|decrease|send|message|mute|next";
    private static final String CHAT = "(whatsapp|whats app|messenger|telegram|instagram|messages|viber|snapchat)";
    private static final String TOGGLES = "(wi ?fi|bluetooth|airplane mode|aeroplane mode|location|hotspot"
            + "|mobile data|dark theme|dark mode|auto ?rotate|battery saver|night light)";

    static String clean(String said) {
        String t = said.toLowerCase(Locale.ROOT).replaceAll("[^\\p{L}\\p{M}\\p{N} ]", " ")
                .replaceAll("\\s+", " ").trim();
        return t.replaceFirst("^(?:(?:hey|ok|okay|glide|jarvis|please|can you|could you|will you) )+", "")
                .replaceFirst("(?: (?:please|sir|for me))+$", "");
    }

    /** Returns null when any part needs the AI. */
    static List<Step> parse(String said) {
        String t = clean(said);
        if (t.isEmpty()) return null;
        List<Step> steps = new ArrayList<>();
        // Messages come first: their text may contain "and".
        Step message = message(t);
        if (message != null) {
            steps.add(message);
            return steps;
        }
        String[] parts = t.split(" (?:and then|then|and) (?=(?:" + VERBS + ")\\b)"
                + "|(?<=^open [\\p{L}\\p{N}]{1,30}) (?=search )");
        for (String part : parts) {
            Step step = one(part);
            if (step == null) return null;
            if (!step.app.isEmpty()) steps.add(new Step("open", step.app, "", ""));
            steps.add(new Step(step.verb, step.arg, step.extra, ""));
        }
        return steps;
    }

    private static Step message(String t) {
        String start = "^(?:open " + CHAT + " and )?(?:send )?(?:a )?(?:message|text)(?: to)? ";
        Matcher m;
        if ((m = match(t, start + "(.+?) (?:on|in) " + CHAT + " (?:saying|that says|say) (.+)")) != null) {
            return new Step("message", m.group(2), m.group(4), m.group(3));
        }
        if ((m = match(t, start + "(.+?) (?:saying|that says|say) (.+?)(?: (?:on|in) " + CHAT + ")?")) != null) {
            String app = m.group(4) != null ? m.group(4) : m.group(1) != null ? m.group(1) : "whatsapp";
            return new Step("message", m.group(2), m.group(3), app);
        }
        if ((m = match(t, "^send (.+?) to (.+?) (?:on|in) " + CHAT)) != null) {
            return new Step("message", m.group(2), m.group(1), m.group(3));
        }
        return null;
    }

    private static Step one(String p) {
        Matcher m;
        if ((m = match(p, "(?:turn|switch) (on|off) (?:the |my )?(?:flash ?light|flash|torch)(?: light)?")) != null
                || (m = match(p, "(?:turn|switch) (?:the |my )?(?:flash ?light|flash|torch)(?: light)? (on|off)")) != null
                || (m = match(p, "(?:flash ?light|flash light|torch) (on|off)")) != null) {
            return step("torch", m.group(1));
        }
        if (match(p, "(?:close|disable) (?:the |my )?(?:flash ?light|flash light|torch)") != null) return step("torch", "off");
        if (match(p, "enable (?:the |my )?(?:flash ?light|flash light|torch)") != null) return step("torch", "on");
        if ((m = match(p, "(close|disable|enable) (?:the |my )?" + TOGGLES)) != null) {
            return new Step("toggle", m.group(2), m.group(1).equals("enable") ? "on" : "off", "");
        }
        if ((m = match(p, "(?:turn|switch) (on|off) (?:the |my )?" + TOGGLES)) != null) {
            return new Step("toggle", m.group(2), m.group(1), "");
        }
        if ((m = match(p, "(?:turn|switch) (?:the |my )?" + TOGGLES + " (on|off)")) != null) {
            return new Step("toggle", m.group(1), m.group(2), "");
        }
        if (match(p, "(?:volume up|increase (?:the )?volume|turn up (?:the )?volume|turn (?:the )?volume up)") != null) return step("volume", "up");
        if (match(p, "(?:volume down|decrease (?:the )?volume|turn down (?:the )?volume|turn (?:the )?volume down)") != null) return step("volume", "down");
        if (match(p, "mute(?: (?:the )?(?:volume|phone|sound))?") != null) return step("volume", "mute");
        if (match(p, "stop|cancel|never ?mind|stop (?:it|the task|that)") != null) return step("cancel", "");
        if (match(p, "(?:read|what s on|what is on)(?: (?:the|my|this))? screen") != null) return step("read_screen", "");
        if ((m = match(p, "(?:highlight|where is|show me where(?: is)?) (?:the )?(.+?)(?: is| button)?")) != null) return step("highlight", m.group(1));
        if (match(p, "swipe (?:left|right)") != null) return step("swipe_" + p.substring(6), "");
        if (match(p, "(?:pause|stop|resume)(?: (?:the )?(?:video|music|song))|pause|resume|play (?:the )?(?:video|music|song)") != null) return step("media", "toggle");
        if (match(p, "next (?:video|song|track)") != null) return step("media", "next");
        if (match(p, "previous (?:video|song|track)") != null) return step("media", "previous");
        if (match(p, "(?:close|exit|quit|leave)(?: (?:the|this))?(?: youtube)? video|(?:go )?back from (?:the |this )?(?:youtube )?video") != null) return step("close_video", "");
        if (match(p, "(?:go )?back|go to (?:the )?previous (?:page|screen)") != null) return step("back", "");
        if (match(p, "(?:go )?(?:to )?home(?: screen)?|(?:close|exit)(?: (?:the|this))? app") != null) return step("home", "");
        if (match(p, "take (?:a )?screen ?shot") != null) return step("screenshot", "");
        if (match(p, "(?:show|open) (?:my |the )?notifications?(?: panel)?") != null) return step("notifications", "");
        if (match(p, "(?:show|open) (?:my |the )?(?:recent apps|recents)") != null) return step("recents", "");
        if (match(p, "lock (?:my |the )?(?:phone|screen)") != null) return step("lock", "");
        if (match(p, "(?:what s|what is|tell me)?(?: ?the)? ?time(?: is it)?|what time is it") != null) return step("time", "");
        if (match(p, "(?:what s |what is |check |tell me )?(?:my |the )?battery(?: level| percentage)?") != null) return step("battery", "");
        if ((m = match(p, "(search|play|find)(?: for)? (.+?) (?:on|in) (youtube|you tube|chrome|google|play store|spotify)")) != null) {
            String verb = m.group(1).equals("find") ? "search" : m.group(1);
            return new Step(verb, m.group(2), "", m.group(3));
        }
        if ((m = match(p, "(?:find|look up|search (?:the )?(?:web|internet|online) for|tell me about|find out about) (.+)")) != null) return step("find", m.group(1));
        if ((m = match(p, "(?:open|launch) (.+)")) != null) return step("open", m.group(1));
        if (match(p, "(?:click|tap|press)(?: on)?(?: the)? search(?: button| icon)?") != null) return step("submit", "");
        if ((m = match(p, "(search|play)(?: for)? (.+)")) != null) return step(m.group(1), m.group(2));
        if ((m = match(p, "(?:type|write) (.+)")) != null) return step("type", m.group(1));
        if ((m = match(p, "(?:click|tap|press)(?: on)?(?: the)? (.+)")) != null) return step("tap", m.group(1));
        if ((m = match(p, "scroll (up|down)")) != null) return step("scroll_" + m.group(1), "");
        return null;
    }

    private static Step step(String verb, String arg) {
        return new Step(verb, arg.trim(), "", "");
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

    static String squash(String s) {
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
