package io.digisic.bank.service;

import java.net.InetAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;

/*
 * Resolves the client IP of a web request and a human readable location for it.
 * Loopback/private addresses are labelled locally; public addresses are looked up
 * through a configurable IP geolocation service and cached in memory.
 */
@Service
public class GeoLocationService {

	private static final Logger LOG = LoggerFactory.getLogger(GeoLocationService.class);

	public static final String LOCALHOST       = "Localhost";
	public static final String PRIVATE_NETWORK = "Private network";
	public static final String UNKNOWN         = "Unknown";

	private static final Pattern IP_LITERAL = Pattern.compile("^[0-9a-fA-F:.]{2,45}$");
	private static final int MAX_CACHE = 5000;

	private final boolean enabled;
	private final String urlTemplate;
	private final Duration timeout;
	private final HttpClient http;
	private final ObjectMapper mapper = new ObjectMapper();
	private final Map<String, String> cache = new ConcurrentHashMap<>();

	public GeoLocationService(
			@Value("${io.digisic.audit.geo.enabled:true}") boolean enabled,
			@Value("${io.digisic.audit.geo.url:http://ip-api.com/json/{ip}?fields=status,city,regionName,country}") String urlTemplate,
			@Value("${io.digisic.audit.geo.timeout-ms:1500}") long timeoutMs) {
		this.enabled = enabled;
		this.urlTemplate = urlTemplate;
		this.timeout = Duration.ofMillis(timeoutMs);
		this.http = HttpClient.newBuilder().connectTimeout(timeout).build();
	}

	/** Client IP, honouring the first X-Forwarded-For / X-Real-IP hop set by a proxy or ingress. */
	public String clientIp(HttpServletRequest request) {
		if (request == null) return null;
		String ip = firstHop(request.getHeader("X-Forwarded-For"));
		if (ip == null) ip = firstHop(request.getHeader("X-Real-IP"));
		if (ip == null) ip = request.getRemoteAddr();
		return isIpLiteral(ip) ? ip : null;
	}

	public String locate(String ip) {
		if (ip == null || !isIpLiteral(ip)) return null;
		InetAddress addr;
		try {
			addr = InetAddress.getByName(ip); // literal only, so no DNS lookup
		} catch (Exception e) {
			return UNKNOWN;
		}
		if (addr.isLoopbackAddress() || addr.isAnyLocalAddress()) return LOCALHOST;
		if (addr.isSiteLocalAddress() || addr.isLinkLocalAddress() || isUniqueLocalV6(addr)) return PRIVATE_NETWORK;
		if (!enabled) return null;

		String cached = cache.get(ip);
		if (cached != null) return cached;
		String location = lookup(ip);
		if (location != null) {
			if (cache.size() >= MAX_CACHE) cache.clear();
			cache.put(ip, location);
		}
		return location == null ? UNKNOWN : location;
	}

	private String lookup(String ip) {
		try {
			HttpRequest req = HttpRequest.newBuilder(URI.create(urlTemplate.replace("{ip}", ip)))
					.timeout(timeout).GET().build();
			HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
			if (res.statusCode() != 200) return null;
			JsonNode json = mapper.readTree(res.body());
			if (json.hasNonNull("status") && !"success".equals(json.get("status").asText())) return UNKNOWN;
			StringBuilder sb = new StringBuilder();
			for (String field : new String[] { "city", "regionName", "country" }) {
				String v = json.path(field).asText("");
				if (!v.isBlank()) sb.append(sb.length() > 0 ? ", " : "").append(v);
			}
			return sb.length() > 0 ? sb.toString() : UNKNOWN;
		} catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			return null;
		} catch (Exception e) {
			LOG.debug("IP geolocation lookup failed for {}: {}", ip, e.getMessage());
			return null;
		}
	}

	private static String firstHop(String header) {
		if (header == null || header.isBlank()) return null;
		String first = header.split(",")[0].trim();
		return first.isEmpty() || "unknown".equalsIgnoreCase(first) ? null : first;
	}

	private static boolean isIpLiteral(String ip) {
		return ip != null && IP_LITERAL.matcher(ip).matches() && (ip.indexOf('.') >= 0 || ip.indexOf(':') >= 0);
	}

	private static boolean isUniqueLocalV6(InetAddress addr) {
		byte[] b = addr.getAddress();
		return b.length == 16 && (b[0] & 0xFE) == 0xFC;
	}
}
