create table account (
    id uuid primary key,
    email varchar(254) not null unique,
    password_hash varchar(100) not null,
    display_name varchar(80) not null,
    authority varchar(8) not null check (authority in ('USER','ADMIN')),
    status varchar(8) not null check (status in ('ACTIVE','DISABLED')),
    created_at timestamp with time zone default current_timestamp not null,
    updated_at timestamp with time zone default current_timestamp not null,
    last_login timestamp with time zone
);
create index account_admin on account(authority,status);
create table admin_guard (id int primary key);
insert into admin_guard values (1);
create table login_session (
    id uuid primary key,
    account_id uuid not null references account(id),
    expires_at timestamp with time zone not null,
    revoked boolean default false not null
);
create index session_owner on login_session(account_id,revoked);
create index session_expiry on login_session(expires_at);
create table refresh_token (
    digest varchar(64) primary key,
    session_id uuid not null references login_session(id) on delete cascade,
    consumed boolean default false not null
);
