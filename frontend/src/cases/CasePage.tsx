import { EvidencePage } from '../evidence/EvidencePage'
import { useLoad, useTitle } from '../hooks'
import { MaterialsPage } from '../materials/MaterialsPage'
import type { CaseDetail } from '../model'
import { Breadcrumb, Empty, Wait } from '../ui/common'
import { CaseOverview } from './CaseOverview'
import { Labs } from '../work/Labs'
import { Tasks } from '../work/Tasks'

const sections: Record<string, string> = {
  evidence: 'Улики', tasks: 'Задачи', labs: 'Экспертизы', materials: 'Материалы дела',
  graph: 'Гипотезы и связи', hypotheses: 'Гипотезы', reports: 'Итоговый отчёт',
}

interface Route { id: number; section?: string; selected?: string; target?: string }

export function CasePage({ id, section, selected, target }: Route) {
  const path = '/cases/' + id
  const state = useLoad<CaseDetail>(path)
  const file = state.data
  const title = file?.summary.title ?? 'Дело'
  useTitle(section && sections[section] || title)
  const crumbs: [string, string?][] = [['Дела', '/cases'], [title, section ? path : undefined]]
  if (section) crumbs.push([sections[section] ?? 'Раздел'])
  return <div className="wrap page">
    <Breadcrumb items={crumbs} />
    {!file ? <Wait state={state} /> :
      !section ? <CaseOverview file={file} reload={state.reload} /> :
      section === 'evidence' ? <EvidencePage file={file} selected={selected} /> :
      section === 'tasks' ? <Tasks file={file} selected={selected} /> :
      section === 'labs' ? <Labs file={file} selected={selected} evidenceId={target} /> :
      section === 'materials' ? <MaterialsPage file={file} section={selected} selected={target} /> :
      <Empty title="Раздел недоступен" />}
  </div>
}
