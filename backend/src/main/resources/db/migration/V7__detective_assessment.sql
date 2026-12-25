alter table lab_requests
    add column assessment text,
    add column assessed_by bigint references users,
    add column assessed_at timestamptz,
    add constraint lab_requests_assessment_check check (
        (assessment is null and assessed_by is null and assessed_at is null)
        or (status = 'COMPLETED' and assessment is not null and length(btrim(assessment)) between 1 and 100000
            and assessed_by is not null and assessed_at is not null)
    );
