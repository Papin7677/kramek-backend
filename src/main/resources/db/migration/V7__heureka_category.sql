-- Exact paths from Heureka's category list. A product may need a finer one than its category.
alter table category add column heureka_category text;
alter table product  add column heureka_category text;
