# HelpDesk interactive portfolio

The Angular 20 UI is built into the existing Java 17 Spring Boot application by the root Dockerfile. The portfolio profile uses the existing service layer and H2 in-memory persistence, seeded fictional tickets, session ownership and CSRF protection. The portfolio event publisher writes each ticket event to an H2 journal inside the transaction that changed the ticket. Real payment and original API routes are blocked. No real customer information should be entered. Data resets when the instance restarts. Session creation and mutations have basic capacity limits; this is not production authentication or abuse prevention.

## Deploy free on Render
Create a Web Service from this GitHub repository, choose branch `portfolio/angular-demo`, Docker runtime, repository root, Free instance, and health check `/actuator/health`. The Dockerfile enables the portfolio profile. The root render.yaml is also supplied for Blueprint deployment. Use the URL assigned by Render, not a guessed subdomain. Free instances may sleep and restart. Check logs and test opening the dashboard, creating a ticket, changing status and posting a comment before sharing the link.

## Run locally
```sh
docker build -t helpdesk-portfolio .
docker run --rm -p 8080:8080 helpdesk-portfolio
```
Open http://localhost:8080. No payment keys or MySQL/Kafka services are required for the portfolio profile.

For development, run `mvn spring-boot:run -Dspring-boot.run.profiles=portfolio` inside helpdesk-platform, then `npm install && npm start` inside frontend. Open http://localhost:4200.

The Java 17 package and Angular production build were tested together locally. Browser checks covered assignment, comments, resolution, history, the next SLA deadline, session isolation and a mobile viewport. The hosted service requires a separate deployment check.

## Demo access

Use `customer / customer`, `agent / agent`, or `admin / admin`. These intentionally simple credentials are for the isolated portfolio profile only, never production.
