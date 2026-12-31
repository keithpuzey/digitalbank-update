package io.digisic.bank.platform;

import java.security.Principal;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

/** Where a signed-in user without the My demo role sees the state of their request, or asks for access. */
@Controller
public class MyDemoAccessController {

    @Autowired private MyDemoAccess access;

    @GetMapping("/my-demo/access")
    public String page(Principal p, Model model) {
        if (access.has(p.getName())) return "redirect:/my-demo";
        model.addAttribute("status", access.status(p.getName()));
        model.addAttribute("perforceEmail", access.email(p.getName()));
        model.addAttribute("domain", access.domain());
        return "demo/my-demo-access";
    }

    @PostMapping("/my-demo/request")
    public String request(Principal p, @RequestParam String perforceEmail, RedirectAttributes ra) {
        if (!access.validEmail(perforceEmail)) {
            ra.addFlashAttribute("bad", "Enter your Perforce email address (it must end in @" + access.domain() + ").");
        } else {
            access.request(p.getName(), perforceEmail);
            ra.addFlashAttribute("msg", "Request sent. An administrator will review it.");
        }
        return "redirect:/my-demo/access";
    }
}
