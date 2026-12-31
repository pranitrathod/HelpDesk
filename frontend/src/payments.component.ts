import { CommonModule } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, Input, OnInit, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { Catalog, Ticket } from './models';

type Method = 'UPI' | 'CARD' | 'DECLINED_CARD';

interface Receipt {
  ticketId: number;
  reference: string;
  method: Method;
  amount: number;
  paidAt: string;
}

@Component({
  selector: 'app-payments',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './payments.component.html',
  styleUrl: './payments.component.css',
})
export class PaymentsComponent implements OnInit {
  @Input({ required: true }) tickets!: Ticket[];
  @Input({ required: true }) service?: Catalog;
  @Input({ required: true }) csrf!: string;
  private readonly http = inject(HttpClient);
  private readonly endpoint = '/api/demo/payments';
  readonly methods = [
    { code: 'UPI', label: 'UPI', detail: 'customer@test' },
    { code: 'CARD', label: 'Visa', detail: 'Test card •••• 4242' },
    { code: 'DECLINED_CARD', label: 'Test decline', detail: 'Card •••• 0002' },
  ];
  receipts: Receipt[] = [];
  receipt?: Receipt;
  ticket?: Ticket;
  method: Method = 'UPI';
  step: 'loading' | 'error' | 'choose' | 'confirm' | 'receipt' = 'loading';
  processing = false;
  error = '';

  get eligible(): Ticket[] {
    return this.tickets.filter(
      (ticket) =>
        !['CLOSED', 'RESOLVED'].includes(ticket.status) &&
        !this.receipts.some((receipt) => receipt.ticketId === ticket.id),
    );
  }

  async ngOnInit() {
    await this.load();
  }

  async load() {
    this.step = 'loading';
    try {
      this.receipts = await firstValueFrom(this.http.get<Receipt[]>(this.endpoint));
      this.reset();
    } catch {
      this.step = 'error';
    }
  }

  reset() {
    this.ticket = undefined;
    this.method = 'UPI';
    this.step = 'choose';
    this.error = '';
  }

  showReceipt(receipt: Receipt) {
    this.receipt = receipt;
    this.step = 'receipt';
    this.error = '';
  }

  async confirm() {
    if (this.processing || !this.ticket || !this.service || this.step !== 'confirm') return;
    this.processing = true;
    this.error = '';
    try {
      const checkout = {
        ticketId: this.ticket.id,
        method: this.method,
        quotedPrice: this.service.basePrice,
      };
      const receipt = await firstValueFrom(
        this.http.post<Receipt>(this.endpoint, checkout, {
          headers: { 'X-CSRF-TOKEN': this.csrf },
        }),
      );
      this.receipts = [receipt, ...this.receipts.filter((r) => r.ticketId !== receipt.ticketId)];
      this.showReceipt(receipt);
    } catch (error) {
      const status = error instanceof HttpErrorResponse ? error.status : 0;
      this.error =
        status === 402
          ? 'Card declined. Choose another test method.'
          : status === 409
            ? 'The ticket or price changed. Reload the workspace to review it.'
            : 'Payment unconfirmed. Check your receipts or retry this ticket.';
      this.step = 'choose';
    } finally {
      this.processing = false;
    }
  }

  print() {
    window.print();
  }
}
