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
  SecurityFilterChain portfolioSecurity(HttpSecurity http) throws Exception {
    return http.authorizeHttpRequests(
            auth ->
                auth.requestMatchers(HttpMethod.POST, "/signup")
                    .permitAll()
                    .requestMatchers(HttpMethod.POST, "/api/demo/tickets/*/charge")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/demo/tickets/*/proof")
                    .hasRole("CUSTOMER")
                    .requestMatchers(
                        HttpMethod.GET,
                        "/login",
                        "/*.js",
                        "/*.css",
                        "/favicon.ico",
                        "/actuator/health")
                    .permitAll()
                    .requestMatchers(
                        "/api/demo/payments",
                        "/api/demo/payments/**",
                        "/api/demo/draft",
                        "/api/demo/account/email")
                    .hasRole("CUSTOMER")
                    .requestMatchers("/api/demo/intelligence", "/api/demo/intelligence/**")
                    .hasAnyRole("AGENT", "ADMIN")
                    .requestMatchers("/api/demo/investigations", "/api/demo/investigations/**")
                    .hasAnyRole("AGENT", "ADMIN")
                    .requestMatchers(HttpMethod.PATCH, "/api/demo/tickets/*/assign")
                    .hasRole("ADMIN")
                    .requestMatchers(HttpMethod.PATCH, "/api/demo/tickets/*/status")
                    .hasAnyRole("AGENT", "ADMIN")
                    .requestMatchers(HttpMethod.POST, "/api/demo/tickets")
                    .hasRole("CUSTOMER")
                    .requestMatchers("/", "/index.html", "/api/demo/**")
                    .authenticated()
                    .anyRequest()
                    .denyAll())
        .requestCache(cache -> cache.disable())
        .formLogin(
            login ->
                login
                    .loginPage("/login")
                    .loginProcessingUrl("/login")
                    .defaultSuccessUrl("/", true)
                    .permitAll())
        .logout(logout -> logout.logoutSuccessUrl("/login").permitAll())
        .httpBasic(basic -> basic.disable())
        .build();
  }

  @Bean
  ApplicationRunner portfolioCatalog(
      ServiceCatalogRepository catalog, KnowledgeArticleRepository articles) {
    return args -> {
      if (!catalog.existsByCodeIgnoreCase("WARRANTY")) {
        catalog.save(
            new ServiceCatalogItem(
                "WARRANTY",
                "Warranty assistance",
                "Get help with a defective purchase.",
                "Product support",
                BigDecimal.ZERO));
      }
      if (!catalog.existsByCodeIgnoreCase("RETURN")) {
        catalog.save(
            new ServiceCatalogItem(
                "RETURN",
                "Return or replacement",
                "Understand eligibility for a replacement.",
                "Orders",
                BigDecimal.ZERO));
      }
      if (!articles.existsBySlugIgnoreCase("duplicate-charge")) {
        articles.save(
            new KnowledgeArticle(
                "duplicate-charge",
                "Duplicate payment charged twice",
                "Check duplicate bank charges for a single order.",
                "Compare the two transaction references with the order. Check whether both charges"
                    + " settled before escalating the duplicate to billing. Do not ask for card"
                    + " numbers or PINs.",
                true));
      }
      if (!articles.existsBySlugIgnoreCase("incident-review")) {
        articles.save(
            new KnowledgeArticle(
                "incident-review",
                "Check for a shared service issue",
                "When multiple customers report a similar problem.",
                "Compare the affected service, timing and error messages. Verify a shared cause"
                    + " before resolving tickets together.",
                true));
      }
      if (!articles.existsBySlugIgnoreCase("payment-callbacks")) {
        articles.save(
            new KnowledgeArticle(
                "payment-callbacks",
                "Investigate delayed checkout confirmations",
                "Reconcile successful debits with order confirmations.",
                "Compare provider confirmations with received payment callbacks during the reported"
                    + " interval. Trace one affected order before retrying any payment.",
                true));
      }
      if (!articles.existsBySlugIgnoreCase("warranty")) {
        articles.save(
            new KnowledgeArticle(
                "warranty",
                "How to request warranty support",
                "Find the steps to raise a warranty claim.",
                "Keep your order reference and describe the product issue. Include when the issue"
                    + " started and what you have tried.",
                true));
      }
      if (!articles.existsBySlugIgnoreCase("returns")) {
        articles.save(
            new KnowledgeArticle(
                "returns",
                "Track a replacement request",
                "Understand your ticket status.",
                "Open your ticket to see its current status, SLA deadline and support"
                    + " conversation.",
                true));
      }
    };
  }
}
