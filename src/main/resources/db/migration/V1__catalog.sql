create table category (
  id        bigserial primary key,
  slug      text not null unique,
  name      text not null,
  parent_id bigint references category(id)
);

create table product (
  id          bigserial primary key,
  slug        text not null unique,
  name        text not null,
  description text not null default '',
  image_url   text not null default '',
  category_id bigint not null references category(id),
  vat_rate    int not null check (vat_rate in (12, 21)),
  featured    boolean not null default false,  -- the storefront's featured coffee
  active      boolean not null default true,
  created_at  timestamptz not null default now()
);

-- Label/value facts shown on the product page (origin, taste, roast...).
create table product_detail (
  product_id bigint not null references product(id),
  position   int not null,
  label      text not null,
  value      text not null,
  primary key (product_id, position)
);

create table sku (
  id              bigserial primary key,
  product_id      bigint not null references product(id),
  code            text not null unique,
  name            text not null,
  ean             text,
  price_gross_hal bigint not null check (price_gross_hal > 0),
  net_grams       int check (net_grams > 0),     -- net contents, for the price per 100 g
  weight_grams    int not null check (weight_grams > 0),
  stock_on_hand   int not null check (stock_on_hand >= 0),
  stock_reserved  int not null default 0 check (stock_reserved >= 0),
  check (stock_reserved <= stock_on_hand)
);
create index sku_product on sku (product_id);
