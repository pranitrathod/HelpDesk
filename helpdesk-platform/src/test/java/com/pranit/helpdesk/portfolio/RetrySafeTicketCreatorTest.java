package com.pranit.helpdesk.portfolio;

import static org.assertj.core.api.Assertions.*;
import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.dto.CreateTicketRequest;
import com.pranit.helpdesk.repository.UserRepository;
import com.pranit.helpdesk.repository.TicketRepository;
import java.util.UUID;
import java.util.concurrent.*;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.web.server.ResponseStatusException;

@SpringBootTest
@ActiveProfiles("portfolio")
class RetrySafeTicketCreatorTest {
  @Autowired RetrySafeTicketCreator creator;
  @Autowired UserRepository users;
  @Autowired TicketRepository tickets;

  @Test
  void concurrentRetriesReturnOneTicketAndRejectChangedPayload() throws Exception {
    var user = users.save(new AppUser("Retry customer", UUID.randomUUID()+"@example.invalid", "demo", Role.USER));
    var key = UUID.randomUUID().toString();
    var pool = Executors.newFixedThreadPool(2);
    try {
      var first = pool.submit(() -> creator.create(user.getId(), key, request("Original issue")));
      var second = pool.submit(() -> creator.create(user.getId(), key, request("Original issue")));
      assertThat(first.get(10, TimeUnit.SECONDS).getId())
          .isEqualTo(second.get(10, TimeUnit.SECONDS).getId());
      assertThat(tickets.countByRequesterId(user.getId())).isEqualTo(1);
      assertThatThrownBy(() -> creator.create(user.getId(), key, request("Different issue")))
          .isInstanceOf(ResponseStatusException.class)
          .hasMessageContaining("409");
    } finally {
      pool.shutdownNow();
    }
  }

  private CreateTicketRequest request(String title) {
    var request = new CreateTicketRequest();
    request.setTitle(title);
    request.setDescription("A customer support issue.");
    request.setPriority(Priority.HIGH);
    return request;
  }
}
