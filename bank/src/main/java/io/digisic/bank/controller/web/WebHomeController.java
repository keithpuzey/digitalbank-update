package io.digisic.bank.controller.web;

import java.security.Principal;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import java.math.BigDecimal;
import java.time.LocalTime;
import java.util.ArrayList;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.UserProfile;
import io.digisic.bank.model.security.Role;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.AccountService;
import io.digisic.bank.service.AdminService;
import io.digisic.bank.service.UserService;
import io.digisic.bank.util.Constants;
import io.digisic.bank.util.Messages;
import io.digisic.bank.util.Patterns;


@Controller
public class WebHomeController extends WebCommonController {

	@org.springframework.beans.factory.annotation.Autowired private io.digisic.bank.platform.VerticalRegistry verticalRegistry;

	/** Which brand panel the registration pages show: a demo (its key), "all" (generic) or none (Digital Bank). */
	private String demoContext(Model model, String demo) {
		if (demo == null || demo.isBlank() || "financial".equals(demo)) return null;
		if ("all".equals(demo)) { model.addAttribute("demoKey", "all"); model.addAttribute("demoAll", true); return "all"; }
		io.digisic.bank.platform.VerticalDef v = verticalRegistry.get(demo);
		if (v == null || v.builtIn) return null;
		model.addAttribute("demoKey", v.key);
		model.addAttribute("demoV", v);
		return v.key;
	}

	
	private static final Logger LOG = LoggerFactory.getLogger(WebHomeController.class);
	
	
	@Autowired
	private UserService userService;
	
	@Autowired
	private AccountService accountService;

	@Autowired
	private AdminService adminService;
	
	/*
	 * Login Page
	 */
	@GetMapping(Constants.URI_LOGIN)
	public String login(Model model) {
		
		model.addAttribute(MODEL_ATT_USER, new Users());
    
		return Constants.VIEW_LOGIN;
	}
	
	/*
	 * Registration Page
	 */
	@org.springframework.beans.factory.annotation.Autowired
	private io.digisic.bank.platform.MyDemoAccess myDemoAccess;
	@Autowired
	private io.digisic.bank.platform.SignupLimiter signupLimiter;

	@GetMapping(Constants.URI_SIGNUP)
	public String signup(Model model, @org.springframework.web.bind.annotation.RequestParam(required = false) String demo) {
		demoContext(model, demo);
		model.addAttribute(MODEL_ATT_USER, new Users());
		model.addAttribute(MODEL_ATT_USER_PROFILE, new UserProfile());
		model.addAttribute("perforceInternal", false);
		model.addAttribute("perforceDomain", myDemoAccess.domain());
		
		// Add format patterns
	    model.addAttribute(MODEL_ATT_PATTERN_SSN, Patterns.USER_SSN);
	    model.addAttribute(MODEL_ATT_PATTERN_EMAIL, Patterns.USER_EMAIL);
	    model.addAttribute(MODEL_ATT_PATTERN_PASSWORD, Patterns.USER_PASSWORD);
	    model.addAttribute(MODEL_ATT_PATTERN_DOB, Patterns.USER_DOB);
	    model.addAttribute(MODEL_ATT_PATTERN_SSN_MSG, Messages.USER_SSN_FORMAT);
	    model.addAttribute(MODEL_ATT_PATTERN_PASSWORD_MSG, Messages.USER_PASSWORD_FORMAT);
    
		return Constants.VIEW_SIGNUP;
	}
  
	/*
	 * Registration Page
	 */
	@PostMapping(Constants.URI_SIGNUP)
	public String signup(Model model,
						 @ModelAttribute(MODEL_ATT_USER) Users newUser, 
						 @ModelAttribute(MODEL_ATT_USER_PROFILE) UserProfile newProfile,
						 @org.springframework.web.bind.annotation.RequestParam(required = false) String demo,
						 @org.springframework.web.bind.annotation.RequestParam(required = false) String perforceInternal,
						 @org.springframework.web.bind.annotation.RequestParam(required = false) String perforceEmail,
						 jakarta.servlet.http.HttpServletRequest request) {
		demoContext(model, demo);
		boolean bError = false;
		if (signupLimiter.exceeded(request)) {
			model.addAttribute(MODEL_ATT_ERROR_MSG, io.digisic.bank.platform.SignupLimiter.MESSAGE);
			bError = true;
		}
		boolean internal = "true".equals(perforceInternal);
		model.addAttribute("perforceInternal", internal);
		model.addAttribute("perforceEmail", perforceEmail);
		model.addAttribute("perforceDomain", myDemoAccess.domain());
		if (internal && !myDemoAccess.validEmail(perforceEmail)) {
			model.addAttribute(MODEL_ATT_ERROR_MSG, "Enter your Perforce email address (it must end in @" + myDemoAccess.domain() + "), or untick Perforce internal.");
			bError = true;
		}
    
		// Set the email address to also be the username
		newUser.setUsername(newProfile.getEmailAddress());
    
	    LOG.debug("Signup POST begin: ");
	    LOG.debug("User: " + newUser);
	    LOG.debug("Profile: " + newProfile);
    
	    // Add user objects to the model
	    model.addAttribute(MODEL_ATT_USER, newUser);
	    model.addAttribute(MODEL_ATT_USER_PROFILE, newProfile);
	    
	    // If email already exists then return error
	    if (userService.checkEmailAdressExists(newProfile.getEmailAddress())) {
	    	
	    	// Return error
			model.addAttribute(MODEL_ATT_ERROR_MSG, Messages.USER_EMAIL_EXISTS);
	    	bError = true;
	    }
	        
	    // If SSN already exists then return an error
	    if (userService.checkSsnExists(newProfile.getSsn())) {
	    	
	    	// Return error
			model.addAttribute(MODEL_ATT_ERROR_MSG, Messages.USER_SSN_EXISTS);
	    	bError = true;
	    }
	    
	    LOG.debug("Signup POST End: ");
    
	    // if we have an error go back to sign up page
	    if (bError) {
	    	
	    	// Add format patterns
		    model.addAttribute(MODEL_ATT_PATTERN_SSN, Patterns.USER_SSN);
		    model.addAttribute(MODEL_ATT_PATTERN_EMAIL, Patterns.USER_EMAIL);
		    model.addAttribute(MODEL_ATT_PATTERN_PASSWORD, Patterns.USER_PASSWORD);
		    model.addAttribute(MODEL_ATT_PATTERN_DOB, Patterns.USER_DOB);
		    model.addAttribute(MODEL_ATT_PATTERN_SSN_MSG, Messages.USER_SSN_FORMAT);
		    model.addAttribute(MODEL_ATT_PATTERN_PASSWORD_MSG, Messages.USER_PASSWORD_FORMAT);
		    
	    	return Constants.VIEW_SIGNUP;
	    }
	    
	    // Add format patterns
	    model.addAttribute(MODEL_ATT_PATTERN_PHONE, Patterns.USER_PHONE_REQ);
	    model.addAttribute(MODEL_ATT_PATTERN_PHONE_MSG, Messages.USER_PHONE_GENERIC_FORMAT);
	    
	    return Constants.VIEW_REGISTER;
	}
  
	@GetMapping(Constants.URI_REGISTER)
	public String register(Model model, @org.springframework.web.bind.annotation.RequestParam(required = false) String demo) {
		demoContext(model, demo);
		// Since this a a registration process, add user object and send them to signup
		model.addAttribute("perforceInternal", false);
		model.addAttribute("perforceDomain", myDemoAccess.domain());
		model.addAttribute(MODEL_ATT_USER, new Users());
		model.addAttribute(MODEL_ATT_USER_PROFILE, new UserProfile());
		
		// Add format patterns
	    model.addAttribute(MODEL_ATT_PATTERN_SSN, Patterns.USER_SSN);
	    model.addAttribute(MODEL_ATT_PATTERN_EMAIL, Patterns.USER_EMAIL);
	    model.addAttribute(MODEL_ATT_PATTERN_PASSWORD, Patterns.USER_PASSWORD);
	    model.addAttribute(MODEL_ATT_PATTERN_DOB, Patterns.USER_DOB);
	    model.addAttribute(MODEL_ATT_PATTERN_SSN_MSG, Messages.USER_SSN_FORMAT);
	    model.addAttribute(MODEL_ATT_PATTERN_PASSWORD_MSG, Messages.USER_PASSWORD_FORMAT);
    
		return Constants.VIEW_SIGNUP;
	}
  
	@PostMapping(Constants.URI_REGISTER)
	public String register(Model model,
						   @ModelAttribute(MODEL_ATT_USER) Users newUser, 
						   @ModelAttribute(MODEL_ATT_USER_PROFILE) UserProfile newProfile,
						   @org.springframework.web.bind.annotation.RequestParam(required = false) String demo,
						   @org.springframework.web.bind.annotation.RequestParam(required = false) String perforceInternal,
						   @org.springframework.web.bind.annotation.RequestParam(required = false) String perforceEmail,
						   jakarta.servlet.http.HttpServletRequest request) {
		String dk = demoContext(model, demo);
		newUser.setUserProfile(newProfile);
		if (signupLimiter.exceeded(request)) {
			model.addAttribute(MODEL_ATT_ERROR_MSG, io.digisic.bank.platform.SignupLimiter.MESSAGE);
			model.addAttribute(MODEL_ATT_USER, newUser);
			model.addAttribute(MODEL_ATT_USER_PROFILE, newProfile);
			model.addAttribute("perforceInternal", "true".equals(perforceInternal));
			model.addAttribute("perforceEmail", perforceEmail);
			model.addAttribute("perforceDomain", myDemoAccess.domain());
			return Constants.VIEW_SIGNUP;
		}
    
		LOG.debug("Registering new User: " + newUser);
    
		userService.createUser(newUser, Role.ROLE_USER);
		// API role lets web sign-ups also use the mobile app
		userService.addRole(newUser, Role.ROLE_API);
		signupLimiter.record(request);
		// Perforce internal: a request for My demo that an administrator approves. No ticked box, or a bad address, means no request.
		boolean internal = "true".equals(perforceInternal) && myDemoAccess.validEmail(perforceEmail);
		myDemoAccess.registered(newUser.getUsername(), internal, perforceEmail);
		model.addAttribute(MODEL_ATT_USER, newUser);
		model.addAttribute(MODEL_ATT_SUCCESS_MSG, Messages.USER_REGIST_SUCC);
   
		LOG.debug("User Registered: " + newUser);

		// Registered from a demo: send them back to that demo (or the main page) rather than the bank login
		if (dk != null) return "all".equals(dk) ? "redirect:/?registered" : "redirect:/demo/" + dk + "?registered";
    
		return Constants.VIEW_LOGIN;
	}
  
	@GetMapping(Constants.URI_HOME)
	public String home(Principal principal, Model model) {
    
		this.setDisplayDefaults(principal, model);
		
		// Get the user that has been authenticated
		Users user = userService.findByUsername(principal.getName());
		
		// Balance Summary Chart Data
		model.addAttribute(MODEL_ATT_CHART_ACCT_BAL, accountService.getChartDataAccountBalanceSummary(user));
		model.addAttribute(MODEL_ATT_CHART_CRED_VS_DEB, accountService.getChartDataCreditVsDebit(user));
		model.addAttribute(MODEL_ATT_CHART_TRANS_BY_CAT, accountService.getChartDataTransactionByCategory(user));

		// Summary hero, account tiles and recent activity
		List<Account> depositAccounts = new ArrayList<>(accountService.getCheckingAccounts(user));
		depositAccounts.addAll(accountService.getSavingsAccounts(user));
		model.addAttribute("homeAccounts", depositAccounts);
		model.addAttribute("homeTotalBalance", depositAccounts.stream()
				.map(a -> a.getCurrentBalance() == null ? BigDecimal.ZERO : a.getCurrentBalance())
				.reduce(BigDecimal.ZERO, BigDecimal::add));
		AdminService.TransactionFilter recent = new AdminService.TransactionFilter();
		recent.userId = user.getId();
		model.addAttribute("homeRecentTransactions", adminService.recentTransactions(recent, 6));
		int hour = LocalTime.now().getHour();
		model.addAttribute("greeting", hour < 12 ? "Good morning" : hour < 18 ? "Good afternoon" : "Good evening");
    
		return Constants.VIEW_HOME;
	}
	
}
