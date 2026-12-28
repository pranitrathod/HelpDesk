package com.pranit.helpdesk.controller;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("portfolio")
public class PortfolioLogin {
  private final String page;

  public PortfolioLogin() throws IOException {
    page = new ClassPathResource("portfolio-login.html").getContentAsString(StandardCharsets.UTF_8);
  }

  @GetMapping(value = "/login", produces = "text/html;charset=UTF-8")
  public String login(CsrfToken csrf, @RequestParam(required = false) String error) {
    return page.replace("CSRF_VALUE", org.springframework.web.util.HtmlUtils.htmlEscape(csrf.getToken()))
        .replace("LOGIN_ERROR", error == null ? "" :
            "<p role=\"alert\">Check your username and password, or choose a demo role below.</p>");
  }
}
