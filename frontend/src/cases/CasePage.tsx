import { useLoad, useTitle } from '../hooks'
import type { CaseDetail } from '../model'
import { Breadcrumb, Empty, Wait } from '../ui/common'
import { CaseOverview } from './CaseOverview'

const sections: Record<string, string> = {
  evidence: 'Улики', tasks: 'Задачи', labs: 'Экспертизы', materials: 'Материалы дела',
  graph: 'Гипотезы и связи', hypotheses: 'Гипотезы', reports: 'Итоговый отчёт',
}

export function CasePage({ id, section }: { id: number; section?: string }) {
  const path = '/cases/' + id
  const state = useLoad<CaseDetail>(path)
  const file = state.data
  const title = file?.summary.title ?? 'Дело'
  useTitle(section && sections[section] || title)
  const crumbs: [string, string?][] = [['Дела', '/cases'], [title, section ? path : undefined]]
  if (section) crumbs.push([sections[section] ?? 'Раздел'])
  return <div className="wrap page">
    <Breadcrumb items={crumbs} />
    {!file ? <Wait state={state} /> : section ? <Empty title="Раздел недоступен" /> :
      <CaseOverview file={file} reload={state.reload} />}
  </div>
}
