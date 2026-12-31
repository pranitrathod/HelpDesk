create table if not exists ticket_journal (
  id bigint auto_increment primary key,
  ticket_id bigint not null,
  actor_id bigint not null,
  event_type varchar(64) not null,
  occurred_at timestamp(6) not null,
  index idx_journal_ticket_id(ticket_id, id)
);


create table if not exists ticket_requests (
  requester_id bigint not null,
  request_key varchar(80) not null,
  ticket_id bigint not null,
  primary key (requester_id, request_key)
);

create table if not exists incident_reviews (
  owner_id bigint not null,
  revision varchar(64) not null,
  decision varchar(16) not null,
  finding varchar(1000) not null,
  primary key(owner_id, revision)
);
create table if not exists incident_outbox (
  ticket_id bigint primary key
);

create table if not exists incident_vectors (
  ticket_id bigint primary key,
  embedding json not null,
  foreign key (ticket_id) references tickets(id)
);

-- The public demo offers one device assessment per ticket.
create table if not exists diagnosis_payments (
  ticket_id bigint primary key,
  customer_id bigint not null,
  reference_id varchar(36) not null unique,
  amount decimal(12,2) not null,
  method varchar(16) not null,
  paid_at timestamp(3) not null,
  constraint positive_amount check (amount > 0)
);
