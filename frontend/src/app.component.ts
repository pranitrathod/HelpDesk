import { PaymentsComponent } from './payments.component';
import { Component, OnInit, inject } from '@angular/core';
import { CommonModule } from '@angular/common';
import { FormsModule } from '@angular/forms';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { firstValueFrom } from 'rxjs';
import {
  Incident,
  InvestigationBoard,
  Article,
  Bootstrap,
  Charge,
  Catalog,
  Comment,
  HistoryEntry,
  Status,
  Ticket,
} from './models';

@Component({
  selector: 'app-root',
  standalone: true,
  imports: [CommonModule, FormsModule, PaymentsComponent],
  templateUrl: './app.component.html',
})
export class AppComponent implements OnInit {
  private readonly http = inject(HttpClient);
  csrf = '';
  private pendingCreation: { payload: string; key: string } | null = null;

  tickets: Ticket[] = [];
  comments: Comment[] = [];
  history: HistoryEntry[] = [];
  historyState: 'loading' | 'ready' | 'error' = 'loading';
  private historyRequest = 0;
  private commentRequest = 0;
  commentsLoading = false;
  catalog: Catalog[] = [];
  articles: Article[] = [];
  articleQuery = '';

  get matchingArticles(): Article[] {
    const query = this.articleQuery.trim().toLowerCase();
    return this.articles.filter((article) =>
      [article.title, article.summary, article.content].some((value) =>
        value.toLowerCase().includes(query),
      ),
    );
  }
  selected: Ticket | null = null;

  page = 'Overview';
  query = '';
  filter = 'ALL';
  loading = true;
  busy = false;
  error = '';
  notice = '';
  ready = false;

  title = '';
  description = '';
  message = '';
  replyTo: number | null = null;
  nextStatus: Status = 'IN_PROGRESS';

  readonly statuses: Status[] = ['OPEN', 'IN_PROGRESS', 'WAITING_FOR_USER', 'RESOLVED', 'CLOSED'];
  readonly icons: Record<string, string> = {
    Overview: 'M3 3h7v8H3z M14 3h7v5h-7z M3 15h7v6H3z M14 12h7v9h-7z',
    Investigations: 'M10 3a7 7 0 1 0 0 14 7 7 0 0 0 0-14 M15 15l6 6',
    Tickets: 'M3 6h18v4a2 2 0 0 0 0 4v4H3v-4a2 2 0 0 0 0-4z M15 8v2m0 4v2',
    'New ticket': 'M4 4h16v16H4z M8 12h8m-4-4v8',
    'Service catalog': 'M3 7l9-4 9 4-9 4z M3 12l9 4 9-4 M3 17l9 4 9-4',
    Payments: 'M3 5h18v14H3z M3 10h18 M6 15h4',
    FAQ: 'M12 5v15 M12 6Q8 3 3 5v13q5-2 9 2 4-4 9-2V5q-5-2-9 1z',
    Active: 'M2 13h5l3-8 4 14 3-8 2 2h3',
    Resolved: 'M21 12a9 9 0 1 1-4-7.5 M8 11l4 4 9-10',
    Deadline: 'M21 12a9 9 0 1 1-18 0 9 9 0 0 1 18 0z M12 6v6l4 3',
  };
  readonly nav = [
    'Overview',
    'Investigations',
    'Tickets',
    'New ticket',
    'Service catalog',
    'Payments',
    'FAQ',
  ];

  private analysisRequest = 0;
  aiFailed = false;
  get isStaff(): boolean {
    return this.role === 'agent' || this.role === 'admin';
  }
  aiResult: { category: string; priority: string; suggestion: string } | null = null;
  aiBusy = false;
  role = '';
  get visibleNav(): string[] {
    return this.nav.filter((item) => {
      if (item === 'Payments' || item === 'New ticket') return this.role === 'customer';
      if (item === 'Investigations') return this.isStaff;
      return true;
    });
  }

  displayName = '';
  agents: Bootstrap['agents'] = [];
  agentId?: number;
  charges: Charge[] = [];
  paymentId?: number;
  amount?: number;
  reason = '';
  resolutions: Record<string, string | undefined> = {};
  excluded: Record<number, boolean> = {};

  chargeFor(id: number) {
    return this.charges.find((c) => c.ticketId === id);
  }

  paymentLabel(ticket: Ticket) {
    const charge = this.chargeFor(ticket.id);
    if (!charge) return 'No payment required';
    return charge.paidAt ? 'Paid' : this.isActive(ticket) ? 'Payment due' : 'Unpaid · inactive';
  }

  recordPayment(charge: Charge) {
    this.charges = this.charges.map((c) => (c.ticketId === charge.ticketId ? charge : c));
  }

  async requestPayment(id: number) {
    if (this.busy || !this.amount || !this.reason.trim()) return;
    this.busy = true;
    this.error = '';
    try {
      await firstValueFrom(
        this.http.post(
          '/api/demo/tickets/' + id + '/charge',
          { amount: this.amount, reason: this.reason.trim() },
          { headers: this.headers() },
        ),
      );
      await this.load();
      await this.loadHistory(id);
      this.notice = 'Payment requested.';
    } catch (error) {
      this.fail(error);
    } finally {
      this.busy = false;
    }
  }

  async uploadProof(input: HTMLInputElement, charge: Charge) {
    const file = input.files?.[0];
    if (!file) return;
    input.value = '';
    this.notice = this.error = '';
    if (
      file.size >= 4000000 ||
      !file.size ||
      file.type !== 'application/pdf' ||
      !file.name.toLowerCase().endsWith('.pdf')
    ) {
      this.error = 'Select a non-empty PDF under 4 MB.';
      return;
    }
    const form = new FormData();
    form.append('file', file);
    this.busy = true;
    try {
      await firstValueFrom(
        this.http.post('/api/demo/tickets/' + charge.ticketId + '/proof', form, {
          headers: this.headers(),
        }),
      );
      charge.hasProof = true;
      this.notice = 'Receipt attached. Payment status is unchanged.';
      await this.loadHistory(charge.ticketId);
    } catch (error) {
      this.fail(error);
    } finally {
      this.busy = false;
    }
  }

  included(incident: Incident) {
    return incident.reports.filter((t) => !this.excluded[t.id]).map((t) => t.id);
  }

  async resolveGroup(incident: Incident) {
    const revision = incident.revision;
    const ticketIds = this.included(incident);
    const message = this.resolutions[revision]?.trim();
    if (this.busy || !message || ticketIds.length < 2) return;
    this.busy = true;
    this.notice = this.error = '';
    try {
      await firstValueFrom(
        this.http.post(
          '/api/demo/investigations/resolve',
          { revision, ticketIds, message },
          { headers: this.headers() },
        ),
      );
      await this.load();
      await this.loadInvestigations();
      if (!this.error)
        this.notice =
          ticketIds.length + ' tickets resolved. Each customer received the shared reply.';
    } catch (error) {
      this.fail(error);
    } finally {
      this.busy = false;
    }
  }

  get recentActive(): Ticket[] {
    return this.tickets
      .filter((t) => this.isActive(t))
      .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt) || b.id - a.id);
  }

  ngOnInit(): void {
    void this.load();
  }

  needsEmail = false;
  accountEmail = '';
  currentPassword = '';

  async addEmail(): Promise<void> {
    if (this.busy) return;
    this.busy = true;
    this.error = '';
    try {
      const body = { email: this.accountEmail, password: this.currentPassword };
      await firstValueFrom(this.http.post('/api/demo/account/email', body, {headers: this.headers()}));
      this.needsEmail = false;
      this.notice = 'Email saved. You can now sign in with your username or email address.';
    } catch {
      this.error = 'Check your current password and use an available email address.';
    } finally {
      this.currentPassword = '';
      this.busy = false;
    }
  }

  async load(): Promise<void> {
    this.loading = true;
    this.error = '';

    try {
      const data = await firstValueFrom(this.http.get<Bootstrap>('/api/demo/bootstrap'));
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
      this.fail(error);
    } finally {
      this.loading = false;
    }
  }

  statusCount(status: Status): number {
    return this.tickets.filter((ticket) => ticket.status === status).length;
  }

  statusShare(status: Status): number {
    return this.tickets.length ? (100 * this.statusCount(status)) / this.tickets.length : 0;
  }

  get active(): number {
    return this.tickets.filter((ticket) => this.isActive(ticket)).length;
  }

  get resolved(): number {
    return this.tickets.length - this.active;
  }

  get overdue(): number {
    return this.tickets.filter(
      (ticket) => this.isActive(ticket) && Date.parse(ticket.slaDueAt) < Date.now(),
    ).length;
  }

  get deadlineQueue(): Ticket[] {
    return this.tickets
      .filter((ticket) => this.isActive(ticket))
      .sort((a, b) => Date.parse(a.slaDueAt) - Date.parse(b.slaDueAt) || a.id - b.id);
  }

  async loadHistory(id: number): Promise<void> {
    const request = ++this.historyRequest;
    this.historyState = 'loading';
    this.history = [];
    try {
      const entries = await firstValueFrom(
        this.http.get<HistoryEntry[]>('/api/demo/tickets/' + id + '/history'),
      );
      if (this.selected?.id === id && request === this.historyRequest) {
        this.history = entries;
        this.historyState = 'ready';
      }
    } catch {
      if (this.selected?.id === id && request === this.historyRequest) this.historyState = 'error';
    }
  }

  get visible(): Ticket[] {
    const search = this.query.toLowerCase().trim();

    return this.tickets.filter((ticket) => {
      const matchesStatus = this.filter === 'ALL' || ticket.status === this.filter;
      const matchesSearch = [
        ticket.title,
        ticket.description,
        ticket.requester,
        ticket.assignee || '',
        String(ticket.id),
      ].some((value) => value.toLowerCase().includes(search));

      return matchesStatus && matchesSearch;
    });
  }

  label(value: string): string {
    return value
      .replace(/_/g, ' ')
      .toLowerCase()
      .replace(/^./, (char) => char.toUpperCase());
  }

  navigate(page: string): void {
    window.scrollTo(0, 0);
    this.page = page;
    this.paymentId = undefined;
    this.clearDraft();
    ++this.commentRequest;
    this.commentsLoading = false;
    ++this.analysisRequest;
    this.aiResult = null;
    this.selected = null;
    this.notice = '';
    this.error = '';
    if (page === 'Investigations') void this.loadInvestigations();
  }

  board: InvestigationBoard | null = null;
  investigating = false;
  findings: Record<string, string> = {};

  async loadInvestigations(): Promise<void> {
    if (this.investigating || !this.isStaff) return;
    this.investigating = true;
    this.notice = '';
    this.error = '';
    try {
      this.board = await firstValueFrom(
        this.http.get<InvestigationBoard>('/api/demo/investigations'),
      );
      for (const incident of this.board.incidents) {
        this.findings[incident.revision] ??= incident.finding;
      }
    } catch (error) {
      this.fail(error);
    } finally {
      this.investigating = false;
    }
  }

  async review(incident: Incident, decision: string): Promise<void> {
    if (this.busy || this.investigating) return;
    this.notice = '';
    this.busy = true;
    try {
      await firstValueFrom(
        this.http.post(
          '/api/demo/investigations/review',
          {
            revision: incident.revision,
            decision,
            finding: this.findings[incident.revision] || '',
          },
          { headers: this.headers() },
        ),
      );
      delete this.findings[incident.revision];
      await this.loadInvestigations();
      if (!this.error && this.page === 'Investigations') this.notice = 'Review saved.';
    } catch (error) {
      this.fail(error);
    } finally {
      this.busy = false;
    }
  }

  async analyze(ticket: Ticket): Promise<void> {
    if (!this.isStaff || this.selected?.id !== ticket.id) return;
    const request = ++this.analysisRequest;
    this.aiResult = null;
    this.aiFailed = false;
    this.aiBusy = true;
    try {
      const result = await firstValueFrom(
        this.http.post<NonNullable<AppComponent['aiResult']>>(
          '/api/demo/intelligence',
          { text: ticket.title + '\n' + ticket.description },
          { headers: this.headers() },
        ),
      );
      if (request === this.analysisRequest) this.aiResult = result;
    } catch {
      if (request === this.analysisRequest) this.aiFailed = true;
    } finally {
      if (request === this.analysisRequest) this.aiBusy = false;
    }
  }

  draft?: { category: string; question: string; suggestion: string; modelAvailable: boolean };
  drafting = false;
  private draftVersion = 0;
  original?: string;

  clearDraft(): void {
    this.draftVersion++;
    this.draft = undefined;
    this.original = undefined;
    this.drafting = false;
  }

  async suggest(): Promise<void> {
    const version = ++this.draftVersion;
    this.drafting = true;
    this.error = '';
    try {
      const draft = await firstValueFrom(
        this.http.post<NonNullable<AppComponent['draft']>>(
          '/api/demo/draft',
          { description: this.description },
          { headers: this.headers() },
        ),
      );
      if (version === this.draftVersion) this.draft = draft;
    } catch {
      if (version === this.draftVersion)
        this.error = 'Suggestions unavailable. You can still submit your description.';
    } finally {
      if (version === this.draftVersion) this.drafting = false;
    }
  }

  applyDraft(): void {
    if (!this.draft || this.draft.suggestion.length > 4000) return;
    this.original = this.description;
    this.description = this.draft.suggestion;
    this.draft = undefined;
  }

  async create(): Promise<void> {
    if (this.busy || !this.title.trim() || !this.description.trim()) return;

    this.busy = true;
    this.error = '';

    const request = {
      title: this.title.trim(),
      description: this.description.trim(),
    };

    const payload = JSON.stringify(request);
    if (this.pendingCreation?.payload !== payload) {
      this.pendingCreation = { payload, key: crypto.randomUUID() };
    }
    try {
      const ticket = await firstValueFrom(
        this.http.post<Ticket>('/api/demo/tickets', request, {
          headers: { ...this.headers(), 'Idempotency-Key': this.pendingCreation.key },
        }),
      );

      this.clearDraft();
      this.pendingCreation = null;
      this.title = '';
      this.description = '';
      this.query = '';
      this.filter = 'ALL';
      this.page = 'Tickets';
      this.replace(ticket);
      this.comments = [];
      this.message = '';
      this.replyTo = null;
      this.nextStatus = 'IN_PROGRESS';
      this.notice = 'Ticket created.';
      void this.loadHistory(ticket.id);
    } catch (error) {
      this.fail(error);
    } finally {
      this.busy = false;
    }
  }

  async select(ticket: Ticket): Promise<void> {
    const request = ++this.commentRequest;
    this.commentsLoading = true;
    window.scrollTo(0, 0);
    this.agentId =
      this.agents.find((agent) => agent.name === ticket.assignee)?.id ?? this.agents[0]?.id;
    this.reason = '';
    this.amount = undefined;
    this.selected = ticket;
    this.notice = '';
    if (this.isStaff) void this.analyze(ticket);
    void this.loadHistory(ticket.id);
    this.page = 'Tickets';
    this.comments = [];
    this.message = '';
    this.replyTo = null;
    this.nextStatus = ticket.status === 'OPEN' ? 'IN_PROGRESS' : 'RESOLVED';
    this.error = '';

    try {
      const comments = await firstValueFrom(
        this.http.get<Comment[]>('/api/demo/tickets/' + ticket.id + '/comments'),
      );

      if (request === this.commentRequest) {
        this.comments = comments;
      }
    } catch (error) {
      if (request === this.commentRequest) this.fail(error);
    } finally {
      if (request === this.commentRequest) this.commentsLoading = false;
    }
  }

  async change(kind: 'assign' | 'status'): Promise<void> {
    if (!this.selected || this.busy) return;

    const id = this.selected.id;
    const request = kind === 'status' ? { status: this.nextStatus } : { agentId: this.agentId };
    this.busy = true;
    this.error = '';

    try {
      const ticket = await firstValueFrom(
        this.http.patch<Ticket>('/api/demo/tickets/' + id + '/' + kind, request, {
          headers: this.headers(),
        }),
      );

      const stillSelected = this.selected?.id === id;
      this.tickets = this.tickets.map((item) => (item.id === id ? ticket : item));
      if (stillSelected) {
        this.selected = ticket;
        this.notice = 'Ticket updated.';
        void this.loadHistory(id);
      }
    } catch (error) {
      this.fail(error);
    } finally {
      this.busy = false;
    }
  }

  async comment(): Promise<void> {
    if (!this.selected || !this.message.trim() || this.commentsLoading || this.busy) return;

    const id = this.selected.id;
    this.busy = true;
    this.error = '';

    try {
      const comment = await firstValueFrom(
        this.http.post<Comment>(
          '/api/demo/tickets/' + id + '/comments',
          { message: this.message.trim(), parentCommentId: this.replyTo },
          { headers: this.headers() },
        ),
      );

      if (this.selected?.id === id) {
        this.comments = [...this.comments, comment];
        void this.loadHistory(id);
        this.message = '';
        this.replyTo = null;
      }
    } catch (error) {
      this.fail(error);
    } finally {
      this.busy = false;
    }
  }

  private isActive(ticket: Ticket): boolean {
    return ticket.status !== 'CLOSED' && ticket.status !== 'RESOLVED';
  }

  private headers(): Record<string, string> {
    return { 'X-CSRF-TOKEN': this.csrf };
  }

  private fail(error: unknown): void {
    this.error =
      error instanceof HttpErrorResponse
        ? error.error?.message || 'Request failed (' + error.status + '). Please retry.'
        : 'Unexpected error. Please retry.';
  }

  private replace(ticket: Ticket): void {
    const exists = this.tickets.some((item) => item.id === ticket.id);

    this.tickets = exists
      ? this.tickets.map((item) => (item.id === ticket.id ? ticket : item))
      : [ticket, ...this.tickets];

    this.selected = ticket;
  }
}
