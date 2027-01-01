import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, OnInit, Output, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HelpDeskApi, requestError } from './helpdesk-api.service';
import { Charge, Incident, InvestigationBoard, ReviewDecision, Ticket } from './models';
import { paymentLabel } from './ticket-display';

@Component({
  selector: 'app-investigations',
  imports: [CommonModule, FormsModule],
  templateUrl: './investigations.component.html',
  styleUrl: './investigations.component.css',
})
export class InvestigationsComponent implements OnInit {
  @Input({ required: true }) charges!: Charge[];
  @Output() openTicket = new EventEmitter<Ticket>();
  @Output() resolved = new EventEmitter<void>();
  private readonly api = inject(HelpDeskApi);
  readonly paymentLabel = paymentLabel;
  readonly decisionLabels: Record<Incident['decision'], string> = {
    PROPOSED: 'Needs review',
    ACCEPTED: 'Accepted',
    REJECTED: 'Rejected',
  };
  board?: InvestigationBoard;
  findings: Record<string, string> = {};
  resolutions: Record<string, string | undefined> = {};
  excluded: Record<number, boolean> = {};
  loading = false;
  saving = false;
  notice = '';
  error = '';

  ngOnInit(): void {
    void this.refresh();
  }

  async refresh(): Promise<void> {
    if (this.loading) return;
    this.loading = true;
    this.error = '';
    this.notice = '';
    try {
      this.board = await this.api.investigations();
      for (const incident of this.board.incidents) {
        this.findings[incident.revision] ??= incident.finding;
      }
    } catch (error) {
      this.error = requestError(error);
    } finally {
      this.loading = false;
    }
  }

  sourceLabels(sources: string[]): string {
    return sources
      .map((source) => source.replace(/^T-/, 'Ticket #').replace(/^KB-/, 'FAQ #'))
      .join(' · ');
  }

  included(incident: Incident): number[] {
    return incident.reports
      .filter((ticket) => !this.excluded[ticket.id])
      .map((ticket) => ticket.id);
  }

  async review(incident: Incident, decision: ReviewDecision): Promise<void> {
    const { revision } = incident;
    await this.save(async () => {
      await this.api.review(revision, decision, this.findings[revision] ?? '');
      delete this.findings[revision];
    }, 'Review saved.');
  }

  async resolveGroup(incident: Incident): Promise<void> {
    const { revision } = incident;
    const ticketIds = this.included(incident);
    const message = this.resolutions[revision]?.trim();
    if (!message || ticketIds.length < 2) return;
    await this.save(async () => {
      await this.api.resolve(revision, ticketIds, message);
      delete this.resolutions[revision];
      this.resolved.emit();
    }, ticketIds.length + ' tickets resolved. Each customer received the shared reply.');
  }

  private async save(action: () => Promise<void>, confirmation: string) {
    if (this.loading || this.saving) return;
    this.saving = true;
    this.error = this.notice = '';
    try {
      await action();
      await this.refresh();
      if (!this.error) this.notice = confirmation;
    } catch (error) {
      this.error = requestError(error);
    } finally {
      this.saving = false;
    }
  }
}
