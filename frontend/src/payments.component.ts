import { CommonModule } from '@angular/common';
import { HttpClient, HttpErrorResponse } from '@angular/common/http';
import { Component, Input, Output, EventEmitter, inject, OnInit } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { firstValueFrom } from 'rxjs';
import { Charge, Ticket } from './models';

@Component({
  selector: 'app-payments',
  standalone: true,
  imports: [CommonModule, FormsModule],
  templateUrl: './payments.component.html',
  styleUrl: './payments.component.css',
})
export class PaymentsComponent implements OnInit {
  @Input({ required: true }) tickets!: Ticket[];
  @Input({ required: true }) charges!: Charge[];
  @Input() initialId?: number;
  @Input({ required: true }) csrf!: string;
  @Output() paid = new EventEmitter<Charge>();
  private readonly http = inject(HttpClient);
  charge?: Charge;
  receipt?: Charge;
  method: 'UPI' | 'CARD' = 'UPI';
  upi = '';
  holder = '';
  card = '';
  expiry = '';
  cvv = '';
  masked = '';
  decline = false;
  confirming = false;
  processing = false;
  error = '';

  ngOnInit() {
    this.charge = this.pending.find((c) => c.ticketId === this.initialId) ?? this.pending[0];
  }

  get pending() {
    return this.charges.filter(
      (c) =>
        !c.paidAt &&
        this.tickets.some((t) => t.id === c.ticketId && !['RESOLVED', 'CLOSED'].includes(t.status)),
    );
  }
  get history() {
    return this.charges
      .filter((c) => c.paidAt)
      .sort((a, b) => Date.parse(b.paidAt!) - Date.parse(a.paidAt!));
  }
  title(id: number) {
    return this.tickets.find((t) => t.id === id)?.title;
  }
  clearFields() {
    this.upi = this.holder = this.card = this.expiry = this.cvv = this.error = '';
    this.confirming = false;
  }
  review() {
    if (!this.charge) return;
    this.decline = false;
    if (this.method === 'UPI') {
      const id = this.upi.trim();
      if (!/^[a-z0-9][a-z0-9._-]{1,48}@test$/i.test(id)) {
        this.error = 'Use a fictional UPI ID ending in @test, such as asha@test.';
        return;
      }
      this.masked = id[0] + '•••@test';
      this.decline = id.toLowerCase() === 'decline@test';
    } else {
      const number = this.card.replace(/\s/g, '');
      if (!['4242424242424242', '4000000000000002'].includes(number)) {
        this.error = 'Only the two sandbox card numbers shown below are accepted.';
        return;
      }
      const [month, year] = this.expiry.split('/').map(Number);
      if (
        !/^(0[1-9]|1[0-2])\/\d{2}$/.test(this.expiry) ||
        new Date(2000 + year, month, 1) <= new Date()
      ) {
        this.error = 'Enter a future expiry in MM/YY format.';
        return;
      }
      if (!/^[A-Za-z][A-Za-z .'-]{1,49}$/.test(this.holder.trim()) || !/^\d{3}$/.test(this.cvv)) {
        this.error = 'Enter a test cardholder name and a three-digit test CVV.';
        return;
      }
      this.masked = 'Card •••• ' + number.slice(-4);
      this.decline = number.endsWith('0002');
    }
    // Discard the input before confirmation. Only the simulated outcome reaches the server.
    this.clearFields();
    this.confirming = true;
  }
  async confirm() {
    if (this.processing || !this.confirming || !this.charge) return;
    this.processing = true;
    try {
      const checkout = {
        ticketId: this.charge.ticketId,
        quotedPrice: this.charge.amount,
        method: this.decline ? 'DECLINED_CARD' : this.method,
      };
      this.receipt = await firstValueFrom(
        this.http.post<Charge>('/api/demo/payments', checkout, {
          headers: { 'X-CSRF-TOKEN': this.csrf },
        }),
      );
      this.paid.emit(this.receipt);
      this.charge = this.pending.find((c) => c.ticketId !== this.receipt?.ticketId);
    } catch (error) {
      const status = error instanceof HttpErrorResponse ? error.status : 0;
      this.error =
        status === 402
          ? 'Payment declined. Try another test method.'
          : status === 409
            ? 'The request changed. Refresh and review the ticket.'
            : 'Payment unconfirmed. Reload to check the receipt before retrying.';
    } finally {
      this.processing = false;
      this.confirming = false;
    }
  }
}
