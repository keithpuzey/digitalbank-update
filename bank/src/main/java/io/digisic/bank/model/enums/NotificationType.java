package io.digisic.bank.model.enums;

/*
 * Stored by ordinal (Notification has no @Enumerated), so new values must only ever be appended.
 */
public enum NotificationType {

	WARNING("warning", "fa-exclamation-triangle", "warning", "Heads up"),
	ALERT("alert", "fa-bell", "danger", "Alert"),
	PAYMENT_RECEIVED("payment_received", "fa-arrow-down", "success", "Money received"),
	NEW_ACCOUNT("new_account", "fa-university", "primary", "Accounts"),
	LOAN("loan", "fa-file-text-o", "info", "Loans"),
	BILL_PAY("bill_pay", "fa-calendar-check-o", "primary", "Bill Pay"),
	DISPUTE("dispute", "fa-flag", "warning", "Disputes"),
	GOAL("goal", "fa-trophy", "success", "Savings goals");

	private final String typeName;
	private final String icon;
	private final String tone;
	private final String label;

	NotificationType(final String typeName, String icon, String tone, String label) {
		this.typeName = typeName;
		this.icon = icon;
		this.tone = tone;
		this.label = label;
	}

	/* Font Awesome 4.7 icon class */
	public String getIcon() { return icon; }
	/* Colour tone used by the notification UI: primary, success, warning, danger or info */
	public String getTone() { return tone; }
	public String getLabel() { return label; }

	@Override
	public String toString() {
		return typeName;
	}
}
