package ma.entraide.suivi.service;

import java.text.Normalizer;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Password rules: 12 to 100 characters with an upper case letter, a lower case letter, a digit and a special character,
 * and nothing predictable (common words, keyboard / number sequences, repetitions, parts of the account's e-mail or province).
 */
public final class PasswordPolicy {
    private PasswordPolicy() {}

    public static final int MIN_LENGTH = 12, MAX_LENGTH = 100;

    /** Fragments that make a password predictable wherever they appear (compared on lower-case letters and digits only). */
    private static final List<String> COMMON = List.of(
            "entraide", "nationale", "cooperation", "password", "motdepasse", "azerty", "qwerty", "admin", "welcome", "bienvenue",
            "maroc", "morocco", "marocain", "soleil", "iloveyou", "letmein", "changeme", "monmotdepasse", "secret", "suivi",
            "beneficiaire", "collecte", "123456", "654321", "000000", "111111", "123123", "abcdef");

    /** Composition only (length, upper, lower, digit, special). */
    public static boolean isStrong(String p) {
        if (p == null || p.length() < MIN_LENGTH || p.length() > MAX_LENGTH) return false;
        boolean up = false, low = false, dig = false, special = false;
        for (char c : p.toCharArray()) {
            if (Character.isUpperCase(c)) up = true;
            else if (Character.isLowerCase(c)) low = true;
            else if (Character.isDigit(c)) dig = true;
            else special = true;
        }
        return up && low && dig && special;
    }

    /**
     * Predictable: contains a common fragment, a run of 4 identical characters or 4 consecutive characters (1234, abcd, dcba),
     * a part (4+ letters) of the e-mail, or the name of the account's province.
     */
    public static boolean isPredictable(String password, String email, String... provinceNames) {
        String n = fold(password), l = leet(n);
        for (String c : COMMON) if (n.contains(c) || l.contains(c)) return true;
        if (hasRun(n)) return true;
        List<String> own = new ArrayList<>();
        if (email != null) for (String t : email.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
            String x = fold(t).replaceAll("[0-9]", "");
            if (x.length() >= 4) own.add(x);
        }
        for (String name : provinceNames) {
            if (name == null || name.isBlank()) continue;
            String whole = fold(name);
            if (whole.length() >= 3) own.add(whole);
            for (String t : name.split("[^\\p{L}0-9]+")) { String x = fold(t); if (x.length() >= 4) own.add(x); }
        }
        for (String o : own) if (n.contains(o) || l.contains(o)) return true;
        return false;
    }

    /** Lower case, accents removed, only letters and digits. */
    static String fold(String s) {
        if (s == null) return "";
        return Normalizer.normalize(s, Normalizer.Form.NFD).replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
    }

    /** Undoes the usual substitutions (@ is dropped by fold, so "entr@ide" is caught through its "a" as well). */
    static String leet(String s) {
        return s.replace('0', 'o').replace('1', 'i').replace('3', 'e').replace('4', 'a').replace('5', 's').replace('7', 't');
    }

    private static boolean hasRun(String s) {
        int same = 1, up = 1, down = 1;
        for (int i = 1; i < s.length(); i++) {
            int d = s.charAt(i) - s.charAt(i - 1);
            same = d == 0 ? same + 1 : 1;
            up = d == 1 ? up + 1 : 1;
            down = d == -1 ? down + 1 : 1;
            if (same >= 4 || up >= 4 || down >= 4) return true;
        }
        return false;
    }
}
