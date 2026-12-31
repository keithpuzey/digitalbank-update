package io.digisic.bank.controller.web;

import java.security.Principal;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import io.digisic.bank.platform.AdminMessages;

/** Back-office panel listing the messages users sent with Notify admins, and who sent them. Restricted to ROLE_ADMIN (/admin/**). */
@Controller
@RequestMapping("/admin/messages")
public class AdminMessagesController extends WebCommonController {

    @Autowired private AdminMessages messages;

    @GetMapping
    public String page(Principal principal, Model model) {
        setDisplayDefaults(principal, model);
        model.addAttribute("fresh", messages.list(AdminMessages.NEW));
        model.addAttribute("done", messages.list(AdminMessages.DONE));
        return "admin/messages";
    }

    @PostMapping("/{id}/{action:done|reopen|delete}")
    public String act(@PathVariable long id, @PathVariable String action, Principal principal, RedirectAttributes ra) {
        switch (action) {
            case "done" -> messages.setDone(id, principal.getName(), true);
            case "reopen" -> messages.setDone(id, principal.getName(), false);
            default -> messages.delete(id);
        }
        ra.addFlashAttribute("msg", "done".equals(action) ? "Marked as handled." : "reopen".equals(action) ? "Moved back to new." : "Message deleted.");
        return "redirect:/admin/messages";
    }
}
