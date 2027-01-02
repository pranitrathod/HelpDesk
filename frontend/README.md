# HelpDesk web client

[Run the website](../README.md#run-locally) · [Backend API](../helpdesk-platform/README.md#api-and-authorization) · [Deployment](../PORTFOLIO.md)

The web client uses Angular 20, standalone components and strict TypeScript. Spring Boot serves [the sign-in page](../helpdesk-platform/src/main/resources/portfolio-login.html) and the compiled Angular application. Both use the same origin and session.

## Develop locally

Use Node.js 22.12+ and npm. From the repository root, install the locked dependencies and build the website.

```sh
cd frontend
npm ci
npm run build
```

Start the [Spring Boot application](../helpdesk-platform/README.md#run-from-source) on port 8080. For UI changes, run the following in a second terminal from `frontend/`.

```sh
npm run build -- --watch
```

Open [localhost:8080/login](http://localhost:8080/login). Refresh after each successful rebuild. Spring Boot reads the files in `dist/helpdesk/browser/` when started with the static resource location in the backend guide. Running the Angular development server alone leaves the sign-in page and session API unavailable.

## Source map

| Area | Files |
| --- | --- |
| Navigation, role-specific pages and shared state | [App component](src/app.component.ts) and [layout](src/app.component.html) |
| Queue and SLA summaries | [Overview](src/overview.component.ts) |
| Ticket submission and draft suggestions | [New ticket](src/new-ticket.component.ts) |
| Conversation, staff actions and ticket history | [Ticket details](src/ticket-detail.component.ts) |
| Group review, notes and shared resolutions | [Investigations](src/investigations.component.ts) |
| Simulated UPI and card checkout | [Payments](src/payments.component.ts) |
| HTTP methods, request headers and response types | [HelpDeskApi](src/helpdesk-api.service.ts) and [models](src/models.ts) |
| Shared labels, status formatting and styles | [Ticket display](src/ticket-display.ts) and [stylesheet](src/styles.css) |

The application loads `/api/demo/bootstrap` after sign-in. The API client stores the CSRF token in memory and sends it with changes. The backend enforces permissions even if a user bypasses UI controls.

Checkout validates test data in the browser. Only the ticket ID, quoted amount and simulated payment method or outcome go to the server. Card numbers, CVVs and UPI IDs stay out of the request.

## Browser tests

Run `npm run format:check` and `npm run build` in this directory. For the browser suite, start a fresh local app with the matching model using the [Docker quick start](../README.md#run-locally). The tests create tickets, submit replies, simulate payments and resolve incidents.

From the **repository root**, with Chrome installed, run the same browser checks as [GitHub Actions](../.github/workflows/portfolio-smoke.yml).

```sh
mkdir -p screens
npm install --no-save --ignore-scripts --package-lock=false playwright@1.55.1
node tests/portfolio-browser.cjs
```

Set `CHROME_BIN` to use another Chromium executable. The [test suite](../tests/portfolio-browser.cjs) captures mobile and desktop screenshots in `screens/` and checks for horizontal overflow, browser errors and internal terminology in the interface.
