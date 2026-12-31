package com.pranit.helpdesk.portfolio;

import java.util.Locale;
import java.util.regex.Pattern;

/** Edit common support phrases without inventing an order, date, amount or reason. */
final class ProfessionalDraft {
  private ProfessionalDraft() {}

  private static final Pattern SENTENCE_START = Pattern.compile("(^|[.!?]\\s+|\\n)([a-z])");

  static String write(String source, String request) {
    if (source.startsWith("Hello Support Team,") && source.endsWith("Thank you.")) return source;
    String text = source.strip();
    if (text.equals(text.toUpperCase(Locale.ROOT))) {
      text =
          Pattern.compile("(?<![A-Za-z0-9_-])[A-Z]{2,}(?![A-Za-z0-9_-])")
              .matcher(text)
              .replaceAll(
                  match ->
                      switch (match.group()) {
                        case "UPI",
                                "ID",
                                "PIN",
                                "OTP",
                                "INR",
                                "USB",
                                "PDF",
                                "ATM",
                                "SMS",
                                "SIM",
                                "TV",
                                "LED" ->
                            match.group();
                        default -> match.group().toLowerCase(Locale.ROOT);
                      });
    }
    text =
        text.replaceAll("[ \\t]+", " ")
            .replaceFirst("(?i)^(hi|hey|hello|dear)\\b( (support team|team|sir|guys))?[,! ]+", "")
            .replaceAll("(?i)\\b(plz|pls|plzz)\\b", "please")
            .replaceAll("(?i)\\b(ur)\\b", "your")
            .replaceAll("(?i)\\b(i m|i'm|im)\\b", "I am")
            .replaceAll("(?i)\\bi\\b", "I")
            .replaceAll("(?i)\\bupi\\b", "UPI")
            .replaceAll("(?i)\\b(pymt|paymnt)\\b", "payment")
            .replaceAll("(?i)\\b(recieve|recive)\\b", "receive")
            .replaceAll("(?i)\\b(recieved|recived)\\b", "received")
            .replaceAll(
                "(?i)\\bI (didnt|didn't|did not) (receive|received|get|got)\\b",
                "I have not received")
            .replaceAll("(?i)\\bI (am )?(not able to|cant|can't)\\b", "I am unable to")
            .replaceAll("(?i)\\bI (did|made) (the )?payment\\b", "I completed the payment")
            .replaceAll(
                "(?i)\\b(?:(?:the|my) )?(money|amount) (got |is |was |has been"
                    + " )?(deducted|debited|cut)\\b",
                "the amount was debited")
            .replaceAll(
                "(?i)\\b(my )?order (is |was )?not (placed|confirmed|created)\\b",
                "my order was not $3")
            .replaceAll(
                "(?i)\\b(my )?order (is )?not (showing|visible)\\b", "my order is not visible")
            .replaceAll(
                "(?i)\\b(my )?refund not (received|credited)\\b", "I have not received my refund")
            .replaceAll(
                "(?i)\\b(my )?(phone|laptop|mobile|keyboard|device|charger|monitor) not"
                    + " (working|charging|starting)\\b",
                "my $2 is not $3")
            .replaceAll(
                "(?i)\\b(my )?(headphones|earphones|earbuds) not (working|charging)\\b",
                "my $2 are not $3")
            .replaceAll("(?i)\\bfrom (yesterday|last week|last night)\\b", "since $1")
            .replaceAll(
                "(?i)\\bplease (do the needful|help|fix it|resolve it|resolve this)[.! ]*$", "")
            .replaceAll("(?i)\\basap\\b", "as soon as possible")
            .replaceAll("(?i)\\b(the amount was debited) but ", "$1, but ")
            .replaceAll("(?i)\\b(my order is not visible) in app\\b", "$1 in the app")
            .replaceAll(
                "(?i)\\bmy (.+?) (is|are) not (working|charging|starting) since ",
                "my $1 has not been $3 since ")
            .replaceAll("(?i)\\bmy (headphones|earphones|earbuds) has not", "my $1 have not")
            .replaceAll("!{2,}", ".")
            .strip();
    if (text.isEmpty()) text = source.strip();
    text = SENTENCE_START.matcher(text).replaceAll(match -> match.group().toUpperCase(Locale.ROOT));
    if (!text.matches("(?s).*[.?!]$")) text += ".";
    return "Hello Support Team,\n\n" + text + "\n\n" + request + "\n\nThank you.";
  }
}
