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

}
