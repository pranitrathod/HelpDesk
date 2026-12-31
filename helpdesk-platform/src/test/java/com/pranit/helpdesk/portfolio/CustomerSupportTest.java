package com.pranit.helpdesk.portfolio;

import static org.assertj.core.api.Assertions.*;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

class CustomerSupportTest {
  @Test
  void clarifiesMissingOrdersAndRetainsOrderReferences() {
    String draft =
        ProfessionalDraft.write(
            "hi team money deducted but order not showing in app. ref AB-3456 pls help",
            "Please check the payment.");
    assertThat(draft)
        .contains(
            "The amount was debited, but my order is not visible in the app.",
            "AB-3456",
            "Please check the payment.");
    assertThat(ProfessionalDraft.write(draft, "Please check the payment.")).isEqualTo(draft);
  }

  @Test
  void rejectsFakeAndOversizeReceipts() {
    for (byte[] bytes :
        new byte[][] {
          new byte[4_000_000], "fake".getBytes(), "%PDF-1.4\ninvalid\n%%EOF".getBytes()
        }) {
      var file = new MockMultipartFile("file", "proof.pdf", "application/pdf", bytes);
      assertThatThrownBy(() -> ReceiptPdf.validate(file))
          .isInstanceOf(ResponseStatusException.class);
    }
  }
}
