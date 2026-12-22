create sequence dims_id start with 1000;

create table roles (
    id bigint primary key,
    name varchar(40) not null unique,
    description text not null
);

insert into roles (id, name, description) values
    (1, 'DETECTIVE', 'Детектив'),
    (2, 'ASSISTANT', 'Ассистент'),
    (3, 'INSPECTOR', 'Инспектор'),
    (4, 'AGENT', 'Агент'),
    (5, 'LAB_ANALYST', 'Лаборант'),
    (6, 'ADMIN', 'Администратор');

create table users (
    id bigint primary key,
    role_id bigint not null references roles,
    login varchar(120) unique not null check (login = lower(login)),
    password_hash varchar(255) not null,
    full_name varchar(250) not null,
    status varchar(24) not null check (status in ('ACTIVE', 'BLOCKED')),
    office_address varchar(300),
    job_title varchar(120),
    created_at timestamptz not null,
    version bigint not null
);

create table sessions (
    id uuid primary key,
    user_id bigint not null references users,
    expires_at timestamptz not null
);
create index sessions_expiry on sessions(expires_at);
create index sessions_by_user on sessions(user_id);

create table cases (
    id bigint primary key,
    number varchar(80) not null unique,
    title varchar(250) not null,
    description text not null,
    category varchar(80) not null,
    priority varchar(24) not null check (priority in ('HIGH', 'MEDIUM', 'LOW')),
    status varchar(24) not null check (status in ('NEW', 'IN_PROGRESS', 'CLOSED')),
    responsible_user_id bigint not null references users,
    created_by bigint not null references users,
    opened_at timestamptz not null,
    closed_at timestamptz,
    closed_by bigint references users,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version bigint not null,
    search_vector tsvector generated always as
        (to_tsvector('russian', title || ' ' || number || ' ' || description || ' ' || category)) stored,
    check ((closed_at is not null) = (status = 'CLOSED')),
    check ((closed_by is not null) = (status = 'CLOSED'))
);
create index cases_search on cases using gin(search_vector);
create index cases_registry on cases(status, opened_at desc, id desc);

create table case_members (
    case_id bigint not null references cases,
    user_id bigint not null references users,
    added_by bigint not null references users,
    added_at timestamptz not null,
    primary key (case_id, user_id)
);
create index case_members_by_user on case_members(user_id, case_id);

create table audit_logs (
    id bigint primary key,
    actor_id bigint references users,
    action varchar(80) not null,
    object_type varchar(40) not null,
    object_id bigint,
    occurred_at timestamptz not null,
    details jsonb not null
);
create index audit_by_date on audit_logs(occurred_at desc, id desc);
create index audit_by_object on audit_logs(object_type, object_id);

create function protect_audit_log() returns trigger language plpgsql as $$
begin
    raise exception 'Audit log is append-only';
end
$$;
create trigger audit_log_immutable before update or delete or truncate on audit_logs
    for each statement execute function protect_audit_log();

create table notifications (
    id bigint primary key,
    user_id bigint not null references users,
    type varchar(40) not null,
    object_type varchar(40) not null,
    object_id bigint not null,
    case_id bigint references cases,
    payload jsonb not null,
    created_at timestamptz not null,
    delivered_at timestamptz,
    read_at timestamptz
);
create index notifications_inbox on notifications(user_id, id desc);
create index notifications_unread on notifications(user_id, read_at);
create index notifications_pending on notifications(id) where delivered_at is null;
