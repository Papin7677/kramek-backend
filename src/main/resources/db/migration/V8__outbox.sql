-- In the public demo, emails are stored here instead of being sent.
create table outbox_email (
  id         bigserial primary key,
  recipient  text not null,
  subject    text not null,
  html       text not null,
  created_at timestamptz not null default now()
);
