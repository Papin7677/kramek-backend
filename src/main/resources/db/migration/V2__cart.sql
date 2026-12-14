create table cart (
  id         uuid primary key,
  created_at timestamptz not null default now(),
  updated_at timestamptz not null default now()
);

create table cart_line (
  cart_id  uuid not null references cart(id) on delete cascade,
  sku_id   bigint not null references sku(id),
  quantity int not null check (quantity between 1 and 99),
  primary key (cart_id, sku_id)
);
