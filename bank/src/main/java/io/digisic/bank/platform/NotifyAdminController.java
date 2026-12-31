package io.digisic.bank.platform;

import java.security.Principal;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** "Notify admins": any signed-in user can send a message to the administrator team (avatar menu in the bank and in every demo). */
@Controller
public class NotifyAdminController {

    @Autowired private AdminMessages messages;

    @GetMapping("/notify-admin")
    public String form(Model model) {
        model.addAttribute("maxSubject", AdminMessages.MAX_SUBJECT);
        model.addAttribute("maxBody", AdminMessages.MAX_BODY);
        return "demo/notify-admin";
    }

    @PostMapping("/notify-admin")
    public String send(Principal p, @RequestParam String subject, @RequestParam String body, RedirectAttributes ra) {
        try {
            messages.send(p.getName(), subject, body);
            ra.addFlashAttribute("msg", "Thank you. Your message was sent to the administrators.");
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("bad", e.getMessage());
            ra.addFlashAttribute("subject", subject);
            ra.addFlashAttribute("body", body);
        }
        return "redirect:/notify-admin";
    }
}
