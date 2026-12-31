package io.digisic.bank.platform;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.security.core.Authentication;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import jakarta.servlet.http.HttpServletRequest;

/** Public "Contact us" page. Signed-in users are sent to Notify admins; visitors can leave a message for the administrators. */
@Controller
public class ContactController {

    @Autowired private AdminMessages messages;

    private static boolean signedIn(Authentication a) { return a != null && a.isAuthenticated() && !(a instanceof AnonymousAuthenticationToken); }

    @GetMapping("/contact")
    public String form(Authentication auth, Model model) {
        if (signedIn(auth)) return "redirect:/notify-admin";
        model.addAttribute("maxSubject", AdminMessages.MAX_SUBJECT);
        model.addAttribute("maxBody", AdminMessages.MAX_BODY);
        return "demo/contact";
    }

    @PostMapping("/contact")
    public String send(Authentication auth, HttpServletRequest req, RedirectAttributes ra,
                       @RequestParam String name, @RequestParam String email, @RequestParam String subject, @RequestParam String body,
                       @RequestParam(required = false) String website) {
        if (signedIn(auth)) return "redirect:/notify-admin";
        if (website != null && !website.isBlank()) { // hidden field only a script fills in: pretend it worked
            ra.addFlashAttribute("msg", "Thank you. Your message was sent to the administrators.");
            return "redirect:/contact";
        }
        try {
            messages.sendVisitor(req, name, email, subject, body);
            ra.addFlashAttribute("msg", "Thank you. Your message was sent to the administrators.");
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("bad", e.getMessage());
            ra.addFlashAttribute("name", name); ra.addFlashAttribute("email", email);
            ra.addFlashAttribute("subject", subject); ra.addFlashAttribute("body", body);
        }
        return "redirect:/contact";
    }
}
