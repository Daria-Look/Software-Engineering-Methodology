create table persons (
    id bigint primary key,
    full_name varchar(250) not null,
    alias varchar(120),
    contacts text,
    description text,
    version bigint not null
);

create table case_persons (
    case_id bigint not null references cases,
    person_id bigint not null references persons,
    role_in_case varchar(40) not null,
    primary key (case_id, person_id)
);

create table incident_scenes (
    id bigint primary key,
    case_id bigint not null references cases,
    address text not null,
    latitude numeric(9,6),
    longitude numeric(9,6),
    observed_at timestamptz,
    description text not null,
    version bigint not null,
    check ((latitude is null) = (longitude is null)),
    check (latitude between -90 and 90 and longitude between -180 and 180)
);
create index scenes_by_case on incident_scenes(case_id);

create table interviews (
    id bigint primary key,
    case_id bigint not null,
    person_id bigint not null,
    interviewer_id bigint not null references users,
    interviewed_at timestamptz not null,
    transcript text not null,
    credibility numeric(5,4) check (credibility between 0 and 1),
    version bigint not null,
    foreign key (case_id, person_id) references case_persons
);
create index interviews_by_case on interviews(case_id, interviewed_at desc);

create table evidence (
    id bigint primary key,
    case_id bigint not null references cases,
    created_by bigint not null references users,
    inventory_number varchar(80) not null unique,
    title varchar(250) not null,
    type varchar(32) not null check (type in ('MATERIAL','DIGITAL','BIOLOGICAL','CHEMICAL','DOCUMENT','TESTIMONY')),
    description text not null,
    importance varchar(24) not null check (importance in ('HIGH', 'MEDIUM', 'LOW')),
    status varchar(32) not null check (status in ('REGISTERED','UNDER_EXAMINATION','EXAMINED')),
    found_at timestamptz not null,
    location text not null,
    latitude numeric(9,6),
    longitude numeric(9,6),
    client_request_id varchar(64),
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version bigint not null,
    search_vector tsvector generated always as
        (to_tsvector('russian', title || ' ' || inventory_number || ' ' || description || ' ' || location)) stored,
    check ((latitude is null) = (longitude is null)),
    check (latitude between -90 and 90 and longitude between -180 and 180),
    unique (created_by, client_request_id),
    unique (case_id, id)
);
create index evidence_search on evidence using gin(search_vector);
create index evidence_discovery on evidence(case_id, found_at desc);
create index evidence_by_agent on evidence(created_by, case_id);

create table evidence_versions (
    id bigint primary key,
    evidence_id bigint not null references evidence,
    revision bigint not null check (revision > 0),
    description text not null,
    changed_by bigint not null references users,
    changed_at timestamptz not null,
    unique (evidence_id, revision)
);

create table tasks (
    id bigint primary key,
    case_id bigint not null references cases,
    number varchar(80) not null unique,
    assignee_id bigint references users,
    assignee_role varchar(24) check (assignee_role = 'LAB_ANALYST'),
    created_by bigint not null references users,
    title varchar(250) not null,
    description text not null,
    priority varchar(24) not null check (priority in ('HIGH', 'MEDIUM', 'LOW')),
    deadline timestamptz not null,
    status varchar(32) not null check (status in ('CREATED','ASSIGNED','IN_PROGRESS','COMPLETED','CHECKING',
                                                 'REWORK','ACCEPTED','OVERDUE','NOT_COMPLETED','CANCELLED')),
    review_required boolean not null,
    result_text text,
    submitted_at timestamptz,
    failure_reason text,
    review_comment text,
    reviewed_by bigint references users,
    latitude numeric(9,6),
    longitude numeric(9,6),
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version bigint not null,
    check (num_nonnulls(assignee_id, assignee_role) = 1),
    check (status <> 'NOT_COMPLETED' or nullif(btrim(failure_reason), '') is not null),
    check ((latitude is null) = (longitude is null)),
    check (latitude between -90 and 90 and longitude between -180 and 180),
    unique (case_id, id)
);
create index tasks_by_assignee on tasks(assignee_id, deadline);
create index tasks_by_deadline on tasks(status, deadline);
create index tasks_by_case on tasks(case_id, deadline);

create table lab_requests (
    id bigint primary key,
    case_id bigint not null references cases,
    evidence_id bigint not null,
    task_id bigint not null unique,
    initiated_by bigint not null references users,
    number varchar(80) not null unique,
    analysis_type varchar(80) not null,
    questions text not null,
    status varchar(32) not null check (status in ('CREATED', 'IN_PROGRESS', 'COMPLETED')),
    created_at timestamptz not null,
    version bigint not null,
    foreign key (case_id, evidence_id) references evidence(case_id, id),
    foreign key (case_id, task_id) references tasks(case_id, id)
);
create unique index lab_active_request on lab_requests(evidence_id) where status <> 'COMPLETED';
create index lab_requests_by_case on lab_requests(case_id, evidence_id);

create table lab_results (
    id bigint primary key,
    lab_request_id bigint not null unique references lab_requests,
    analyst_id bigint not null references users,
    conclusion text not null,
    result_text text not null,
    completed_at timestamptz not null
);
