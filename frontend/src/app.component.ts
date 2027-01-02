import { CommonModule } from '@angular/common';
import { Component, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HelpDeskApi, requestError } from './helpdesk-api.service';
import { icons } from './icons';
import { InvestigationsComponent } from './investigations.component';
import { Article, Bootstrap, Catalog, Charge, Role, Status, Ticket } from './models';
import { NewTicketComponent, TicketForm } from './new-ticket.component';
import { OverviewComponent } from './overview.component';
import { PaymentsComponent } from './payments.component';
import { TicketDetailComponent } from './ticket-detail.component';
import { label, paymentLabel, statuses } from './ticket-display';

const pages = [
  'Overview',
  'Investigations',
  'Tickets',
  'New ticket',
  'Service catalog',
  'Payments',
  'FAQ',
] as const;
type Page = (typeof pages)[number];

@Component({
  selector: 'app-root',
  imports: [
    CommonModule,
    FormsModule,
    PaymentsComponent,
    InvestigationsComponent,
    NewTicketComponent,
    OverviewComponent,
    TicketDetailComponent,
  ],
  templateUrl: './app.component.html',
})
export class AppComponent implements OnInit {
  private readonly api = inject(HelpDeskApi);
  readonly icons = icons;
  readonly statuses = statuses;
  readonly label = label;
  readonly paymentLabel = paymentLabel;

  page: Page = 'Overview';
  role?: Role;
  displayName = '';
  csrf = '';
  needsEmail = false;
  accountEmail = '';
  currentPassword = '';
  loading = true;
  ready = false;
  busy = false;
  error = '';
  notice = '';

  tickets: Ticket[] = [];
  selected?: Ticket;
  ticketForm: TicketForm = { title: '', description: '' };
  agents: Bootstrap['agents'] = [];
  charges: Charge[] = [];
  paymentId?: number;
  catalog: Catalog[] = [];
  articles: Article[] = [];
  query = '';
  filter: Status | 'ALL' = 'ALL';
  articleQuery = '';

  get isStaff() {
    return this.role === 'agent' || this.role === 'admin';
  }

  get visibleNav() {
    return pages.filter((item) => {
      if (item === 'Payments' || item === 'New ticket') return this.role === 'customer';
      if (item === 'Investigations') return this.isStaff;
      return true;
    });
  }

  get matchingArticles() {
    const search = this.articleQuery.trim().toLowerCase();
    return this.articles.filter((article) =>
      [article.title, article.summary, article.content].some((value) =>
        value.toLowerCase().includes(search),
      ),
    );
  }

  get visible() {
    const search = this.query.toLowerCase().trim();
    return this.tickets.filter((ticket) => {
      if (this.filter !== 'ALL' && ticket.status !== this.filter) return false;
      const fields = [
        ticket.title,
        ticket.description,
        ticket.requester,
        ticket.assignee ?? '',
        String(ticket.id),
      ];
      return fields.some((value) => value.toLowerCase().includes(search));
    });
  }

  ngOnInit() {
    void this.load();
  }

  async load() {
    this.loading = !this.ready;
    this.error = '';
    try {
      const data = await this.api.bootstrap();
      this.needsEmail = data.needsEmail;
      this.role = data.role;
      this.displayName = data.name;
      this.agents = data.agents;
      this.charges = data.charges;
      this.csrf = data.csrfToken;
      this.tickets = data.tickets;
      this.catalog = data.catalog;
      this.articles = data.articles;
      this.ready = true;
    } catch (error) {
      this.error = requestError(error);
    } finally {
      this.loading = false;
    }
  }

  async addEmail() {
    if (this.busy) return;
    this.busy = true;
    this.error = '';
    try {
      await this.api.addEmail(this.accountEmail, this.currentPassword);
      this.needsEmail = false;
      this.notice = 'Email saved. You can now sign in with your username or email address.';
    } catch {
      this.error = 'Check your current password and use an available email address.';
    } finally {
      this.currentPassword = '';
      this.busy = false;
    }
  }

  navigate(page: Page) {
    window.scrollTo(0, 0);
    this.page = page;
    this.paymentId = undefined;
    this.selected = undefined;
    this.currentPassword = '';
    this.notice = this.error = '';
  }

  select(ticket: Ticket) {
    this.navigate('Tickets');
    this.selected = ticket;
  }

  created(ticket: Ticket) {
    this.ticketForm = { title: '', description: '' };
    this.query = '';
    this.filter = 'ALL';
    this.select(ticket);
    this.updateTicket(ticket);
    this.notice = 'Ticket created.';
  }

  updateTicket(ticket: Ticket) {
    const existing = this.tickets.some((item) => item.id === ticket.id);
    this.tickets = existing
      ? this.tickets.map((item) => (item.id === ticket.id ? ticket : item))
      : [ticket, ...this.tickets];
    this.selected = ticket;
  }

  payFor(id: number) {
    this.navigate('Payments');
    this.paymentId = id;
  }

  isPaid(id: number) {
    return this.charges.some((charge) => charge.ticketId === id && charge.paidAt);
  }

  recordPayment(charge: Charge) {
    this.charges = this.charges.map((item) => (item.ticketId === charge.ticketId ? charge : item));
  }
}
