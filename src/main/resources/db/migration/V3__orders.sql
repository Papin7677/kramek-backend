create sequence order_number_seq;

create table orders (
  id                 bigserial primary key,
  number             text not null unique,
  public_token       uuid not null unique,   -- the random value in the customer's order link
  checkout_key       uuid not null unique,   -- makes checkout safe to repeat (Idempotency-Key)
  status             text not null check (status in
                       ('PENDING_PAYMENT','PAID','PACKED','SHIPPED','DELIVERED','CANCELLED','EXPIRED')),
  email              text not null,
  phone              text not null,
  first_name         text not null,
  last_name          text not null,
  shipping_method    text not null check (shipping_method in ('PACKETA_PICKUP','PACKETA_HOME')),
  packeta_point_id   text,
  packeta_point_name text,
  street             text,
  city               text,
  zip                text,
  payment_method     text not null check (payment_method in ('CARD','BANK_TRANSFER')),
  items_gross_hal    bigint not null,
  shipping_gross_hal bigint not null,
  total_gross_hal    bigint not null,
  total_vat_hal      bigint not null,
  currency           text not null default 'CZK',
  reserved_until     timestamptz not null,
  created_at         timestamptz not null default now(),
  paid_at            timestamptz,
  version            int not null default 0,
  check (total_gross_hal = items_gross_hal + shipping_gross_hal),
  check (shipping_method <> 'PACKETA_PICKUP' or packeta_point_id is not null)
);
create index orders_status_created on orders (status, created_at desc);

create table order_line (
  id                   bigserial primary key,
  order_id             bigint not null references orders(id),
  sku_id               bigint not null references sku(id),
  sku_code             text not null,
  name                 text not null,
  unit_price_gross_hal bigint not null,
  quantity             int not null check (quantity > 0),
  vat_rate             int not null,
  line_gross_hal       bigint not null,
  line_vat_hal         bigint not null
);

create table stock_reservation (
  id          bigserial primary key,
  order_id    bigint not null references orders(id),
  sku_id      bigint not null references sku(id),
  quantity    int not null check (quantity > 0),
  expires_at  timestamptz not null,
  released_at timestamptz,
  consumed_at timestamptz
);
-- Only open reservations are indexed: they are the only ones the expiry job reads.
create index stock_reservation_open on stock_reservation (expires_at)
  where released_at is null and consumed_at is null;

create table order_status_history (
  id          bigserial primary key,
  order_id    bigint not null references orders(id),
  from_status text,
  to_status   text not null,
  reason      text,
  changed_at  timestamptz not null default now()
);
