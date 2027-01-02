create table if not exists ticket_journal (
  id bigint auto_increment primary key,
  ticket_id bigint not null,
  actor_id bigint not null references app_users(id),
  event_type varchar(64) not null,
  occurred_at timestamp(6) not null,
  index idx_journal_ticket_id(ticket_id, id)
);


create table if not exists ticket_requests (
  requester_id bigint not null references app_users(id),
  request_key varchar(80) not null,
  ticket_id bigint not null,
  primary key (requester_id, request_key)
);

create table if not exists incident_reviews (
  scope varchar(16) not null,
  revision varchar(64) not null,
  decision varchar(16) not null,
  finding varchar(1000) not null,
  reviewed_by bigint references app_users(id),
  reviewed_at timestamp(3),
  primary key(scope, revision)
);
create table if not exists incident_outbox (
  ticket_id bigint primary key
);

create table if not exists incident_vectors (
  ticket_id bigint primary key,
  embedding json not null,
  foreign key (ticket_id) references tickets(id)
);

create table if not exists ticket_charges (
  ticket_id bigint primary key,
  customer_id bigint not null references app_users(id),
  reason varchar(100) not null,
  amount decimal(10,2) not null,
  reference_id varchar(36) unique,
  method varchar(16),
  paid_at timestamp(3) null,
  proof mediumblob,
  constraint positive_charge check(amount > 0)
);
