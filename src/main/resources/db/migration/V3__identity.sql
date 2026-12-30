create table login_session (
    id uuid primary key,
    user_id integer not null references _user on delete cascade,
    expires_at timestamptz not null,
    revoked_at timestamptz
);
create index active_sessions on login_session(user_id) where revoked_at is null;
create table refresh_grant (
    digest varchar(64) primary key,
    session_id uuid not null references login_session on delete cascade,
    consumed_at timestamptz
);
create index session_grants on refresh_grant(session_id);
alter table _user add column verified boolean not null default true;
alter table _user add column suspended boolean not null default false;
create table account_challenge (
    user_id integer not null references _user on delete cascade,
    purpose varchar(20) not null,
    digest varchar(64) unique not null,
    expires_at timestamptz not null,
    primary key (user_id,purpose)
);
create table audit_entry (
    id bigint generated always as identity primary key,
    actor varchar(64) not null,
    action varchar(80) not null,
    subject varchar(128) not null,
    occurred_at timestamptz not null default now()
);
create index audit_subject on audit_entry(subject,id);
