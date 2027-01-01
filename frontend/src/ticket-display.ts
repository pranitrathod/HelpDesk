import { Charge, Status, Ticket } from './models';

export const statuses: Status[] = ['OPEN', 'IN_PROGRESS', 'WAITING_FOR_USER', 'RESOLVED', 'CLOSED'];

export function isActive(ticket: Ticket) {
  return ticket.status !== 'CLOSED' && ticket.status !== 'RESOLVED';
}

export function paymentLabel(ticket: Ticket, charges: Charge[]): string {
  const charge = charges.find((item) => item.ticketId === ticket.id);
  if (!charge) return 'No payment required';
  if (charge.paidAt) return 'Paid';
  return isActive(ticket) ? 'Payment due' : 'Unpaid · inactive';
}

export function label(value: string) {
  return value
    .replace(/_/g, ' ')
    .toLowerCase()
    .replace(/^./, (char) => char.toUpperCase());
}
