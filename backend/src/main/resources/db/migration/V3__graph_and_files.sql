create table relationship_graphs (
    id bigint primary key,
    case_id bigint not null unique references cases,
    updated_at timestamptz not null,
    version bigint not null
);

create table relationships (
    id bigint primary key,
    graph_id bigint not null references relationship_graphs,
    source_type varchar(40) not null,
    source_id bigint not null,
    target_type varchar(40) not null,
    target_id bigint not null,
    relationship_type varchar(80) not null,
    confidence numeric(5,4) not null check (confidence between 0 and 1),
    importance varchar(24) not null check (importance in ('HIGH', 'MEDIUM', 'LOW')),
    created_by bigint not null references users,
    created_at timestamptz not null,
    version bigint not null,
    check (source_type <> target_type or source_id <> target_id)
);
create unique index relationship_identity on relationships
    (graph_id, source_type, source_id, target_type, target_id, lower(relationship_type));
create index relationship_target on relationships(graph_id, target_type, target_id);

create table hypotheses (
    id bigint primary key,
    case_id bigint not null references cases,
    title varchar(250) not null,
    description text not null,
    confidence_level numeric(5,4) not null check (confidence_level between 0 and 1),
    status varchar(32) not null check (status in ('DRAFT', 'ACTIVE', 'CONFIRMED', 'REJECTED')),
    created_by bigint not null references users,
    created_at timestamptz not null,
    version bigint not null,
    search_vector tsvector generated always as (to_tsvector('russian', title || ' ' || description)) stored
);
create index hypotheses_by_case on hypotheses(case_id, created_at desc);
create index hypotheses_search on hypotheses using gin(search_vector);

create table hypothesis_relationships (
    hypothesis_id bigint not null references hypotheses,
    relationship_id bigint not null references relationships,
    fact_role varchar(16) not null check (fact_role in ('SUPPORTS','REFUTES')),
    primary key (hypothesis_id, relationship_id)
);

create table reports (
    id bigint primary key,
    case_id bigint not null references cases,
    author_id bigint not null references users,
    approved_by bigint references users,
    number varchar(80) not null unique,
    title varchar(250) not null,
    status varchar(32) not null check (status in ('DRAFT','APPROVED')),
    generated_at timestamptz not null,
    approved_at timestamptz,
    file_hash varchar(128),
    includes_hypotheses boolean not null,
    version bigint not null,
    check (status <> 'APPROVED' or num_nonnulls(approved_by, approved_at, file_hash) = 3)
);
create index reports_by_case on reports(case_id, generated_at desc);

create table attachments (
    id bigint primary key,
    evidence_id bigint references evidence,
    task_id bigint references tasks,
    lab_result_id bigint references lab_results,
    report_id bigint unique references reports,
    file_name varchar(255) not null,
    file_type varchar(120) not null,
    file_size bigint not null check (file_size > 0 and file_size <= 52428800),
    storage_path text not null unique,
    sha256 varchar(64) not null,
    uploaded_by bigint not null references users,
    uploaded_at timestamptz not null,
    check (num_nonnulls(evidence_id, task_id, lab_result_id, report_id) = 1)
);
create index attachments_by_evidence on attachments(evidence_id);
create index attachments_by_task on attachments(task_id);
create index attachments_by_result on attachments(lab_result_id);
