create table if not exists support_scopes (
  scope varchar(16) primary key check (scope in ('DEMO','PRIVATE'))
);
insert into support_scopes(scope)
select 'DEMO' where not exists (select 1 from support_scopes where scope='DEMO');
insert into support_scopes(scope)
select 'PRIVATE' where not exists (select 1 from support_scopes where scope='PRIVATE');
