package io.digisic.bank.controller.web;

import java.security.Principal;
import java.util.List;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.model.Notification;
import io.digisic.bank.model.security.Users;
import io.digisic.bank.service.NotificationService;
import io.digisic.bank.service.UserService;

/*
 * Notification centre (/notifications) plus the actions used by the header bell.
 * Requests sent with an X-Requested-With header (the bell's fetch calls) get a 204 instead
 * of a redirect, so the bell can update in place.
 */
@Controller
@RequestMapping("/notifications")
public class WebNotificationController extends WebCommonController {

	private static final String REDIRECT = "redirect:/notifications";
	private static final String AJAX_HEADER = "X-Requested-With";

	@Autowired private NotificationService notificationService;
	@Autowired private UserService userService;

	@GetMapping
	public String list(Principal principal, Model model, @RequestParam(required = false) String filter) {
		setDisplayDefaults(principal, model);
		Users user = userService.findByUsername(principal.getName());
		boolean unreadOnly = "unread".equals(filter);
		List<Notification> all = notificationService.all(user);
		List<Notification> shown = unreadOnly ? all.stream().filter(n -> !n.isRead()).toList() : all;
		model.addAttribute("filter", unreadOnly ? "unread" : "all");
		model.addAttribute("totalCount", all.size());
		model.addAttribute("readCount", all.stream().filter(Notification::isRead).count());
		model.addAttribute("groups", notificationService.groupByDay(shown));
		return "notifications";
	}

	/* Marks the notification read and goes to its link (or back to the list if it has none). */
	@GetMapping("/{id}/open")
	public String open(Principal principal, @PathVariable("id") String id) {
		Notification n = notificationService.open(userService.findByUsername(principal.getName()), WebBillPayController.parseId(id));
		if (n != null && NotificationService.isSafeLink(n.getLink())) {
			return "redirect:" + n.getLink();
		}
		return REDIRECT;
	}

	@PostMapping("/{id}/read")
	public String markRead(Principal principal, @PathVariable("id") String id,
						   @RequestParam(defaultValue = "true") boolean read,
						   @RequestParam(required = false) String filter) {
		notificationService.setRead(userService.findByUsername(principal.getName()), WebBillPayController.parseId(id), read);
		return back(filter);
	}

	@PostMapping(value = "/{id}/read", headers = AJAX_HEADER)
	public ResponseEntity<Void> markReadAjax(Principal principal, @PathVariable("id") String id,
											 @RequestParam(defaultValue = "true") boolean read) {
		notificationService.setRead(userService.findByUsername(principal.getName()), WebBillPayController.parseId(id), read);
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/read-all")
	public String markAllRead(Principal principal, RedirectAttributes ra) {
		int n = notificationService.markAllRead(userService.findByUsername(principal.getName()));
		ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, n == 0 ? "You're all caught up."
				: n + " notification" + (n == 1 ? "" : "s") + " marked as read.");
		return REDIRECT;
	}

	@PostMapping(value = "/read-all", headers = AJAX_HEADER)
	public ResponseEntity<Void> markAllReadAjax(Principal principal) {
		notificationService.markAllRead(userService.findByUsername(principal.getName()));
		return ResponseEntity.noContent().build();
	}

	@PostMapping("/{id}/delete")
	public String delete(Principal principal, @PathVariable("id") String id,
						 @RequestParam(required = false) String filter) {
		notificationService.delete(userService.findByUsername(principal.getName()), WebBillPayController.parseId(id));
		return back(filter);
	}

	@PostMapping("/clear-read")
	public String clearRead(Principal principal, RedirectAttributes ra) {
		int n = notificationService.clearRead(userService.findByUsername(principal.getName()));
		ra.addFlashAttribute(MODEL_ATT_SUCCESS_MSG, n == 0 ? "There were no read notifications to clear."
				: n + " read notification" + (n == 1 ? "" : "s") + " cleared.");
		return REDIRECT;
	}

	private static String back(String filter) {
		return "unread".equals(filter) ? REDIRECT + "?filter=unread" : REDIRECT;
	}
}
