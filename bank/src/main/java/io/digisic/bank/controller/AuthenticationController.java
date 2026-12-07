package io.digisic.bank.controller;

import java.time.Instant;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import io.digisic.bank.exception.RestBadRequestException;
import io.digisic.bank.service.UserService;
import io.digisic.bank.util.Constants;

@Validated
@RestController
public class AuthenticationController extends CommonController{

	private static final Logger LOG = LoggerFactory.getLogger(AuthenticationController.class);

	public static final String URI_API_AUTH_REFRESH = "/api/v1/auth/refresh";

	@Autowired
	UserService userService;

	/*
	 * Authenticate User and provide an auth token (username/password as query or form parameters).
	 */
	@PostMapping(Constants.URI_API_AUTH)
	public ResponseEntity<?> authenticateUser(@RequestParam(required=true) String username,
											  @RequestParam(required=true) String password){

		LOG.debug("API Authenticate User: User '" + username + "'");
		return ResponseEntity.ok(token(userService.authenticateUser(username, password)));
	}

	/*
	 * Authenticate User with a JSON body {"username": "...", "password": "..."}, so credentials
	 * are not sent in the URL.
	 */
	@PostMapping(value = Constants.URI_API_AUTH, consumes = MediaType.APPLICATION_JSON_VALUE)
	public ResponseEntity<?> authenticateUserJson(@RequestBody Credentials credentials) {

		// Body is required so requests without one go to the query-parameter variant above
		if (credentials.username == null || credentials.username.isBlank()
				|| credentials.password == null || credentials.password.isEmpty()) {
			throw new RestBadRequestException("username and password are required.");
		}
		LOG.debug("API Authenticate User (JSON): User '" + credentials.username + "'");
		return ResponseEntity.ok(token(userService.authenticateUser(credentials.username, credentials.password)));
	}

	/*
	 * Exchange a valid (not yet expired) token for a new one.
	 */
	@PostMapping(URI_API_AUTH_REFRESH)
	public ResponseEntity<?> refresh() {
		return ResponseEntity.ok(token(userService.issueToken(getAuthenticatedUser())));
	}

	private AuthenticationToken token(String jwt) {
		long seconds = userService.getTokenValiditySeconds();
		return new AuthenticationToken(jwt, seconds, Instant.now().plusSeconds(seconds).toString());
	}

	public static class Credentials {
		public String username;
		public String password;
	}

	/*
	 * Custom Response Body for Authentication Token
	 */
	private static class AuthenticationToken {
		private final String authToken;
		private final long expiresIn;
		private final String expiresAt;

		AuthenticationToken(String authToken, long expiresIn, String expiresAt) {
			this.authToken = authToken;
			this.expiresIn = expiresIn;
			this.expiresAt = expiresAt;
		}

		@SuppressWarnings("unused")
		public String getAuthToken() { return authToken; }
		@SuppressWarnings("unused")
		public String getTokenType() { return "Bearer"; }
		@SuppressWarnings("unused")
		public long getExpiresIn() { return expiresIn; }
		@SuppressWarnings("unused")
		public String getExpiresAt() { return expiresAt; }
	}
}
