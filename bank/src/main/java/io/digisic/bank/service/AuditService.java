package io.digisic.bank.service;

import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import io.digisic.bank.model.AuditChannel;
import io.digisic.bank.util.ClientChannel;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.event.EventListener;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.event.AbstractAuthenticationFailureEvent;
import org.springframework.security.authentication.event.AuthenticationSuccessEvent;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import io.digisic.bank.model.AuditEvent;
import io.digisic.bank.repository.AuditEventRepository;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import jakarta.servlet.http.HttpServletRequest;

/*
 * Records security-relevant and money-movement events for the admin audit log.
 * Auditing must never break the business operation, so failures are only logged.
 */
@Service
public class AuditService {

	private static final Logger LOG = LoggerFactory.getLogger(AuditService.class);

	public static final String LOGIN_SUCCESS     = "LOGIN_SUCCESS";
	public static final String LOGIN_FAILURE     = "LOGIN_FAILURE";
	public static final String ADMIN_LOCK_USER   = "ADMIN_LOCK_USER";
	public static final String ADMIN_UNLOCK_USER = "ADMIN_UNLOCK_USER";
	public static final String ADMIN_RESET_PASS  = "ADMIN_RESET_PASSWORD";
	public static final String ADMIN_ROLE_CHANGE = "ADMIN_ROLE_CHANGE";
	public static final String ADMIN_FEATURE     = "ADMIN_FEATURE_FLAG";
	public static final String FEATURE_TOGGLE    = "FEATURE_TOGGLE";
	public static final String P2P_TRANSFER      = "P2P_TRANSFER";
	public static final String CARD_CONTROL      = "CARD_CONTROL";
	public static final String LOAN_APPLICATION  = "LOAN_APPLICATION";
	public static final String LOAN_PAYMENT      = "LOAN_PAYMENT";
	public static final String SAVINGS_GOAL      = "SAVINGS_GOAL";
	public static final String BUDGET            = "BUDGET";
	public static final String BILL_PAY          = "BILL_PAY";
	public static final String DISPUTE           = "TRANSACTION_DISPUTE";
	public static final String STATEMENT_EXPORT  = "STATEMENT_EXPORT";
	public static final String CURRENCY_PREFERENCE = "CURRENCY_PREFERENCE";
	public static final String ADMIN_FX_RATE     = "ADMIN_FX_RATE";

	@Autowired
	private AuditEventRepository repository;

	@Autowired
	private GeoLocationService geoLocation;

	/** Records an event performed by the currently authenticated user. */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(String action, String target, String details) {
		record(currentActor(), action, target, details, true);
	}

	/* Own transaction, so failures are still audited when the caller's transaction rolls back. */
	@Transactional(propagation = Propagation.REQUIRES_NEW)
	public void record(String actor, String action, String target, String details, boolean success) {
		try {
			AuditEvent event = new AuditEvent(actor, action, target, details, success);
			HttpServletRequest request = currentRequest();
			ClientChannel.Result channel = ClientChannel.detect(request);
			event.setChannel(channel.channel().name());
			event.setClient(channel.client());
			String ip = geoLocation.clientIp(request);
			event.setIpAddress(ip);
			event.setLocation(geoLocation.locate(ip));
			repository.save(event);
		} catch (RuntimeException e) {
			LOG.warn("Unable to write audit event {}: {}", action, e.getMessage());
		}
	}

	public Page<AuditEvent> search(String actor, String action, Date from, int page, int size) {
		return search(actor, action, null, from, page, size);
	}

	/* channel: an AuditChannel name, or "MOBILE" for Android + iOS; null/blank for all. */
	public Page<AuditEvent> search(String actor, String action, String channel, Date from, int page, int size) {
		Specification<AuditEvent> spec = (root, query, cb) -> {
			List<Predicate> p = new ArrayList<>();
			if ("MOBILE".equals(channel))
				p.add(root.get("channel").in(AuditChannel.ANDROID.name(), AuditChannel.IOS.name()));
			else if (AuditChannel.of(channel) != null)
				p.add(cb.equal(root.get("channel"), AuditChannel.of(channel).name()));
			if (actor != null && !actor.isBlank())
				p.add(cb.like(cb.lower(root.get("actor")), "%" + actor.trim().toLowerCase() + "%"));
			if (action != null && !action.isBlank())
				p.add(cb.equal(root.get("action"), action));
			if (from != null)
				p.add(cb.greaterThanOrEqualTo(root.get("timestamp"), from));
			return cb.and(p.toArray(new Predicate[0]));
		};
		return repository.findAll(spec, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "timestamp")));
	}

	/*
	 * Full audit log filter. Each include/exclude list is a set of values for one column:
	 * actions are action names, channels are AuditChannel names (or MOBILE for Android + iOS),
	 * locations are location strings. UNKNOWN matches rows with no channel or location. Empty lists are ignored.
	 */
	public record AuditQuery(String actor, List<String> actions, List<String> channels, List<String> locations,
			List<String> excludeActions, List<String> excludeChannels, List<String> excludeLocations,
			Date from, Date until) {}

	public Page<AuditEvent> search(AuditQuery q, int page, int size) {
		Specification<AuditEvent> spec = (root, query, cb) -> {
			List<Predicate> p = new ArrayList<>();
			if (q.actor() != null && !q.actor().isBlank())
				p.add(cb.like(cb.lower(root.get("actor")), "%" + q.actor().trim().toLowerCase() + "%"));
			addMatch(p, cb, root.get("action"), q.actions(), true);
			addMatch(p, cb, root.get("channel"), expandMobile(q.channels()), true);
			addMatch(p, cb, root.get("location"), q.locations(), true);
			addMatch(p, cb, root.get("action"), q.excludeActions(), false);
			addMatch(p, cb, root.get("channel"), expandMobile(q.excludeChannels()), false);
			addMatch(p, cb, root.get("location"), q.excludeLocations(), false);
			if (q.from() != null) p.add(cb.greaterThanOrEqualTo(root.get("timestamp"), q.from()));
			if (q.until() != null) p.add(cb.lessThan(root.get("timestamp"), q.until()));
			return cb.and(p.toArray(new Predicate[0]));
		};
		return repository.findAll(spec, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "timestamp")));
	}

	private static List<String> expandMobile(List<String> channels) {
		if (channels == null) return List.of();
		List<String> out = new ArrayList<>();
		for (String c : channels) {
			if ("MOBILE".equals(c)) { out.add(AuditChannel.ANDROID.name()); out.add(AuditChannel.IOS.name()); }
			else out.add(c);
		}
		return out;
	}

	/* include: column is one of the values; exclude: column is none of them. Rows with no value count as UNKNOWN. */
	private static void addMatch(List<Predicate> p, CriteriaBuilder cb, Path<String> path, Collection<String> values, boolean include) {
		if (values == null || values.isEmpty()) return;
		boolean unknown = values.contains(AuditActivityService.UNKNOWN);
		List<String> real = values.stream().filter(v -> !AuditActivityService.UNKNOWN.equals(v)).toList();
		Predicate in = real.isEmpty() ? cb.disjunction() : path.in(real);
		if (include) p.add(unknown ? cb.or(in, cb.isNull(path)) : in);
		else p.add(unknown ? cb.and(cb.isNotNull(path), cb.not(in)) : cb.or(cb.isNull(path), cb.not(in)));
	}

	public long countAllSince(Date since) {
		return repository.countByTimestampAfter(since);
	}

	public long countFailedSince(Date since) {
		return repository.countBySuccessAndTimestampAfter(false, since);
	}

	public long countSince(String action, Date since) {
		return repository.countByActionAndTimestampAfter(action, since);
	}

	public long countSince(String action, AuditChannel channel, Date since) {
		return repository.countByActionAndChannelAndTimestampAfter(action, channel.name(), since);
	}

	/** Events performed by, or targeting, the given user. */
	public List<AuditEvent> recentForUser(String username, int size) {
		Specification<AuditEvent> spec = (root, query, cb) -> cb.or(
				cb.equal(root.get("actor"), username), cb.equal(root.get("target"), username));
		return repository.findAll(spec, PageRequest.of(0, size, Sort.by(Sort.Direction.DESC, "timestamp"))).getContent();
	}

	@EventListener
	public void onLoginSuccess(AuthenticationSuccessEvent event) {
		// Keycloak sign-ins are recorded by the SSO handler once the local user is known (this event only has the token subject)
		if (event.getAuthentication() instanceof org.springframework.security.oauth2.client.authentication.OAuth2LoginAuthenticationToken) return;
		record(event.getAuthentication().getName(), LOGIN_SUCCESS, null, null, true);
	}

	@EventListener
	public void onLoginFailure(AbstractAuthenticationFailureEvent event) {
		record(String.valueOf(event.getAuthentication().getName()), LOGIN_FAILURE, null,
				event.getException().getClass().getSimpleName(), false);
	}

	private static HttpServletRequest currentRequest() {
		RequestAttributes attrs = RequestContextHolder.getRequestAttributes();
		return attrs instanceof ServletRequestAttributes sra ? sra.getRequest() : null;
	}

	private static String currentActor() {
		Authentication auth = SecurityContextHolder.getContext().getAuthentication();
		if (auth == null || auth instanceof AnonymousAuthenticationToken) return "system";
		return auth.getName();
	}
}
