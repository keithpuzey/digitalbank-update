package io.digisic.bank.feature;

public enum Feature {
    // key, menu label, font-awesome icon, badge lifetime (minutes)
    NEW_DEPOSIT_BADGE("new-deposit-badge", "Highlight New Deposits", "fa-star-o", 2, false),
    // Adds a per-page CSRF token to every form (for HAR / correlation demos)
    CORRELATION_MODE("correlation-mode", "Correlation mode (CSRF tokens)", "fa-random", 0, true),
    // Lets Bill Pay schedules repeat (weekly / every 2 weeks / monthly) and lets the scheduler run them. On by default.
    RECURRING_PAYMENTS("recurring-payments", "Recurring payments", "fa-repeat", 0, true);
    // Future features: add a line here

    private final String key, label, icon;
    private final boolean defaultEnabled;
    private final int durationMinutes;

    Feature(String key, String label, String icon, int durationMinutes, boolean defaultEnabled) {
        this.defaultEnabled = defaultEnabled;
        this.key = key; this.label = label; this.icon = icon; this.durationMinutes = durationMinutes;
    }
    /** Value used until a user (or the admin back office) sets the flag explicitly. */
    public boolean isDefaultEnabled() { return defaultEnabled; }
    public String getKey() { return key; }
    public String getLabel() { return label; }
    public String getIcon() { return icon; }
    public int getDurationMinutes() { return durationMinutes; }
    public long getDurationMs() { return durationMinutes * 60_000L; }

    public static Feature fromKey(String key) {
        for (Feature f : values()) if (f.key.equals(key)) return f;
        throw new IllegalArgumentException("Unknown feature: " + key);
    }
}