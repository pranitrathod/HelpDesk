-- Enforce ownership on dependent records, including legacy tables.
create unique index if not exists uq_ticket_customer on tickets(id, requester_id);
create unique index if not exists uq_comment_ticket on ticket_comments(id, ticket_id);
create unique index if not exists uq_username_case on app_users(lower(username));
create unique index if not exists uq_email_case on app_users(lower(email));
create index if not exists idx_ticket_requester on tickets(requester_id,created_at desc) where duplicate_of_id is null;
create index if not exists idx_comments_ticket on ticket_comments(ticket_id);
create index if not exists idx_charge_customer on ticket_charges(customer_id);
alter table tickets drop constraint if exists fk_duplicate_ticket;
alter table tickets add constraint fk_duplicate_ticket foreign key(duplicate_of_id) references tickets(id);
alter table tickets drop constraint if exists ck_duplicate_not_self;
alter table tickets add constraint ck_duplicate_not_self check (duplicate_of_id is null or duplicate_of_id<>id);
alter table ticket_charges drop constraint if exists fk_charge_ticket_owner;
alter table ticket_charges add constraint fk_charge_ticket_owner foreign key(ticket_id,customer_id) references tickets(id,requester_id);
alter table ticket_charges drop constraint if exists ck_charge_payment_state;
alter table ticket_charges add constraint ck_charge_payment_state check ((paid_at is null and reference_id is null and method is null) or (paid_at is not null and reference_id is not null and method is not null and method in ('UPI','CARD')));
alter table ticket_requests drop constraint if exists fk_request_ticket_owner;
alter table ticket_requests add constraint fk_request_ticket_owner foreign key(ticket_id,requester_id) references tickets(id,requester_id);
alter table ticket_journal drop constraint if exists fk_journal_actor;
alter table ticket_journal add constraint fk_journal_actor foreign key(actor_id) references app_users(id);
alter table ticket_comments drop constraint if exists fk_parent_same_ticket;
alter table ticket_comments add constraint fk_parent_same_ticket foreign key(parent_comment_id,ticket_id) references ticket_comments(id,ticket_id);
alter table audit_logs drop constraint if exists fk_audit_ticket;
alter table audit_logs add constraint fk_audit_ticket foreign key(ticket_id) references tickets(id);
alter table audit_logs drop constraint if exists fk_audit_actor;
alter table audit_logs add constraint fk_audit_actor foreign key(actor_id) references app_users(id);
alter table customer_feedback drop constraint if exists fk_feedback_ticket_owner;
alter table customer_feedback add constraint fk_feedback_ticket_owner foreign key(ticket_id,customer_id) references tickets(id,requester_id);
alter table customer_feedback drop constraint if exists ck_feedback_rating;
alter table customer_feedback add constraint ck_feedback_rating check (rating between 1 and 5);
alter table ticket_payments drop constraint if exists ck_ticket_payment_amount;
alter table ticket_payments add constraint ck_ticket_payment_amount check (amount > 0);
alter table payment_transactions drop constraint if exists ck_transaction_amount;
alter table payment_transactions add constraint ck_transaction_amount check (amount > 0);
alter table incident_reviews drop constraint if exists fk_review_scope;
alter table incident_reviews add constraint fk_review_scope foreign key(scope) references support_scopes(scope);
alter table incident_reviews drop constraint if exists fk_review_actor;
alter table incident_reviews add constraint fk_review_actor foreign key(reviewed_by) references app_users(id);
alter table incident_reviews drop constraint if exists ck_review_decision;
alter table incident_reviews add constraint ck_review_decision check (decision in ('ACCEPTED','REJECTED'));
alter table app_users drop constraint if exists ck_account_identifiers;
alter table app_users add constraint ck_account_identifiers check (
  length(trim(username)) > 0 and username=lower(username)
  and (email is null or (email=lower(email) and position('@' in email)>1))
  and (not demo or email is not null)
);
