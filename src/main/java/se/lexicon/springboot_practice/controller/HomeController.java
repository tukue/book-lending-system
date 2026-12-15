package se.lexicon.springboot_practice.controller;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import java.util.Map;

@RestController
public class HomeController {

    @GetMapping("/")
    public Map<String, String> home() {
        return Map.of(
            "app", "Book Borrowing System",
            "endpoints", "/api/books, /api/members, /api/borrow",
            "h2-console", "/h2-console"
        );
    }
}
