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

  private final com.pranit.helpdesk.portfolio.WorkspaceAccounts accounts;

  public PortfolioLogin(com.pranit.helpdesk.portfolio.WorkspaceAccounts accounts) throws IOException {
    this.accounts = accounts;
    page = new ClassPathResource("portfolio-login.html").getContentAsString(StandardCharsets.UTF_8);
  }

  @GetMapping(value = "/login", produces = "text/html;charset=UTF-8")
  public String login(CsrfToken csrf, @RequestParam(required = false) String error, @RequestParam(required=false) String created) {
    return page.replace("CSRF_VALUE", org.springframework.web.util.HtmlUtils.htmlEscape(csrf.getToken()))
        .replace("LOGIN_ERROR", created != null ? "<p role=\"status\">Account created. Sign in to continue.</p>" : error == null ? "" :
            "<p role=\"alert\">Check your username and password, or choose a demo role below.</p>");
  }

  @PostMapping("/register")
  public void register(@RequestParam String username, @RequestParam String password,
      @RequestParam String mode, @RequestParam(defaultValue="") String code,
      jakarta.servlet.http.HttpServletResponse response) throws IOException {
    try {
      accounts.register(username,password,code,"create".equals(mode));
    } catch (IllegalArgumentException | org.springframework.dao.DataIntegrityViolationException ex) {
      System.out.println("Registration rejected: " + ex.getClass().getSimpleName());
      response.sendRedirect("/login?registration=failed#register");
      return;
    }
    response.sendRedirect("/login?created=1#signin");
  }
}
