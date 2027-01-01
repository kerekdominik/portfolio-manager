-- The user said that a holding was paid from a bank account that is not in the app (#210).
-- Its sales keep that, like the purchase price, because the holding is gone once all of it is sold.
alter table portfolio_asset add column paid_from_outside boolean default false not null;
alter table manual_sale add column paid_from_outside boolean default false not null;
