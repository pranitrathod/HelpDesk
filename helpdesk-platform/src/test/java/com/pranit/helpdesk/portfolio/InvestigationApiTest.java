package com.pranit.helpdesk.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.pranit.helpdesk.portfolio.InvestigationService.Review;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

@SpringBootTest(
    properties = {
      "spring.datasource.url=jdbc:h2:mem:reviews;MODE=MySQL;DB_CLOSE_DELAY=-1",
      "helpdesk.model.path=${TEST_MODEL_PATH:}"
    })
@ActiveProfiles("portfolio")
@AutoConfigureMockMvc
class InvestigationApiTest {
  private static final String BOARD = "/api/demo/investigations";
  private final MockHttpSession session = new MockHttpSession();
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;

  @Test
  @org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable(
      named = "TEST_MODEL_PATH",
      matches = ".+")
  void duplicateChargeReturnsThePublishedBillingArticle() throws Exception {
    mvc.perform(complaint("Duplicate payment charged twice to my bank account"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.category").value("Billing"))
        .andExpect(
            jsonPath("$.suggestion")
                .value(
                    org.hamcrest.Matchers.containsString(
                        "Compare the two transaction references")));
  }

  @Test
  void safetyEscalationTakesPriorityOverBillingAdvice() throws Exception {
    mvc.perform(complaint("I was charged twice and the device caught fire"))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.priority").value("CRITICAL"))
        .andExpect(
            jsonPath("$.suggestion").value(org.hamcrest.Matchers.containsString("safety team")));
  }

  @Test
  void copilotIsStaffOnlyAndReturnsOnlyActionableFields() throws Exception {
    mvc.perform(complaint("Delayed order").with(user("customer").roles("CUSTOMER")))
        .andExpect(status().isForbidden());
    mvc.perform(complaint("Delayed order").with(user("admin").roles("ADMIN")))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.category").isString())
        .andExpect(jsonPath("$.priority").isString())
        .andExpect(jsonPath("$.suggestion").isString())
        .andExpect(jsonPath("$.mode").doesNotExist())
        .andExpect(jsonPath("$.sentiment").doesNotExist());
  }

  @Test
  void batteryChargingIsNotBillingAndEquipmentNeedsInspection() throws Exception {
    mvc.perform(complaint("Wireless headphones not charging\nCharging indicator remains off."))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.category").value("Product defect"))
        .andExpect(jsonPath("$.priority").value("HIGH"))
        .andExpect(jsonPath("$.suggestion").value(org.hamcrest.Matchers.containsString("inspection")));
  }

  private MockHttpServletRequestBuilder complaint(String text) throws Exception {
    return post("/api/demo/intelligence")
        .with(user("agent").roles("AGENT"))
        .with(csrf())
        .contentType("application/json")
        .content(json.writeValueAsString(new IntelligenceController.Complaint(text)));
  }

  @Test
  void customerCannotReadOrReviewEvenWithValidCsrf() throws Exception {
    var customer = user("customer").roles("CUSTOMER");
    mvc.perform(get(BOARD).with(customer)).andExpect(status().isForbidden());
    mvc.perform(review("revision", "ACCEPTED").with(customer).with(csrf()))
        .andExpect(status().isForbidden());
  }

  @Test
  void agentMustSupplyCsrfAndAValidDecision() throws Exception {
    var agent = user("agent").roles("AGENT");
    String revision = incident().required("revision").asText();
    mvc.perform(review(revision, "ACCEPTED").with(agent)).andExpect(status().isForbidden());
    mvc.perform(review(revision, "UNKNOWN").with(agent).with(csrf()))
        .andExpect(status().isBadRequest());
    assertThat(incident().path("decision").asText()).isEqualTo("PROPOSED");
  }

  @Test
  void decisionCanBeUpdatedOnlyInItsOwnWorkspace() throws Exception {
    var agent = user("agent").roles("AGENT");
    String revision = incident().required("revision").asText();
    mvc.perform(review(revision, "ACCEPTED").with(agent).with(csrf()))
        .andExpect(status().isNoContent());
    assertThat(incident().path("decision").asText()).isEqualTo("ACCEPTED");
    mvc.perform(
            review(revision, "REJECTED").session(new MockHttpSession()).with(agent).with(csrf()))
        .andExpect(status().isConflict());
    assertThat(incident().path("decision").asText()).isEqualTo("ACCEPTED");
    mvc.perform(review(revision, "REJECTED").with(agent).with(csrf()))
        .andExpect(status().isNoContent());
    assertThat(incident().path("decision").asText()).isEqualTo("REJECTED");
  }

  @Test
  void addingCheckoutEvidenceInvalidatesThePreviousRevision() throws Exception {
    String oldRevision = incident().required("revision").asText();
    mvc.perform(
            post("/api/demo/tickets")
                .session(session)
                .with(user("customer").roles("CUSTOMER"))
                .with(csrf())
                .header("Idempotency-Key", "new-report")
                .contentType("application/json")
                .content(
                    """
{"title":"Payment missing","description":"Checkout is still pending","priority":"HIGH"}
"""))
        .andExpect(status().isCreated());
    mvc.perform(review(oldRevision, "ACCEPTED").with(user("agent").roles("AGENT")).with(csrf()))
        .andExpect(status().isConflict());
    assertThat(incident().path("reports").size()).isEqualTo(4);
    assertThat(incident().path("decision").asText()).isEqualTo("PROPOSED");
  }

  private JsonNode incident() throws Exception {
    var response =
        mvc.perform(get(BOARD).session(session).with(user("agent").roles("AGENT")))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse();
    return json.readTree(response.getContentAsByteArray()).required("incidents").required(0);
  }

  private MockHttpServletRequestBuilder review(String revision, String decision) throws Exception {
    return post(BOARD + "/review")
        .session(session)
        .contentType("application/json")
        .content(json.writeValueAsString(new Review(revision, decision, "Checked callbacks")));
  }
}
