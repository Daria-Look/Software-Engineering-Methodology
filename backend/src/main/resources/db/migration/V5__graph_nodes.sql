create view graph_nodes(case_id, kind, id, label, detail, version, position) as
    select c.id, 'CASE', c.id, c.title, c.description, c.version, 0
    from cases c
union all
    select cp.case_id, 'PERSON', p.id, p.full_name,
           concat_ws('. ', cp.role_in_case, nullif(p.description, '')), p.version, 1
    from case_persons cp join persons p on p.id = cp.person_id
union all
    select e.case_id, 'EVIDENCE', e.id, e.title, e.inventory_number || '. ' || e.description, e.version, 2
    from evidence e
union all
    select s.case_id, 'LOCATION', s.id, s.address, s.description, s.version, 3
    from incident_scenes s
union all
    select i.case_id, 'INTERVIEW', i.id, 'Опрос. ' || p.full_name, i.transcript, i.version, 4
    from interviews i join persons p on p.id = i.person_id
union all
    select h.case_id, 'HYPOTHESIS', h.id, h.title, h.description, h.version, 5
    from hypotheses h;
