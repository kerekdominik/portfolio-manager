-- A category can have subcategories, such as Car > Fuel (#254). One level only, which the app checks.
alter table category add column parent_id bigint;
alter table category add constraint fk_category_parent foreign key (parent_id) references category;

create index ix_category_parent on category (parent_id);

-- Subcategories of different categories can have the same name. Two indexes, because a category without a parent would
-- never be the same as another one in a unique constraint with parent_id.
alter table category drop constraint uk_category_name;
create unique index uk_category_name on category (user_id, name) where parent_id is null;
create unique index uk_subcategory_name on category (user_id, parent_id, name) where parent_id is not null;
