\set ON_ERROR_STOP on
\set QUIET on
\pset pager off
select current_database() like '%\_test' as is_test, 'dims_integrity_' || pg_backend_pid() as sandbox \gset
\if :is_test
\else
    do $$ begin raise exception 'Use a disposable database with a name ending in _test'; end $$;
\endif

begin;
create schema :"sandbox";
set local search_path to :"sandbox";
set local time zone 'UTC';
set local client_min_messages = warning;
\ir ../../backend/src/main/resources/db/migration/V1__accounts_and_cases.sql
\ir ../../backend/src/main/resources/db/migration/V2__investigation_materials.sql
\ir ../../backend/src/main/resources/db/migration/V3__graph_and_files.sql
\ir ../../backend/src/main/resources/db/migration/V4__access_revision.sql
\ir ../../backend/src/main/resources/db/migration/V5__graph_nodes.sql
\ir ../../backend/src/main/resources/db/migration/V6__investigation_results.sql
\ir ../../backend/src/main/resources/db/migration/V7__detective_assessment.sql
\ir ../../backend/src/main/resources/db/migration/V8__investigation_search.sql
\ir ../../backend/src/main/resources/db/migration/V9__material_captions.sql
\d :sandbox.*
\ir fixtures.sql

-- Use only the sandbox. Never interpolate a supplied table or schema name.
do $$
begin
    if exists (select 1 from pg_class where relnamespace = current_schema::regnamespace
               and relkind = 'r' and oid not in (select relation from examples)) then
        raise exception 'A table is missing from fixtures.sql';
    end if;
end $$;

create function pg_temp.insert_sql(tab regclass, fields jsonb) returns text language sql as $$
    select format('insert into %s (%s) select %s from jsonb_populate_record(null::%s, %L)',
                  tab, cols, cols, tab, fields)
    from (select string_agg(quote_ident(key), ', ' order by key) as cols from jsonb_object_keys(fields) key) names
$$;

create procedure pg_temp.verify_row(tab regclass, sample jsonb, patch jsonb default null) language plpgsql as $$
declare
    expected jsonb;
    actual jsonb;
    assignments text;
begin
    if patch is null then
        execute pg_temp.insert_sql(tab, sample);
    else
        select string_agg(format('%I = %L', key, value), ', ') into assignments from jsonb_each_text(patch);
        execute format('update %s set %s%s', tab, assignments,
            case when tab = 'roles'::regclass then ' where id = -1' else '' end);
        sample := sample || patch;
    end if;
    execute format('select to_jsonb(t) - ''search_vector'' from jsonb_populate_record(null::%s, $1) t', tab)
        into expected using sample;
    execute format('select to_jsonb(t) - ''search_vector'' from %s t where to_jsonb(t) @> $1', tab)
        into strict actual using expected;
    if actual is distinct from expected then
        raise exception 'Unexpected contents of %: %, wanted %', tab, actual, expected;
    end if;
end $$;

create temporary table plan (
    step serial,
    relation regclass not null,
    kind text not null,
    statement text not null,
    state text,
    rule_name name,
    setup text,
    persist boolean not null default false
);

-- Check invalid input before the first valid row so UNIQUE cannot mask a bad FK.
do $$
declare
    e examples;
    fk record;
    invalid jsonb;
    other_owners jsonb := '{"evidence_id": null, "task_id": null, "lab_result_id": null, "report_id": null}';
begin
    for e in select * from examples order by seq loop
        insert into plan(relation, kind, statement, state, rule_name)
        select e.relation, 'NOT NULL', pg_temp.insert_sql(e.relation, e.fields || jsonb_build_object(attname, null)),
               '23502', attname
        from pg_attribute where attrelid = e.relation and attnum > 0 and not attisdropped and attnotnull;

        insert into plan(relation, kind, statement, state, rule_name)
        select e.relation, 'CHECK', pg_temp.insert_sql(e.relation, e.fields || patch), '23514', conname
        from pg_constraint left join violations on conname = rule where conrelid = e.relation and contype = 'c';

        for fk in
            select conname, attname from pg_constraint
            join pg_attribute on attrelid = conrelid and attnum = conkey[cardinality(conkey)]
            where conrelid = e.relation and contype = 'f'
        loop
            invalid := e.fields;
            if e.relation = 'attachments'::regclass and other_owners ? fk.attname::text then
                invalid := invalid || other_owners;
            elsif fk.attname = 'assessed_by' then
                invalid := invalid || e.change;
            end if;
            invalid := invalid || jsonb_build_object(fk.attname, -99999);
            insert into plan(relation, kind, statement, state, rule_name)
            values (e.relation, 'FK insert', pg_temp.insert_sql(e.relation, invalid), '23503', fk.conname);
        end loop;

        insert into plan(relation, kind, statement, persist) values
            (e.relation, 'INSERT', format('call pg_temp.verify_row(%L, %L)', e.relation, e.fields), true);
        insert into plan(relation, kind, statement, state, rule_name)
        select e.relation, 'PK', pg_temp.insert_sql(e.relation, e.fields), '23505', conname
        from pg_constraint where conrelid = e.relation and contype = 'p';
        if e.change is not null and e.relation <> 'lab_requests'::regclass then
            insert into plan(relation, kind, statement) values
                (e.relation, 'UPDATE', format('call pg_temp.verify_row(%L, %L, %L)', e.relation, e.fields, e.change));
        end if;
    end loop;
end $$;

insert into plan(relation, kind, statement, state) values
    ('audit_logs', 'immutable', 'update audit_logs set action = ''CHANGED''', 'P0001'),
    ('audit_logs', 'immutable', 'delete from audit_logs', 'P0001'),
    ('audit_logs', 'immutable', 'truncate audit_logs', 'P0001');

-- Extra children exercise each exclusive owner and the two-evidence deletion case.
insert into plan(relation, kind, statement, persist)
select relation, 'INSERT', pg_temp.insert_sql(relation, fields || patch), true
from examples join (values
    ('tasks'::regclass, '{"id": -2, "number": "T-2"}'::jsonb),
    ('evidence', '{"id": -3, "inventory_number": "E-3", "client_request_id": "third"}'),
    ('attachments', '{"id": -3, "report_id": null, "evidence_id": -1, "storage_path": "uploads/3"}'),
    ('attachments', '{"id": -4, "report_id": null, "task_id": -1, "storage_path": "uploads/4"}'),
    ('attachments', '{"id": -5, "report_id": null, "lab_result_id": -1, "storage_path": "uploads/5"}')
) extra(rel, patch) on relation = extra.rel;

-- A duplicate of (case_id,id) also duplicates the PK. Isolate that index inside its savepoint.
insert into plan(relation, kind, statement, state, rule_name, setup)
select relation, 'UNIQUE', pg_temp.insert_sql(relation, fields || '{"id": -8}' || patch), '23505', idx.relname,
       case when idx.relname in ('tasks_case_id_id_key', 'evidence_case_id_id_key')
            then format('alter table %s drop constraint %I cascade', relation, relation || '_pkey') end
from examples join pg_index on indrelid = relation join pg_class idx on indexrelid = idx.oid
left join duplicates on idx.relname = rule where indisunique and not indisprimary;

-- Keep the request active for the partial unique index, then populate the optional author FK.
insert into plan(relation, kind, statement, persist)
select relation, 'UPDATE', format('call pg_temp.verify_row(%L, %L, %L)', relation, fields, change), true
from examples where relation = 'lab_requests'::regclass;

-- NO ACTION is the declared policy on all links. Defer the other links for one deletion
-- so the first violation cannot hide a missing guard on another FK to the same parent.
do $$
declare
    fk record;
    defer_others text;
begin
    if exists (select 1 from pg_constraint where connamespace = current_schema::regnamespace
               and contype = 'f' and confdeltype <> 'a') then
        raise exception 'Add a deletion oracle for the new FK policy';
    end if;
    for fk in select * from pg_constraint where contype = 'f' and connamespace = current_schema::regnamespace loop
        select string_agg(format('alter table %s alter constraint %I deferrable initially deferred',
                          conrelid::regclass, conname), '; ') into defer_others
        from pg_constraint where contype = 'f' and confrelid = fk.confrelid and oid <> fk.oid;
        insert into plan(relation, kind, statement, state, rule_name, setup)
        values (fk.conrelid, 'FK delete', format('delete from %s', fk.confrelid::regclass), '23503',
                fk.conname, defer_others);
    end loop;
end $$;

create function pg_temp.contents(tab regclass) returns jsonb language plpgsql as $$
declare
    rows_before jsonb;
begin
    execute format('select jsonb_agg(to_jsonb(t) order by to_jsonb(t)) from %s t', tab) into rows_before;
    return rows_before;
end $$;

create procedure pg_temp.run(n integer) language plpgsql as $$
declare
    p plan;
    violated text;
    col text;
    before_probe jsonb;
    parent regclass;
    parent_before jsonb;
begin
    select * into strict p from plan where step = n;
    if p.setup is not null then execute p.setup; end if;
    if p.state is not null then before_probe := pg_temp.contents(p.relation); end if;
    if p.kind = 'FK delete' then
        select confrelid into strict parent from pg_constraint where conrelid = p.relation and conname = p.rule_name;
        parent_before := pg_temp.contents(parent);
    end if;
    begin
        execute p.statement;
    exception when others then
        get stacked diagnostics violated = constraint_name, col = column_name;
        if sqlstate is distinct from p.state
            or (p.rule_name is not null and p.rule_name <> coalesce(nullif(violated, ''), col)) then
            raise exception 'Step % (% %), expected % %, got % % %: %', n, p.relation, p.kind,
                p.state, p.rule_name, sqlstate, violated, col, sqlerrm;
        end if;
        if pg_temp.contents(p.relation) is distinct from before_probe then
            raise exception 'Step % changed % despite rejection', n, p.relation;
        end if;
        if parent is not null and pg_temp.contents(parent) is distinct from parent_before then
            raise exception 'Step % changed parent % despite rejection', n, parent;
        end if;
        return;
    end;
    if p.state is not null then
        raise exception 'Step % (% %) accepted invalid input for %', n, p.relation, p.kind, p.rule_name;
    end if;
end $$;

select 'savepoint probe', format('call pg_temp.run(%s)', step),
       case when not persist then 'rollback to savepoint probe' end, 'release savepoint probe'
from plan order by step \gexec

do $$
declare
    e examples;
    row_count bigint;
begin
    for e in select * from examples loop
        execute format('select count(*) from %s', e.relation) into row_count;
        if row_count <> (select count(*) from plan where relation = e.relation and persist and kind = 'INSERT')
                        + (case when e.relation = 'roles'::regclass then 6 else 0 end) then
            raise exception 'Unexpected rows after rollback to savepoint in %', e.relation;
        end if;
    end loop;
end $$;
select relation, count(*) as passed from plan group by relation order by relation::text;
select kind, count(*) as passed from plan group by rollup(kind) order by kind;
rollback;
select to_regnamespace(:'sandbox') is null as cleaned \gset
\if :cleaned
    \echo 'ROLLBACK verified'
\else
    do $$ begin raise exception 'Test schema still present after rollback'; end $$;
\endif
