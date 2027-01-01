import { CommonModule } from '@angular/common';
import { Component, Input, Output, EventEmitter, OnChanges } from '@angular/core';
import { Charge, Status, Ticket } from './models';
import { icons } from './icons';
import { isActive, label, paymentLabel, statuses } from './ticket-display';

@Component({
  selector: 'app-overview',
  imports: [CommonModule],
  templateUrl: './overview.component.html',
})
export class OverviewComponent implements OnChanges {
  @Input({ required: true }) tickets!: Ticket[];
  @Input({ required: true }) charges!: Charge[];
  @Input({ required: true }) isStaff!: boolean;
  @Output() openTicket = new EventEmitter<Ticket>();
  @Output() showTickets = new EventEmitter<void>();
  readonly label = label;
  readonly paymentLabel = paymentLabel;
  readonly statuses = statuses;
  readonly icons = icons;
  counts!: Record<Status, number>;
  recentActive: Ticket[] = [];
  nextDue?: Ticket;

  ngOnChanges() {
    this.counts = { OPEN: 0, IN_PROGRESS: 0, WAITING_FOR_USER: 0, RESOLVED: 0, CLOSED: 0 };
    for (const ticket of this.tickets) this.counts[ticket.status]++;
    this.recentActive = this.tickets
      .filter(isActive)
      .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt) || b.id - a.id);
    this.nextDue = [...this.recentActive].sort(
      (a, b) => Date.parse(a.slaDueAt) - Date.parse(b.slaDueAt) || a.id - b.id,
    )[0];
  }

  get active() {
    return this.recentActive.length;
  }
  get resolved() {
    return this.tickets.length - this.active;
  }
  get overdue() {
    return this.recentActive.filter((ticket) => Date.parse(ticket.slaDueAt) < Date.now()).length;
  }
}
