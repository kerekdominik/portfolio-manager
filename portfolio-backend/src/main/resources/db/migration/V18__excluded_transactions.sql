-- The user keeps a transaction out of the figures of the cash flow (#252). The balance and the net worth still have it.
alter table bank_transaction add column excluded boolean default false not null;
