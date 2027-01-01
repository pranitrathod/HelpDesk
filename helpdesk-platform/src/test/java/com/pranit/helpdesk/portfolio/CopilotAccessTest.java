package com.pranit.helpdesk.portfolio;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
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
class CopilotAccessTest {
  @Autowired MockMvc mvc;
  @Autowired ObjectMapper json;
  @Autowired TicketPayments payments;
  @Autowired SupportAccessService spaces;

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
    mvc.perform(complaint("Delayed order").with(user("Asha Rao").roles("CUSTOMER")))
        .andExpect(status().isForbidden());
    mvc.perform(complaint("Delayed order").with(user("Priya Nair").roles("ADMIN")))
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
        .andExpect(
            jsonPath("$.suggestion").value(org.hamcrest.Matchers.containsString("inspection")));
  }

  private MockHttpServletRequestBuilder complaint(String text) throws Exception {
    return post("/api/demo/intelligence")
        .with(user("Riya Sen").roles("AGENT"))
        .with(csrf())
        .contentType("application/json")
        .content(json.writeValueAsString(new IntelligenceController.Complaint(text)));
  }

  @Test
  void staffCannotViewOrMakePayments() throws Exception {
    for (String role : java.util.List.of("ADMIN", "AGENT")) {
      var staff = user(role.toLowerCase()).roles(role);
      mvc.perform(get("/api/demo/payments").with(staff)).andExpect(status().isForbidden());
      mvc.perform(post("/api/demo/payments").with(staff).with(csrf()))
          .andExpect(status().isForbidden());
    }
  }

  @Test
  void onlyOwnerCanPayAndRetriesReturnOneReceipt() throws Exception {
    var customer = user("Asha Rao").roles("CUSTOMER");
    var session = new org.springframework.mock.web.MockHttpSession();
    var other = new org.springframework.mock.web.MockHttpSession();
    for (var workspace : java.util.List.of(session, other)) {
      mvc.perform(get("/api/demo/bootstrap").with(customer).session(workspace))
          .andExpect(status().isOk());
    }
    var created =
        mvc.perform(
                post("/api/demo/tickets")
                    .with(customer)
                    .session(session)
                    .with(csrf())
                    .contentType("application/json")
                    .content(
                        """
{"title":"Monitor","description":"Screen stopped working","priority":"CRITICAL"}
"""))
            .andExpect(status().isCreated())
            .andExpect(jsonPath("$.priority").value("MEDIUM"))
            .andReturn()
            .getResponse()
            .getContentAsString();
    long ticket = json.readTree(created).get("id").asLong();
    var viewer = spaces.open("Asha Rao");
    var admin = spaces.open("Priya Nair");
    payments.request(
        viewer.self().id(),
        ticket,
        admin.self().id(),
        new TicketPayments.Request("Replacement delivery", new java.math.BigDecimal("499")));
    String checkout =
        """
        {"ticketId":%d,"quotedPrice":499,"method":"UPI"}
        """
            .formatted(ticket);
    mvc.perform(pay(other, checkout).with(user("Kabir Shah").roles("CUSTOMER")))
        .andExpect(status().isNotFound());
    mvc.perform(pay(session, checkout.replace(":499", ":1"))).andExpect(status().isConflict());
    mvc.perform(pay(session, checkout.replace("UPI", "DECLINED_CARD")))
        .andExpect(status().isPaymentRequired());
    mvc.perform(get("/api/demo/payments").session(session).with(customer))
        .andExpect(jsonPath("$").isEmpty());
    var receipt =
        mvc.perform(pay(session, checkout))
            .andExpect(status().isOk())
            .andReturn()
            .getResponse()
            .getContentAsString();
    mvc.perform(pay(session, checkout)).andExpect(content().json(receipt));
    mvc.perform(get("/api/demo/payments").session(session).with(customer))
        .andExpect(jsonPath("$.length()").value(1));
    mvc.perform(get("/api/demo/payments").session(other).with(customer))
        .andExpect(jsonPath("$.length()").value(1));
  }

  private MockHttpServletRequestBuilder pay(
      org.springframework.mock.web.MockHttpSession session, String body) {
    return post("/api/demo/payments")
        .session(session)
        .with(user("Asha Rao").roles("CUSTOMER"))
        .with(csrf())
        .contentType("application/json")
        .content(body);
  }
}
