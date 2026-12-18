package io.digisic.bank.model;

/* Where an audited action came from. Stored by name in audit_event.channel. */
public enum AuditChannel {
	WEB("Web", "fa-desktop", "info"),
	ANDROID("Android app", "fa-android", "success"),
	IOS("iOS app", "fa-apple", "primary"),
	WINDOWS("Windows app", "fa-windows", "info"),
	API("API client", "fa-code", "warning"),
	SYSTEM("System", "fa-cog", "");

	private final String label;
	private final String icon;
	private final String pill;

	AuditChannel(String label, String icon, String pill) {
		this.label = label;
		this.icon = icon;
		this.pill = pill;
	}

	public String getLabel() { return label; }
	public String getIcon() { return icon; }
	public String getPill() { return pill; }
	public boolean isMobile() { return this == ANDROID || this == IOS; }

	public static AuditChannel of(String name) {
		if (name == null) return null;
		try { return valueOf(name.trim().toUpperCase(java.util.Locale.ROOT)); } catch (IllegalArgumentException e) { return null; }
	}
}
