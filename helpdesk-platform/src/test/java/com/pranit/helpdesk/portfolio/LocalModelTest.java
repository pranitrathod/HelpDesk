package com.pranit.helpdesk.portfolio;

import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class LocalModelTest {
  @Test void billingDoesNotRetrieveWarranty() {
    assertFalse(IntelligenceController.eligible("Billing","warranty","charged twice"));
    assertTrue(IntelligenceController.eligible("Billing","duplicate-charge","charged twice"));
    assertFalse(IntelligenceController.eligible("Billing","payment-callbacks","charged twice"));
  }
  @Test void normalizedVectors() {
    float[] x = new float[64], y = new float[64];
    x[0] = y[1] = 1;
    assertEquals(0, SemanticIndex.cosine(Arrays.toString(x), Arrays.toString(y)));
    assertEquals(1, SemanticIndex.cosine(Arrays.toString(x), Arrays.toString(x)));
    assertThrows(IllegalArgumentException.class, () -> SemanticIndex.cosine("[1]", "[2]"));
  }

  @Test void routesWithPinnedModel() throws Exception {
    String path = System.getenv("TEST_MODEL_PATH");
    org.junit.jupiter.api.Assumptions.assumeTrue(path != null);
    var model = new SupportEmbeddings(path);
    assertEquals("Billing", model.route("duplicate payment charged to my bank account"));
    assertEquals("Delivery", model.route("delayed parcel delivery tracking"));
    assertEquals(1, model.similarity("payment", "payment"), 0.0001);
  }
}
