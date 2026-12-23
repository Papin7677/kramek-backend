create table payment (
  id                  bigserial primary key,
  order_number        text not null references orders(number),
  provider            text not null check (provider in ('GOPAY','BANK_TRANSFER')),
  provider_payment_id text unique,
  state               text not null,
  amount_hal          bigint not null,
  gateway_url         text,
  last_checked_at     timestamptz,             -- limits how often the order page asks GoPay
  created_at          timestamptz not null default now(),
  updated_at          timestamptz not null default now()
);
create index payment_order on payment (order_number);
-- A repeated checkout request must not record the same transfer twice.
create unique index payment_one_transfer on payment (order_number) where provider = 'BANK_TRANSFER';

-- Every answer from the payment provider, kept for the day something goes wrong.
create table payment_event (
  id          bigserial primary key,
  payment_id  bigint not null references payment(id),
  state       text not null,
  raw         jsonb not null,
  received_at timestamptz not null default now()
);
create index payment_event_payment on payment_event (payment_id);
