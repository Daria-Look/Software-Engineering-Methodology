\set ON_ERROR_STOP on
begin;
select current_database() = 'casebook_load_test' and :cases in (100, 1000, 10000)
       and :workers in (1, 50, 150) and exists (select 1 from users where login = 'measure1' and role_id = 1)
       as ready \gset
\if :ready
\else
    do $$ begin raise exception 'Expected casebook_load_test, a supported data size and a measure1 detective'; end $$;
\endif

insert into users(id, role_id, login, password_hash, full_name, status, created_at, version)
select nextval('dims_id'), role_id, 'measure' || n, password_hash, 'Детектив ' || n, 'ACTIVE', now(), 0
from users cross join generate_series(2, :workers) n
where login = 'measure1' on conflict (login) do nothing;

-- Fixed ranges keep the search target identical as the dataset grows.
insert into cases(id, number, title, description, category, priority, status, responsible_user_id, created_by,
                  opened_at, created_at, updated_at, version)
select 1000000000 + n, 'D-' || n, 'Пропажа багажа ' || n, 'На вокзале оставили чемодан', 'Пропажа',
       'MEDIUM', 'IN_PROGRESS', u.id, u.id, now(), now(), now(), 0
from generate_series(1, :cases) n join users u on u.login = 'measure' || (1 + (n-1) % :workers)
on conflict (id) do nothing;

insert into case_members(case_id, user_id, added_by, added_at)
select id, responsible_user_id, created_by, now() from cases on conflict do nothing;
insert into case_members(case_id, user_id, added_by, added_at)
select 1000000001 + (n-1) % 100, u.id, u.id, now()
from generate_series(1, :workers) n join users u on u.login = 'measure' || n
on conflict do nothing;

insert into relationship_graphs(id, case_id, updated_at, version)
select 1100000000 + n, 1000000000 + n, now(), 0 from generate_series(1, :cases) n
on conflict (case_id) do nothing;

-- The ten registrations from each previous volume stage still count towards the next target.
select count(*) as retained from evidence where id < 1200000000 \gset
insert into evidence(id, case_id, created_by, inventory_number, title, type, description, importance,
                     status, found_at, location, created_at, updated_at, version)
select 1200000000 + n, c.id, c.created_by, 'E-' || n, 'Бирка ' || n, 'MATERIAL',
       'Находка в зале ожидания', 'MEDIUM', 'REGISTERED', now(), 'Вокзал', now(), now(), 0
from generate_series(1, :cases * 10 - :retained) n join cases c on c.id = 1000000001 + (n-1) / 10
on conflict (id) do nothing;

insert into evidence_versions(id, evidence_id, revision, description, changed_by, changed_at)
select 1300000000 + (id - 1200000000), id, 1, description, created_by, created_at
from evidence where id > 1200000000 on conflict (evidence_id, revision) do nothing;

select (select count(*) from cases) as cases_total,
       (select count(*) from evidence where id > 1200000000) as seeded,
       (select count(*) from evidence) as evidence_total,
       (select count(*) from users where login ~ '^measure[0-9]+$') as detectives \gset
select :cases_total = :cases and :evidence_total = :cases * 10 and :detectives = :workers as complete \gset
\if :complete
    \echo cases=:cases_total seeded=:seeded evidence=:evidence_total users=:detectives
\else
    do $$ begin raise exception 'Unexpected data volume. Start the sequence with an empty test database'; end $$;
\endif
commit;
analyze cases;
analyze case_members;
analyze evidence;
