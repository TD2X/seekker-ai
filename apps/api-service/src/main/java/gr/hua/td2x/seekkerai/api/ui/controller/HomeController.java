package gr.hua.td2x.seekkerai.api.ui.controller;

import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

/** Serves the pages of the application. The data comes from the REST API (with the JWT), not from here. */
@Controller
public class HomeController {

    @GetMapping("/")
    public String homepage(Model model) {
        model.addAttribute("activePage", "search");
        return "homepage";
    }

    @GetMapping("/pdfs")
    public String pdfs(Model model) {
        model.addAttribute("activePage", "pdfs");
        return "pdfs";
    }

    @GetMapping("/pdfs/upload")
    public String upload(Model model) {
        model.addAttribute("activePage", "upload");
        return "upload";
    }
}