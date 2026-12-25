create or replace view graph_nodes(case_id, kind, id, label, detail, version, position) as
    select case_id, kind, id, label, detail, version, position from graph_materials
union all
    select t.case_id, 'TASK', t.id, t.title, t.result_text, t.version, 6
    from tasks t
    where t.review_required and t.status = 'ACCEPTED'
union all
    select l.case_id, 'LAB', l.id, l.analysis_type || ' (' || l.number || ')', r.conclusion, l.version, 7
    from lab_requests l join lab_results r on r.lab_request_id = l.id
    where l.status = 'COMPLETED';

create or replace function search_case_materials(search_user bigint, term text, page_size int, page_start bigint)
returns table (case_id bigint, case_number text, case_title text, kind text, id bigint,
               label text, excerpt text, related boolean, total bigint)
language sql stable as $$
    with permitted as (
        select c.id, c.number, c.title,
               r.name in ('DETECTIVE', 'INSPECTOR') as can_review,
               r.name = 'DETECTIVE' or (r.name = 'INSPECTOR' and c.status = 'CLOSED') as can_analyze
        from case_members m
        join users u on u.id = m.user_id
        join roles r on r.id = u.role_id
        join cases c on c.id = m.case_id
        where m.user_id = search_user and u.status = 'ACTIVE'
          and r.name in ('DETECTIVE', 'ASSISTANT', 'INSPECTOR')
    ), entries(case_id, kind, id, label, detail, vector) as not materialized (
        select c.id, 'CASE', c.id, c.title, concat_ws(', ', c.number, c.category, c.description), c.search_vector
        from cases c
        union all
        select m.case_id, 'MEMBER', u.id, u.full_name, r.description, null
        from case_members m join users u on u.id = m.user_id join roles r on r.id = u.role_id
        union all
        select cp.case_id, 'PERSON', p.id, p.full_name,
               concat_ws(', ', cp.role_in_case, p.alias, p.contacts, p.description), null
        from case_persons cp join persons p on p.id = cp.person_id
        union all
        select e.case_id, 'EVIDENCE', e.id, e.title,
               concat_ws(', ', e.inventory_number, e.location, e.description), e.search_vector
        from evidence e
        union all
        select s.case_id, 'LOCATION', s.id, s.address, s.description, null from incident_scenes s
        union all
        select i.case_id, 'INTERVIEW', i.id, p.full_name, i.transcript, null
        from interviews i join persons p on p.id = i.person_id
        union all
        select h.case_id, 'HYPOTHESIS', h.id, h.title, h.description, h.search_vector
        from hypotheses h join permitted p on p.id = h.case_id and p.can_analyze
        union all
        select t.case_id, 'TASK', t.id, t.title,
               concat_ws(', ', t.number, t.description, t.result_text, t.failure_reason, t.review_comment), null
        from tasks t where t.review_required
        union all
        select l.case_id, 'LAB', l.id, l.analysis_type || ' (' || l.number || ')',
               concat_ws(', ', l.questions, r.result_text, r.conclusion,
                         case when p.can_review then l.assessment end), null
        from lab_requests l join permitted p on p.id = l.case_id
        left join lab_results r on r.lab_request_id = l.id
        union all
        select r.case_id, 'REPORT', r.id, r.title, r.number, null
        from reports r join permitted p on p.id = r.case_id and p.can_review
        where r.status = 'APPROVED' and (not r.includes_hypotheses or p.can_analyze)
    ), matches as (
        select e.case_id, e.kind, e.id, e.label
        from entries e join permitted p on p.id = e.case_id
        where e.vector @@ plainto_tsquery('russian', term)
           or position(lower(term) in lower(e.label)) > 0
           or position(lower(term) in lower(e.detail)) > 0
    ), links as materialized (
        select g.case_id, link.neighbor_kind as kind, link.neighbor_id as id,
               e.id as edge_id, concat_ws(': ', e.relationship_type, m.label) as excerpt
        from permitted p
        join relationship_graphs g on g.case_id = p.id and p.can_analyze
        join relationships e on e.graph_id = g.id
        cross join lateral (values
            (e.source_type, e.source_id, e.target_type, e.target_id),
            (e.target_type, e.target_id, e.source_type, e.source_id)
        ) as link(origin_kind, origin_id, neighbor_kind, neighbor_id)
        left join matches m on m.case_id = g.case_id and m.kind = link.origin_kind and m.id = link.origin_id
        where m.id is not null or position(lower(term) in lower(e.relationship_type)) > 0
    ), neighbors as (
        -- Prefer a direct match. When several links lead to the same record, show the earliest.
        select distinct on (l.case_id, l.kind, l.id) l.*
        from links l
        where not exists (select from matches m where m.case_id = l.case_id and m.kind = l.kind and m.id = l.id)
        order by l.case_id, l.kind, l.id, l.edge_id
    ), results as (
        select m.case_id, m.kind, m.id, null::text as reason from matches m
        union all
        select n.case_id, n.kind, n.id, n.excerpt from neighbors n
    ), page as (
        select * from results order by reason is not null, case_id desc, kind, id
        limit page_size offset page_start
    )
    select t.case_id, p.number, p.title, t.kind, t.id, e.label,
           case when t.reason is not null then left(t.reason, 200)
                else substr(e.detail, greatest(1, position(lower(term) in lower(e.detail)) - 50), 200) end,
           t.reason is not null as related, totals.hits
    -- Preserve the count on an empty page and only read long texts for the requested rows.
    from (select count(*) as hits from results) totals
    left join page t on true
    left join permitted p on p.id = t.case_id
    left join lateral (
        select label, detail from entries
        where case_id = t.case_id and kind = t.kind and id = t.id
        limit 1
    ) e on true
    order by related, t.case_id desc, t.kind, t.id
$$;
