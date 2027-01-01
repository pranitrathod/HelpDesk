create table if not exists customer_accounts (
  login varchar(24) primary key,
  display_name varchar(40) not null,
  password_hash varchar(120) not null,
  workspace_id varchar(36)
);

create table if not exists workspace_members (
  workspace_id varchar(36) not null,
  login varchar(64) not null,
  user_id bigint not null unique,
  primary key (workspace_id, login),
  foreign key (user_id) references app_users(id)
);
