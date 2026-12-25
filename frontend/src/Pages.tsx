import { Audit } from './admin/Audit'
import { Users } from './admin/Users'
import { CasePage } from './cases/CasePage'
import { FieldCase } from './cases/FieldCase'
import { MaterialSearch } from './cases/MaterialSearch'
import { Investigations } from './cases/Registry'
import { EvidencePage } from './evidence/EvidencePage'
import { home } from './format'
import { useSession } from './session'
import { Empty } from './ui/common'
import { Labs } from './work/Labs'
import { Tasks } from './work/Tasks'

export function Pages({ route }: { route: string }) {
  const { user } = useSession()
  const start = home(user.role)
  const [, page, id, section, selected, target] = route.split('/')
  if (user.role === 'ADMIN' && page === 'users' && (!id || id === 'new' || /^\d+$/.test(id))) {
    return <div className="wrap page"><Users selected={id} /></div>
  }
  if (user.role === 'ADMIN' && page === 'audit') {
    return <div className="wrap page"><Audit actor={id} /></div>
  }
  if (page === 'labs' && (start === '/cases' || start === '/labs')) {
    return <div className="wrap page"><Labs selected={id} /></div>
  }
  if (page === 'tasks' && (start === '/cases' || start === '/tasks')) {
    return <div className="wrap page"><Tasks selected={id} /></div>
  }
  if (page === 'field' && user.role === 'AGENT') {
    return <div className="wrap page"><EvidencePage selected={id} caseId={section ? Number(section) : undefined} /></div>
  }
  if (user.role === 'AGENT' && page === 'cases' && /^\d+$/.test(id) && !section) {
    return <FieldCase id={Number(id)} />
  }
  if (page === 'cases' && start === '/cases') {
    if (!id) return <Investigations />
    if (id === 'search') return <div className="wrap page"><MaterialSearch /></div>
    if (/^\d+$/.test(id)) return <CasePage id={Number(id)} section={section} selected={selected} target={target} />
  }
  return <div className="wrap page">
    <Empty title="Раздел недоступен"><a href={'#' + start}>Вернуться на главную</a></Empty>
  </div>
}
