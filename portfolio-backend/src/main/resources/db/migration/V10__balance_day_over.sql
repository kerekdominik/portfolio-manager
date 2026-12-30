-- Whether the statement was exported after the day of the balance (#202). If not, more could be booked on that day later.
alter table confirmed_balance add column day_over boolean default false not null;
