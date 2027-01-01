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

-- Registration can happen before a customer opens their first workspace.
create table if not exists registered_users (
  login varchar(24) primary key references customer_accounts(login),
  user_id bigint not null unique references app_users(id)
);

insert into registered_users(login,user_id)
select c.login,m.user_id from customer_accounts c
join workspace_members m on m.login=c.login and m.workspace_id=c.workspace_id
where not exists (select 1 from registered_users r where r.login=c.login);
