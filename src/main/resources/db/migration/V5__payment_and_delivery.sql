alter table payment add column refund_id varchar(255) unique;
create index payment_recheck on payment(updated_at) where status in ('PENDING','REFUND_PENDING');
insert into user_role(role, description,created_at,updated_at,created_by,updated_by)
values ('ROLE_DELIVERY_AGENT','Delivery agent',now(),now(),'system','system');
create table agent (
    user_id integer primary key references _user,
    available boolean not null default false,
    last_assigned timestamptz
);
create table delivery (
    order_id bigint primary key references orders,
    agent_id integer not null references agent,
    assigned_at timestamptz not null default now(),
    picked_up_at timestamptz,
    completed_at timestamptz,
    confirmation uuid not null,
    latitude double precision, longitude double precision, located_at timestamptz
);
create unique index single_active_delivery on delivery(agent_id) where completed_at is null;
create index ready_queue on orders(id) where order_status='READY';
