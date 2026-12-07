package io.digisic.bank.security;

import java.io.IOException;
import java.util.Collections;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import io.digisic.bank.exception.RestInvalidArguementException;
import io.digisic.bank.util.Constants;

public class JwtTokenFilter extends OncePerRequestFilter {

	private static final Logger LOG = LoggerFactory.getLogger(JwtTokenFilter.class);

	private JwtTokenProvider jwtTokenProvider;

	  public JwtTokenFilter(JwtTokenProvider jwtTokenProvider) {
	    this.jwtTokenProvider = jwtTokenProvider;
	  }

	  @Override
	  protected void doFilterInternal(HttpServletRequest httpServletRequest, HttpServletResponse httpServletResponse, FilterChain filterChain) throws ServletException, IOException {
	    
		  String token = jwtTokenProvider.resolveToken(httpServletRequest);
		  if (LOG.isDebugEnabled()) {
			  int headerCount = Collections.list(httpServletRequest.getHeaders(Constants.API_AUTH_HEADER)).size();
			  LOG.debug("JWT request: authorizationHeaderCount={}, bearerPrefixRecognized={}, tokenNonEmpty={}",
					  headerCount, token != null, token != null && !token.isEmpty());
		  }
	    
		  try {
			  
			  if (token != null && jwtTokenProvider.validateToken(token)) {
				  Authentication auth = jwtTokenProvider.getAuthentication(token);
				  SecurityContextHolder.getContext().setAuthentication(auth);
				  LOG.debug("JWT authentication established: authenticated={}", auth.isAuthenticated());
			  }
	    } catch (RestInvalidArguementException ex) {
	    	
	      // this is very important, since it guarantees the user is not authenticated at all
	      SecurityContextHolder.clearContext();
	      LOG.debug("JWT rejected: invalid or expired token; returning HTTP 401");
	      
	      // 401 tells clients to sign in again (403 is reserved for "signed in but not allowed")
	      
	      httpServletResponse.setStatus(HttpStatus.UNAUTHORIZED.value());
	      
	      httpServletResponse.setContentType("application/json");
	      
	      httpServletResponse.getWriter().write("{\"status\":401,\"error\":\"Unauthorized\",\"message\":\"Invalid or expired token. Please sign in again.\"}");
	      
	      return;
	    }

		LOG.debug("JWT filter continuing: authenticationPresent={}",
				SecurityContextHolder.getContext().getAuthentication() != null);
	    filterChain.doFilter(httpServletRequest, httpServletResponse);
	  }

}
