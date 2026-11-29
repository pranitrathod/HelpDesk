package com.pranit.helpdesk.config;

import com.pranit.helpdesk.event.TicketEventPublisher;
import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.repository.*;
import java.math.BigDecimal;
import org.slf4j.LoggerFactory;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@Profile("portfolio")
public class PortfolioConfiguration {

  @Bean
  SecurityFilterChain portfolioSecurity(HttpSecurity http) throws Exception {
    return http.authorizeHttpRequests(auth -> auth
        .requestMatchers(HttpMethod.GET, "/", "/index.html", "/*.js", "/*.css", "/favicon.ico", "/actuator/health").permitAll()
        .requestMatchers("/api/demo/**").permitAll()
        .anyRequest().denyAll())
      .requestCache(cache -> cache.disable())
      .formLogin(login -> login.disable())
      .httpBasic(basic -> basic.disable())
      .build();
  }

  @Bean
  TicketEventPublisher portfolioEvents() {
    var log = LoggerFactory.getLogger("PortfolioEvents");
    return event -> log.info("Demo event {} for ticket {}", event.getType(), event.getTicketId());
  }

  @Bean
  ApplicationRunner portfolioCatalog(ServiceCatalogRepository catalog, KnowledgeArticleRepository articles) {
    return args -> {
      catalog.save(new ServiceCatalogItem("WARRANTY", "Warranty assistance", "Get help with a defective purchase.", "Product support", BigDecimal.ZERO));
      catalog.save(new ServiceCatalogItem("REPAIR", "Device diagnosis", "Request a technical assessment.", "Repairs", new BigDecimal("499")));
      catalog.save(new ServiceCatalogItem("RETURN", "Return or replacement", "Understand eligibility for a replacement.", "Orders", BigDecimal.ZERO));
      articles.save(new KnowledgeArticle("warranty", "How to request warranty support", "Find the steps to raise a warranty claim.", "Keep your order reference and describe the product issue. Create a support ticket with the relevant priority.", true));
      articles.save(new KnowledgeArticle("returns", "Track a replacement request", "Understand your ticket status.", "Open your ticket to see its current status, SLA deadline and support conversation.", true));
    };
  }
}
