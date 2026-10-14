package org.blindassist.core;

import java.util.Locale;
import java.text.Normalizer;

/** Conservative, exact English contact-name and confirmation grammar. */
public final class ContactCallPolicy {
    private ContactCallPolicy() {}

    /** An explicit final call prefix may request name capture; background unknowns may not. */
    public static boolean needsNameCapture(String command,double minimum,double average) {
        return command!=null && command.startsWith("call ") && command.contains("[unk]")
            && Double.isFinite(minimum) && Double.isFinite(average)
            && minimum>=.75 && average>=.85 && average<=1;
    }

    public static String name(String raw) {
        if (raw == null) return "";
        String value = Normalizer.normalize(raw, Normalizer.Form.NFKD)
            .toLowerCase(Locale.ROOT)
            // Latin accents are frequently absent from speech recognition. Keep Indic vowel marks.
            .replaceAll("(?<=\\p{IsLatin})\\p{M}+", "")
            .replaceAll("[^\\p{L}\\p{M}\\p{N}]+", " ")
            .trim().replaceAll("\\s+", " ");
        if (value.length() < 2 || value.length() > 80 || value.split(" ").length > 8 || !value.matches(".*\\p{L}.*")) return "";
        // A saved "RK Sharma" and spoken "R K Sharma" share the same initials.
        value=value.replaceAll("\\b([a-z]) ([a-z])(?= |$)", "$1$2");
        return value;
    }

    /** Deduplicate common Indian local and +91 representations of the same 10-digit number. */
    public static String numberKey(String number) {
        if (number == null) return "";
        String digits = number.replaceAll("[^0-9]", "");
        if (digits.length() == 12 && digits.startsWith("91")) return digits.substring(2);
        return digits;
    }

    public static String lastFour(String number) {
        if (number == null) return "";
        String digits=number.replaceAll("[^0-9]", "");
        return digits.length() >= 4 ? digits.substring(digits.length()-4) : "";
    }

    /** A user must affirm the pending call within 30 seconds. */
    public static boolean pendingValid(long startedAtMs,long nowMs) {
        return startedAtMs>0 && nowMs>=startedAtMs && nowMs-startedAtMs<=30000;
    }
}
