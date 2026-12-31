package com.pranit.helpdesk.controller;

import jakarta.servlet.http.HttpSession;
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

  private final com.pranit.helpdesk.portfolio.DemoAccounts accounts;

  @PostMapping("/signup")
  public org.springframework.web.servlet.view.RedirectView signup(
      HttpSession session,
      @RequestParam String username,
      @RequestParam String name,
      @RequestParam String password) {
    boolean ok =
        accounts.register(
            username.trim().toLowerCase(java.util.Locale.ROOT), name.trim(), password);
    session.setAttribute("registrationStatus", ok ? "created" : "invalid");
    return new org.springframework.web.servlet.view.RedirectView("/login");
  }

  public PortfolioLogin(com.pranit.helpdesk.portfolio.DemoAccounts accounts) throws IOException {
    this.accounts = accounts;
    page = new ClassPathResource("portfolio-login.html").getContentAsString(StandardCharsets.UTF_8);
  }

  @GetMapping(value = "/login", produces = "text/html;charset=UTF-8")
  public String login(
      HttpSession session, CsrfToken csrf, @RequestParam(required = false) String error) {
    var options =
        com.pranit.helpdesk.portfolio.DemoAccounts.PEOPLE.stream()
            .map(
                a ->
                    "<option value='"
                        + a.login()
                        + "'>"
                        + a.login()
                        + " · "
                        + a.name()
                        + "</option>")
            .collect(java.util.stream.Collectors.joining());
    Object result = session.getAttribute("registrationStatus");
    session.removeAttribute("registrationStatus");
    return page.replace("REGISTRATION_STATUS", result == null ? "" : result.toString())
        .replace("DEMO_OPTIONS", options)
        .replace("CSRF_VALUE", org.springframework.web.util.HtmlUtils.htmlEscape(csrf.getToken()))
        .replace(
            "LOGIN_ERROR",
            error == null
                ? ""
                : "<p role=\"alert\">Sign-in failed. Check the username and password.</p>");
  }
}
