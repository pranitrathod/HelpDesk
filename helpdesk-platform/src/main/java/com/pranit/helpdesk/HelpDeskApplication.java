package com.pranit.helpdesk;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

@SpringBootApplication
@org.springframework.data.jpa.repository.config.EnableJpaRepositories(basePackages = "com.pranit.helpdesk.repository")
public class HelpDeskApplication {
  public static void main(String[] args) {
    SpringApplication.run(HelpDeskApplication.class, args);
  }
}