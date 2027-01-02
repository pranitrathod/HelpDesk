import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { firstValueFrom } from 'rxjs';
import {
  Bootstrap,
  Charge,
  Checkout,
  Comment,
  Draft,
  HistoryEntry,
  InvestigationBoard,
  ReviewDecision,
  Ticket,
  TicketInput,
  Triage,
  Status,
} from './models';

@Injectable({ providedIn: 'root' })
export class HelpDeskApi {
  private readonly http = inject(HttpClient);
  private readonly base = '/api/demo';
  private token = '';

  async bootstrap(): Promise<Bootstrap> {
    const data = await this.get<Bootstrap>('/bootstrap');
    this.token = data.csrfToken;
    return data;
  }

  addEmail(email: string, password: string) {
    return this.post<void>('/account/email', { email, password });
  }

  suggest(description: string) {
    return this.post<Draft>('/draft', { description });
  }

  create(input: TicketInput, requestKey: string) {
    return this.post<Ticket>('/tickets', input, { 'Idempotency-Key': requestKey });
  }

  analyze(ticket: Ticket) {
    return this.post<Triage>('/intelligence', { text: ticket.title + '\n' + ticket.description });
  }

  updateTicket(id: number, change: { status: Status } | { agentId: number }) {
    const action = 'status' in change ? 'status' : 'assign';
    return firstValueFrom(
      this.http.patch<Ticket>(this.base + '/tickets/' + id + '/' + action, change, {
        headers: this.headers(),
      }),
    );
  }

  history(id: number) {
    return this.get<HistoryEntry[]>('/tickets/' + id + '/history');
  }

  comments(id: number) {
    return this.get<Comment[]>('/tickets/' + id + '/comments');
  }

  comment(id: number, message: string, parentCommentId: number | null) {
    return this.post<Comment>('/tickets/' + id + '/comments', { message, parentCommentId });
  }

  requestPayment(id: number, amount: number, reason: string) {
    return this.post<void>('/tickets/' + id + '/charge', { amount, reason });
  }

  pay(checkout: Checkout) {
    return this.post<Charge>('/payments', checkout);
  }

  attachReceipt(id: number, file: File) {
    const data = new FormData();
    data.append('file', file);
    return this.post<void>('/tickets/' + id + '/proof', data);
  }

  investigations() {
    return this.get<InvestigationBoard>('/investigations');
  }

  review(revision: string, decision: ReviewDecision, finding: string) {
    return this.post<void>('/investigations/review', { revision, decision, finding });
  }

  resolve(revision: string, ticketIds: number[], message: string) {
    return this.post<void>('/investigations/resolve', { revision, ticketIds, message });
  }

  private get<T>(path: string) {
    return firstValueFrom(this.http.get<T>(this.base + path));
  }

  private post<T>(path: string, body: unknown, extraHeaders: Record<string, string> = {}) {
    return firstValueFrom(
      this.http.post<T>(this.base + path, body, {
        headers: { ...this.headers(), ...extraHeaders },
      }),
    );
  }

  private headers() {
    return { 'X-CSRF-TOKEN': this.token };
  }
}

export function requestError(error: unknown): string {
  if (error instanceof HttpErrorResponse) {
    if (error.status === 0) return 'Check your connection and try again.';
    if (error.status === 401 || error.status === 403) return 'Check your access or sign in again.';
    if (error.status < 500 && typeof error.error?.message === 'string') return error.error.message;
  }
  return 'We could not complete this request. Please try again.';
}
