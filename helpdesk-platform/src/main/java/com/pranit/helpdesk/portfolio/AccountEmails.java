package com.pranit.helpdesk.portfolio;

import java.util.Locale;
import java.util.regex.Pattern;

final class AccountEmails {
  private AccountEmails() {}

  private static final Pattern ADDRESS =
      Pattern.compile(
          "[a-z0-9_%+'-]+(?:[.][a-z0-9_%+'-]+)*@(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?[.])+[a-z]{2,63}");

  static String normalize(String value) {
    return value.strip().toLowerCase(Locale.ROOT);
  }

  static String demoEmail(String name) {
    return normalize(name).replace(' ', '.') + "@example.com";
  }

  static boolean validForCustomer(String email) {
    return email.length() <= 254
        && email.indexOf('@') <= 64
        && !email.endsWith(".invalid")
        && ADDRESS.matcher(email).matches()
        && AccountService.DIRECTORY.stream().noneMatch(p -> p.email().equals(email));
  }
}
