-- The short name of the partner of a transfer, never the full name of a person (#231). See docs/adr/0002-short-names-of-partners.md.
alter table bank_transaction add column partner_name varchar(100);
