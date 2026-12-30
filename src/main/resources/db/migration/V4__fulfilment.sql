alter table orders add column payment_method varchar(16) not null default 'COD' check (payment_method in ('STRIPE','COD'));
alter table orders add column expires_at timestamptz;
alter table orders add column delivery_fee numeric(12,2) not null default 0;
alter table orders add column latitude double precision;
alter table orders add column longitude double precision;
create index unpaid_deadline on orders(expires_at) where order_status='AWAITING_PAYMENT';
create table checkout_request (
    user_id integer not null references _user,
    request_key uuid not null,
    address_id bigint not null,
    instructions varchar(255),
    method varchar(16) not null,
    order_id bigint not null unique references orders,
    primary key(user_id,request_key)
);
create table inventory (
    variant_id bigint primary key references food_variant,
    available integer not null default 0 check (available >= 0)
);
create table stock_movement (
    id bigint generated always as identity primary key,
    variant_id bigint not null references inventory,
    delta integer not null check (delta <> 0),
    operation varchar(32) not null,
    reference varchar(64) not null,
    occurred_at timestamptz not null default now(),
    unique (variant_id,operation,reference)
);
create index movement_reference on stock_movement(operation, reference);
create table order_history (
    id bigint generated always as identity primary key,
    order_id bigint not null references orders,
    status varchar(32) not null,
    actor varchar(64) not null,
    occurred_at timestamptz not null default now(),
    unique(order_id,status)
);
create table payment (
    order_id bigint primary key references orders,
    status varchar(24) not null,
    amount numeric(18,2) not null check (amount > 0),
    provider_id varchar(255) unique,
    client_secret text,
    updated_at timestamptz not null default now()
);
create table provider_receipt (
    event_id varchar(255) primary key,
    received_at timestamptz not null default now()
);
create table outbox (
    id bigint generated always as identity primary key,
    kind varchar(50) not null,
    subject bigint not null,
    trace_id varchar(32),
    created_at timestamptz not null default now(),
    available_at timestamptz not null default now(),
    attempts int not null default 0,
    completed_at timestamptz,
    dead boolean not null default false
);
create index pending_events on outbox(available_at,id) where completed_at is null and not dead;
create table notification (
    id bigint generated always as identity primary key,
    event_id bigint unique not null,
    user_id integer not null references _user on delete cascade,
    kind varchar(50) not null,
    order_id bigint not null references orders,
    created_at timestamptz not null default now()
);
create index notifications_by_owner on notification(user_id,id);
