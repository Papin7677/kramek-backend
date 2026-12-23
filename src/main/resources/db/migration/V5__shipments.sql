create table shipment (
  id                bigserial primary key,
  order_number      text not null unique references orders(number),
  packeta_packet_id text unique,
  barcode           text,
  status            text not null,
  created_at        timestamptz not null default now()
);

-- The carrier needs a parcel weight, so each line keeps the weight it was sold with.
alter table order_line add column weight_grams int;
update order_line l set weight_grams = s.weight_grams from sku s where s.id = l.sku_id;
alter table order_line alter column weight_grams set not null;
