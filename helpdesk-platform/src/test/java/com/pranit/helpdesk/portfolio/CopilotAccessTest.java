package com.pranit.helpdesk.portfolio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.pranit.helpdesk.controller.IntelligenceController;
import com.pranit.helpdesk.domain.AppUser;
import com.pranit.helpdesk.domain.Priority;
import com.pranit.helpdesk.domain.Role;
import com.pranit.helpdesk.dto.CreateTicketRequest;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.service.TicketService;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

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
  @Autowired UserRepository users;
  @Autowired TicketService tickets;

  @Test
  void customersReceiveWritingHelpWithoutProviderDetails() throws Exception {
    var customer = user("Asha Rao").roles("CUSTOMER");
    mvc.perform(
            post("/api/demo/draft")
                .with(customer)
                .with(csrf())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(Map.of("description", "money deducted but no order"))))
        .andExpect(status().isOk())
        .andExpect(jsonPath("$.suggestion").isString())
        .andExpect(jsonPath("$.modelAvailable").doesNotExist());
    mvc.perform(get("/api/demo/investigations").with(customer)).andExpect(status().isForbidden());
    for (String action : List.of("review", "resolve")) {
      mvc.perform(
              post("/api/demo/investigations/" + action)
                  .with(customer)
                  .with(csrf())
                  .contentType("application/json")
                  .content("{}"))
          .andExpect(status().isForbidden());
    }
  }

  @Test
  void bothStaffRolesReceiveActionableEvidenceWithoutInternalScores() throws Exception {
    for (var staff : List.of(user("Priya Nair").roles("ADMIN"), user("Riya Sen").roles("AGENT"))) {
      var response =
          mvc.perform(get("/api/demo/investigations").with(staff))
              .andExpect(status().isOk())
              .andExpect(jsonPath("$.retrieval").doesNotExist())
              .andExpect(jsonPath("$.groupingAvailable").isBoolean())
              .andReturn()
              .getResponse()
              .getContentAsString();
      assertThat(response)
          .doesNotContainIgnoringCase("Spring AI")
          .doesNotContainIgnoringCase("embeddings")
          .doesNotContainIgnoringCase("Potion");
      var board = json.readTree(response);
      if (System.getenv("TEST_MODEL_PATH") == null) {
        assertThat(board.path("groupingAvailable").asBoolean()).isFalse();
        assertThat(board.path("separate").size()).isPositive();
        continue;
      }
      assertThat(board.path("groupingAvailable").asBoolean()).isTrue();
      var group = board.path("incidents").path(0);
      assertThat(group.path("customerCount").asInt()).isEqualTo(2);
      assertThat(group.path("brief").path("nextCheck").asText()).isNotBlank();
      assertThat(group.path("brief").has("mode")).isFalse();
      for (String field : List.of("cache", "similarity", "threshold")) {
        assertThat(group.has(field)).as(field).isFalse();
      }
    }
  }

  @Test
  void reviewRequiresCsrfAndCurrentEvidence() throws Exception {
    String body =
        json.writeValueAsString(
            Map.of("revision", "stale", "decision", "ACCEPTED", "finding", "Checked"));
    String url = "/api/demo/investigations/review";
    var agent = user("Riya Sen").roles("AGENT");
    mvc.perform(post(url).with(agent).contentType("application/json").content(body))
        .andExpect(status().isForbidden());
    mvc.perform(post(url).with(agent).with(csrf()).contentType("application/json").content(body))
        .andExpect(status().isConflict());
  }

  @Test
  void rejectsInvalidDecisionsBeforeSavingAReview() throws Exception {
    mvc.perform(
            post("/api/demo/investigations/review")
                .with(user("Priya Nair").roles("ADMIN"))
                .with(csrf())
                .contentType("application/json")
                .content(
                    json.writeValueAsString(
                        Map.of("revision", "old", "decision", "INVALID", "finding", ""))))
        .andExpect(status().isBadRequest());
  }

  @Test
  @Transactional
  void sharedDemoAccountsCannotReadPrivateTicketsOrTheirPayments() throws Exception {
    var customer =
        users.save(
            new AppUser(
                "Private customer",
                "privateuser",
                "private@example.org",
                "test",
                Role.USER,
                false));
    var request = new CreateTicketRequest();
    request.setTitle("A private ticket");
    request.setPriority(Priority.MEDIUM);
    request.setDescription("A private support issue");
    long ticketId = tickets.create(customer.getId(), request).getId();
    var operator =
        users.save(
            new AppUser(
                "Private staff", "operator", "staff@example.org", "test", Role.ADMIN, false));
    payments.request(
        customer.getId(),
        ticketId,
        operator.getId(),
        new TicketPayments.Request("Shipping", java.math.BigDecimal.TEN));

    for (var demo :
        List.of(
            user("Priya Nair").roles("ADMIN"),
            user("Riya Sen").roles("AGENT"),
            user("Asha Rao").roles("CUSTOMER"))) {
      var response =
          mvc.perform(get("/api/demo/bootstrap").with(demo))
              .andExpect(status().isOk())
              .andReturn()
              .getResponse()
              .getContentAsString();
      var data = json.readTree(response);
      data.path("tickets")
          .forEach(ticket -> assertThat(ticket.path("id").asLong()).isNotEqualTo(ticketId));
      data.path("charges")
          .forEach(charge -> assertThat(charge.path("ticketId").asLong()).isNotEqualTo(ticketId));
      mvc.perform(get("/api/demo/tickets/{id}/comments", ticketId).with(demo))
          .andExpect(status().isNotFound());
    }
    mvc.perform(get("/api/demo/bootstrap").with(user("privateuser").roles("CUSTOMER")))
        .andExpect(jsonPath("$.tickets[0].id").value((int) ticketId))
        .andExpect(jsonPath("$.charges[0].ticketId").value((int) ticketId));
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
