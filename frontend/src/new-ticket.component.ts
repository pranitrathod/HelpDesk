import { CommonModule } from '@angular/common';
import { Component, EventEmitter, Input, Output, inject } from '@angular/core';
import { FormsModule } from '@angular/forms';
import { HelpDeskApi, requestError } from './helpdesk-api.service';
import { Draft, Ticket, TicketInput } from './models';

export interface TicketForm extends TicketInput {
  pending?: { payload: string; key: string };
}

@Component({
  selector: 'app-new-ticket',
  imports: [CommonModule, FormsModule],
  templateUrl: './new-ticket.component.html',
})
export class NewTicketComponent {
  @Input({ required: true }) form!: TicketForm;
  @Output() created = new EventEmitter<Ticket>();
  private readonly api = inject(HelpDeskApi);
  private draftVersion = 0;
  draft?: Draft;
  original?: string;
  drafting = false;
  busy = false;
  error = '';

  clearDraft() {
    this.draftVersion++;
    this.draft = undefined;
    this.original = undefined;
    this.drafting = false;
  }

  async suggest() {
    const version = ++this.draftVersion;
    this.drafting = true;
    this.error = '';
    try {
      const draft = await this.api.suggest(this.form.description);
      if (version === this.draftVersion) this.draft = draft;
    } catch {
      if (version === this.draftVersion)
        this.error = 'Suggestions unavailable. You can still submit your description.';
    } finally {
      if (version === this.draftVersion) this.drafting = false;
    }
  }

  applyDraft() {
    if (!this.draft || this.draft.suggestion.length > 4000) return;
    this.original = this.form.description;
    this.form.description = this.draft.suggestion;
    this.draft = undefined;
  }

  async create() {
    const input = { title: this.form.title.trim(), description: this.form.description.trim() };
    if (this.busy || !input.title || !input.description) return;
    this.busy = true;
    this.error = '';
    // Keep the same key when retrying a submission after a network failure.
    const payload = JSON.stringify(input);
    if (this.form.pending?.payload !== payload)
      this.form.pending = { payload, key: crypto.randomUUID() };
    try {
      const ticket = await this.api.create(input, this.form.pending.key);
      this.created.emit(ticket);
    } catch (error) {
      this.error = requestError(error);
    } finally {
      this.busy = false;
    }
  }
}
