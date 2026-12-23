create table app_user (
  id            bigserial primary key,
  email         text not null unique,
  password_hash text not null,
  role          text not null check (role in ('ADMIN', 'ADMIN_READONLY'))
);
