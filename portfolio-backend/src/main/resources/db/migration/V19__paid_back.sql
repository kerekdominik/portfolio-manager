-- The payment that received money was paid back for (#255). Undoing an import or deleting an account deletes many
-- transactions at once, so the database takes the link away with the payment.
alter table bank_transaction add column paid_back_for_id bigint;
alter table bank_transaction add constraint fk_bank_transaction_paid_back_for
    foreign key (paid_back_for_id) references bank_transaction on delete set null;

create index ix_bank_transaction_paid_back_for on bank_transaction (paid_back_for_id);

-- The user said that the money was not paid back for a payment, so none is suggested.
alter table bank_transaction add column split_declined boolean default false not null;
