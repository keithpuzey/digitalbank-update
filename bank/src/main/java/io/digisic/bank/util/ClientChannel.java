package io.digisic.bank.util;

import java.util.Locale;

import io.digisic.bank.model.AuditChannel;
import jakarta.servlet.http.HttpServletRequest;

/*
 * Works out which channel a request came from, for the audit log.
 *  - Mobile apps send X-Client-Platform: android|ios|windows and X-Client-Version (preferred, explicit).
 *  - Other /api/ calls are classified by User-Agent: OkHttp/Dalvik = Android, CFNetwork/Darwin/Alamofire = iOS,
 *    anything else (curl, Postman, test tools) = API.
 *  - Everything else is the web UI; the client is summarised as "<browser> on <OS>".
 *  - No request (scheduled jobs, startup) = SYSTEM.
 */
public final class ClientChannel {

	public static final String PLATFORM_HEADER = "X-Client-Platform";
	public static final String VERSION_HEADER = "X-Client-Version";
	static final int MAX_CLIENT_LENGTH = 160;

	private ClientChannel() {}

	public record Result(AuditChannel channel, String client) {}

	public static Result detect(HttpServletRequest request) {
		if (request == null) {
			return new Result(AuditChannel.SYSTEM, null);
		}
		String path = request.getRequestURI() == null ? "" : request.getRequestURI();
		String context = request.getContextPath() == null ? "" : request.getContextPath();
		if (path.startsWith(context)) path = path.substring(context.length());
		return detect(path, request.getHeader(PLATFORM_HEADER), request.getHeader(VERSION_HEADER), request.getHeader("User-Agent"));
	}

	static Result detect(String path, String platformHeader, String versionHeader, String userAgent) {
		String ua = userAgent == null ? "" : userAgent;
		String lowerUa = ua.toLowerCase(Locale.ROOT);
		String platform = platformHeader == null ? "" : platformHeader.trim().toLowerCase(Locale.ROOT);
		String version = clean(versionHeader);

		if (platform.equals("android")) return new Result(AuditChannel.ANDROID, appVersion(version));
		if (platform.equals("ios")) return new Result(AuditChannel.IOS, appVersion(version));
		if (platform.equals("windows")) return new Result(AuditChannel.WINDOWS, appVersion(version));

		if (path != null && path.startsWith("/api/")) {
			if (lowerUa.contains("okhttp") || lowerUa.contains("dalvik")) {
				return new Result(AuditChannel.ANDROID, truncate(ua));
			}
			if (lowerUa.contains("cfnetwork") || lowerUa.contains("darwin") || lowerUa.contains("alamofire")) {
				return new Result(AuditChannel.IOS, truncate(ua));
			}
			return new Result(AuditChannel.API, ua.isBlank() ? null : truncate(ua));
		}
		return new Result(AuditChannel.WEB, ua.isBlank() ? null : browser(lowerUa) + " on " + os(lowerUa));
	}

	/* The channel already says which app; the client column just carries its version. */
	private static String appVersion(String version) {
		return version == null ? null : truncate("Version " + version);
	}

	static String browser(String ua) {
		if (ua.contains("edg/")) return "Edge";
		if (ua.contains("opr/") || ua.contains("opera")) return "Opera";
		if (ua.contains("firefox/") || ua.contains("fxios/")) return "Firefox";
		if (ua.contains("chrome/") || ua.contains("crios/")) return "Chrome";
		if (ua.contains("safari/")) return "Safari";
		if (ua.contains("curl/")) return "curl";
		return "Browser";
	}

	static String os(String ua) {
		if (ua.contains("android")) return "Android";
		if (ua.contains("iphone") || ua.contains("ipad")) return "iOS";
		if (ua.contains("windows")) return "Windows";
		if (ua.contains("mac os x") || ua.contains("macintosh")) return "macOS";
		if (ua.contains("cros")) return "ChromeOS";
		if (ua.contains("linux")) return "Linux";
		return "unknown OS";
	}

	private static String clean(String v) {
		if (v == null) return null;
		String s = v.replaceAll("[^A-Za-z0-9 ._()+-]", "").trim();
		return s.isEmpty() ? null : truncate(s);
	}

	private static String truncate(String s) {
		return s.length() <= MAX_CLIENT_LENGTH ? s : s.substring(0, MAX_CLIENT_LENGTH);
	}
}
