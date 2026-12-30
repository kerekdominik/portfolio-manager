-- What the user said about a pocket row must not be overwritten by what the app works out.
alter table bank_transaction add column confirmed boolean default false not null;
