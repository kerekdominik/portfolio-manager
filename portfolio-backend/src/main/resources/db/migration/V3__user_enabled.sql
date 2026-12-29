-- An administrator can shut an account out without deleting it.
alter table "users" add column enabled boolean not null default true;
