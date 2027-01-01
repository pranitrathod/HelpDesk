package com.pranit.helpdesk.controller;

import com.pranit.helpdesk.portfolio.AccountService;
import jakarta.servlet.http.HttpSession;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import org.springframework.context.annotation.Profile;
import org.springframework.core.io.ClassPathResource;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.web.bind.annotation.*;

@RestController
@Profile("portfolio")
public class PortfolioLogin {
  private final String page;

  private final AccountService accounts;

  @PostMapping("/signup")
  public org.springframework.web.servlet.view.RedirectView signup(
      HttpSession session,
      @RequestParam String username,
      @RequestParam String name,
      @RequestParam String email,
      @RequestParam String password) {
    boolean ok;
    try {
      ok =
          accounts.register(
              username.trim().toLowerCase(java.util.Locale.ROOT), name.trim(), password, email);
    } catch (DataIntegrityViolationException duplicate) {
      ok = false;
    }
    session.setAttribute("registrationStatus", ok ? "created" : "invalid");
    return new org.springframework.web.servlet.view.RedirectView("/login");
  }

  public PortfolioLogin(AccountService accounts) throws IOException {
    this.accounts = accounts;
    page = new ClassPathResource("portfolio-login.html").getContentAsString(StandardCharsets.UTF_8);
  }

  @GetMapping(value = "/login", produces = "text/html;charset=UTF-8")
  public String login(
      HttpSession session, CsrfToken csrf, @RequestParam(required = false) String error) {
    var directory =
        AccountService.DIRECTORY.stream()
            .map(
                profile ->
                    """
                    <button type="button" class="profile" data-pass="%s" value="%s">
                      <span>%s<small class="address">%s</small></span><small>%s</small>
                    </button>
                    """
                        .formatted(
                            profile.password(),
                            profile.name(),
                            profile.name(),
                            org.springframework.web.util.HtmlUtils.htmlEscape(
                                accounts.publicEmail(profile)),
                            profile.role()))
            .collect(java.util.stream.Collectors.joining());
    Object result = session.getAttribute("registrationStatus");
    session.removeAttribute("registrationStatus");
    return page.replace("REGISTRATION_STATUS", result == null ? "" : result.toString())
        .replace("DEMO_DIRECTORY", directory)
        .replace("CSRF_VALUE", org.springframework.web.util.HtmlUtils.htmlEscape(csrf.getToken()))
        .replace(
            "LOGIN_ERROR",
            error == null
                ? ""
                : "<p role=\"alert\">Sign-in failed. Check your username or email address and"
                    + " password.</p>");
  }
}
