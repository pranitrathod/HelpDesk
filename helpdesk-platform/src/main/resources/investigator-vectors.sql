create extension if not exists vector;
create table if not exists incident_vectors (
  ticket_id bigint primary key references tickets(id),
  embedding vector(1536) not null
);
