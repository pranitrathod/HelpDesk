import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, OnInit, Output, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HelpDeskApi, requestError } from './helpdesk-api.service';
import { Bootstrap, Charge, Comment, HistoryEntry, Role, Status, Ticket, Triage } from './models';
import { label, paymentLabel, statuses } from './ticket-display';

@Component({
  selector: 'app-ticket-detail',
  imports: [CommonModule, FormsModule],
  templateUrl: './ticket-detail.component.html',
})
export class TicketDetailComponent implements OnInit {
  @Input({ required: true }) ticket!: Ticket;
  @Input({ required: true }) agents!: Bootstrap['agents'];
  @Input({ required: true }) role!: Role;
  @Input({ required: true }) charges!: Charge[];
  @Output() updated = new EventEmitter<Ticket>();
  @Output() back = new EventEmitter<void>();
  @Output() checkout = new EventEmitter<number>();
  @Output() paymentRequested = new EventEmitter<void>();

  private readonly api = inject(HelpDeskApi);
  readonly statuses = statuses;
  readonly label = label;
  readonly paymentLabel = paymentLabel;
  busy = false;
  notice = '';
  error = '';
  agentId?: number;
  nextStatus: Status = 'IN_PROGRESS';
  reason = '';
  amount?: number;
  comments: Comment[] = [];
  commentsLoading = false;
  message = '';
  replyTo: number | null = null;
  history: HistoryEntry[] = [];
  historyState: 'loading' | 'ready' | 'error' = 'loading';
  private historyRequest = 0;
  aiResult?: Triage;
  aiFailed = false;
  aiBusy = false;

  get isStaff() {
    return this.role === 'admin' || this.role === 'agent';
  }

  get commentPrompt(): string {
    if (this.replyTo !== null) return 'Write a reply…';
    return this.isStaff
      ? 'Share an update with the customer or ask for more details…'
      : 'Add an update or ask the support team a question…';
  }

  ngOnInit() {
    this.agentId =
      this.agents.find((agent) => agent.name === this.ticket.assignee)?.id ?? this.agents[0]?.id;
    this.nextStatus = this.ticket.status === 'OPEN' ? 'IN_PROGRESS' : 'RESOLVED';
    if (this.isStaff) void this.analyze(this.ticket);
    void this.loadHistory(this.ticket.id);
    void this.loadComments();
  }

  async analyze(ticket: Ticket) {
    if (!this.isStaff || this.aiBusy) return;
    this.aiBusy = true;
    this.aiFailed = false;
    try {
      this.aiResult = await this.api.analyze(ticket);
    } catch {
      this.aiFailed = true;
    } finally {
      this.aiBusy = false;
    }
  }

  async loadHistory(id: number) {
    const request = ++this.historyRequest;
    this.historyState = 'loading';
    try {
      const entries = await this.api.history(id);
      if (request !== this.historyRequest) return;
      this.history = entries;
      this.historyState = 'ready';
    } catch {
      if (request === this.historyRequest) this.historyState = 'error';
    }
  }

  private async loadComments() {
    this.commentsLoading = true;
    try {
      this.comments = await this.api.comments(this.ticket.id);
    } catch (error) {
      this.error = requestError(error);
    } finally {
      this.commentsLoading = false;
    }
  }

  comment() {
    if (this.commentsLoading || !this.message.trim()) return;
    return this.save(async () => {
      const comment = await this.api.comment(this.ticket.id, this.message.trim(), this.replyTo);
      this.comments = [...this.comments, comment];
      this.message = '';
      this.replyTo = null;
    });
  }

  change(kind: 'assign' | 'status') {
    const change =
      kind === 'status'
        ? { status: this.nextStatus }
        : this.agentId
          ? { agentId: this.agentId }
          : undefined;
    if (!change) return;
    return this.save(async () => {
      const ticket = await this.api.updateTicket(this.ticket.id, change);
      this.updated.emit(ticket);
    }, 'Ticket updated.');
  }

  chargeFor(id: number) {
    return this.charges.find((charge) => charge.ticketId === id);
  }

  requestPayment(id: number) {
    const amount = this.amount;
    const reason = this.reason.trim();
    if (!amount || !reason) return;
    return this.save(async () => {
      await this.api.requestPayment(id, amount, reason);
      this.paymentRequested.emit();
    }, 'Payment requested.');
  }

  uploadProof(input: HTMLInputElement, charge: Charge) {
    const file = input.files?.[0];
    input.value = '';
    if (!file) return;
    if (
      !file.size ||
      file.size >= 4_000_000 ||
      file.type !== 'application/pdf' ||
      !file.name.toLowerCase().endsWith('.pdf')
    ) {
      this.error = 'Select a non-empty PDF under 4 MB.';
      return;
    }
    return this.save(async () => {
      await this.api.attachReceipt(charge.ticketId, file);
      charge.hasProof = true;
    }, 'Receipt attached. Payment status is unchanged.');
  }

  private async save(action: () => Promise<void>, confirmation = '') {
    if (this.busy) return;
    this.busy = true;
    this.error = this.notice = '';
    try {
      await action();
      this.notice = confirmation;
      void this.loadHistory(this.ticket.id);
    } catch (error) {
      this.error = requestError(error);
    } finally {
      this.busy = false;
    }
  }
}
