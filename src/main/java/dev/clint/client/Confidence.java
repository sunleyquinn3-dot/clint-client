package dev.clint.client;

/** Readable confidence levels. CONFIRMED is only ever set by the user. */
public enum Confidence {
    UNLIKELY("Unlikely", 0xFF9E9E9E),
    POSSIBLE("Possible", 0xFFFFEB3B),
    LIKELY("Likely", 0xFFFF9800),
    DEFINITE("Definite", 0xFFF44336);

    public final String label;
    public final int color;

    Confidence(String label, int color) {
        this.label = label;
        this.color = color;
    }

    /** Scores never reach DEFINITE on their own, however high they are. */
    public static Confidence of(int score, int possibleAt, int likelyAt, boolean userConfirmed) {
        if (userConfirmed) {
            return DEFINITE;
        }
        if (score >= likelyAt) {
            return LIKELY;
        }
        return score >= possibleAt ? POSSIBLE : UNLIKELY;
    }
}
