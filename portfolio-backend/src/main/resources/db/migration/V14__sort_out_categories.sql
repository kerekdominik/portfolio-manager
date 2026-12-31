-- Money sent to a partner and money received from them are remembered separately (#229). What was remembered for both counts for each.
update category_rule set remembered_by = 'PARTNER_SENT' where remembered_by = 'PARTNER';
insert into category_rule (user_id, remembered_by, remembered_value, category_id, invested_in)
    select user_id, 'PARTNER_RECEIVED', remembered_value, category_id, invested_in from category_rule where remembered_by = 'PARTNER_SENT';

-- Without a category the user decides each time.
alter table category_rule alter column category_id drop not null;
