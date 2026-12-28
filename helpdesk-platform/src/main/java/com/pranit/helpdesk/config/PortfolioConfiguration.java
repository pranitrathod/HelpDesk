package com.pranit.helpdesk.config;

import com.pranit.helpdesk.domain.*;
import com.pranit.helpdesk.repository.*;
import java.math.BigDecimal;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.*;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;

@Configuration
@Profile("portfolio")
public class PortfolioConfiguration {

  @Bean
  org.springframework.security.core.userdetails.UserDetailsService portfolioAccounts(com.pranit.helpdesk.portfolio.WorkspaceAccounts members) {
    var accounts = new org.springframework.security.provisioning.InMemoryUserDetailsManager();
    var encoder = org.springframework.security.crypto.factory.PasswordEncoderFactories.createDelegatingPasswordEncoder();
    for (String role : java.util.List.of("CUSTOMER", "AGENT", "ADMIN")) {
      String username = role.toLowerCase(java.util.Locale.ROOT);
      accounts.createUser(org.springframework.security.core.userdetails.User.withUsername(username)
          .password(encoder.encode(username)).roles(role).build());
    }
    return login -> accounts.userExists(login)
        ? accounts.loadUserByUsername(login) : members.authenticate(login);
  }

  @Bean
  SecurityFilterChain portfolioSecurity(HttpSecurity http) throws Exception {
    return http.authorizeHttpRequests(auth -> auth
        .requestMatchers("/login", "/register").permitAll()
        .requestMatchers("/api/demo/invites").hasRole("ADMIN")
        .requestMatchers(HttpMethod.GET, "/*.js", "/*.css", "/favicon.ico", "/actuator/health").permitAll()
        .requestMatchers("/api/demo/intelligence", "/api/demo/intelligence/**").hasAnyRole("AGENT", "ADMIN")
        .requestMatchers("/api/demo/investigations", "/api/demo/investigations/**").hasAnyRole("AGENT", "ADMIN")
        .requestMatchers(HttpMethod.PATCH, "/api/demo/tickets/*/assign").hasRole("ADMIN")
        .requestMatchers(HttpMethod.PATCH, "/api/demo/tickets/*/status").hasAnyRole("AGENT", "ADMIN")
        .requestMatchers(HttpMethod.POST, "/api/demo/tickets").hasRole("CUSTOMER")
        .requestMatchers("/", "/index.html", "/api/demo/**").authenticated()
        .anyRequest().denyAll())
      .requestCache(cache -> cache.disable())
      .formLogin(login -> login.loginPage("/login").loginProcessingUrl("/login").defaultSuccessUrl("/", true).permitAll())
      .logout(logout -> logout.logoutSuccessUrl("/login").permitAll())
      .httpBasic(basic -> basic.disable())
      .build();
  }

  @Bean
  ApplicationRunner portfolioCatalog(ServiceCatalogRepository catalog, KnowledgeArticleRepository articles) {
    return args -> {
      if (!catalog.existsByCodeIgnoreCase("WARRANTY")) {
        catalog.save(new ServiceCatalogItem("WARRANTY", "Warranty assistance", "Get help with a defective purchase.", "Product support", BigDecimal.ZERO));
      }
      if (!catalog.existsByCodeIgnoreCase("REPAIR")) {
        catalog.save(new ServiceCatalogItem("REPAIR", "Device diagnosis", "Request a technical assessment.", "Repairs", new BigDecimal("499")));
      }
      if (!catalog.existsByCodeIgnoreCase("RETURN")) {
        catalog.save(new ServiceCatalogItem("RETURN", "Return or replacement", "Understand eligibility for a replacement.", "Orders", BigDecimal.ZERO));
      }
      if (!articles.existsBySlugIgnoreCase("duplicate-charge")) {
        articles.save(new KnowledgeArticle("duplicate-charge", "Duplicate payment charged twice",
            "Check duplicate bank charges for a single order.",
            "Compare the two transaction references with the order. Check whether both charges settled before escalating the duplicate to billing. Do not ask for card numbers or PINs.", true));
      }
      if (!articles.existsBySlugIgnoreCase("payment-callbacks")) {
        articles.save(new KnowledgeArticle("payment-callbacks", "Investigate delayed checkout confirmations", "Reconcile successful debits with order confirmations.", "Compare provider confirmations with received payment callbacks during the reported interval. Trace one affected order before retrying any payment.", true));
      }
      if (!articles.existsBySlugIgnoreCase("warranty")) {
        articles.save(new KnowledgeArticle("warranty", "How to request warranty support", "Find the steps to raise a warranty claim.", "Keep your order reference and describe the product issue. Create a support ticket with the relevant priority.", true));
      }
      if (!articles.existsBySlugIgnoreCase("returns")) {
        articles.save(new KnowledgeArticle("returns", "Track a replacement request", "Understand your ticket status.", "Open your ticket to see its current status, SLA deadline and support conversation.", true));
      }
    };
  }
}
