-- Money paid into a joint account that the user said was theirs (#208). A pair says the same without it.
alter table bank_transaction add column paid_by_user boolean default false not null;
