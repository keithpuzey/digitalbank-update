package io.digisic.bank.controller.web;

import java.security.Principal;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.platform.MyDemoAccess;

/** Back-office approval of My demo access for accounts marked as Perforce internal. Restricted to ROLE_ADMIN by the security configuration (/admin/**). */
@Controller
@RequestMapping("/admin/demo-access")
public class AdminDemoAccessController extends WebCommonController {

    @Autowired private MyDemoAccess access;

    @GetMapping
    public String page(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        model.addAttribute("pending", access.list(MyDemoAccess.PENDING));
        model.addAttribute("approved", access.list(MyDemoAccess.APPROVED));
        model.addAttribute("declined", access.list(null).stream()
                .filter(r -> MyDemoAccess.REJECTED.equals(r.get("status")) || MyDemoAccess.REVOKED.equals(r.get("status"))).toList());
        model.addAttribute("domain", access.domain());
        return "admin/demo-access";
    }

    /** Give the role to any existing user, whether or not they asked. */
    @PostMapping("/grant")
    public String grant(@RequestParam String username, Principal principal, RedirectAttributes ra) {
        String u = username == null ? "" : username.trim();
        try {
            if (u.isEmpty()) throw new IllegalStateException("Enter the user's account name (their sign-in email).");
            access.approve(principal.getName(), u);
            ra.addFlashAttribute("msg", u + " can now use My demo.");
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("bad", e.getMessage().startsWith("That user") ? "No user called '" + u + "' was found." : e.getMessage());
        }
        return "redirect:/admin/demo-access";
    }

    @PostMapping("/{action:approve|reject|revoke}")
    public String decide(@PathVariable String action, @RequestParam String username, Principal principal, RedirectAttributes ra) {
        try {
            switch (action) {
                case "approve" -> { access.approve(principal.getName(), username); ra.addFlashAttribute("msg", username + " can now use My demo."); }
                case "reject" -> { access.reject(principal.getName(), username); ra.addFlashAttribute("msg", "Request from " + username + " declined."); }
                default -> { access.revoke(principal.getName(), username); ra.addFlashAttribute("msg", "My demo access removed for " + username + "."); }
            }
        } catch (IllegalStateException e) {
            ra.addFlashAttribute("bad", e.getMessage());
        }
        return "redirect:/admin/demo-access";
    }
}
