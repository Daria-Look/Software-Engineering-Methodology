alter view graph_nodes rename to graph_materials;

create view graph_nodes(case_id, kind, id, label, detail, version, position) as
    select case_id, kind, id, label, detail, version, position from graph_materials
union all
    select t.case_id, 'TASK', t.id, t.title, t.result_text, t.version, 6
    from tasks t
    where t.review_required and t.status = 'ACCEPTED'
union all
    select l.case_id, 'LAB', l.id, l.analysis_type || ' · ' || l.number, r.conclusion, l.version, 7
    from lab_requests l join lab_results r on r.lab_request_id = l.id
    where l.status = 'COMPLETED';
