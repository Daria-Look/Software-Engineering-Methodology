import { CasePage } from './cases/CasePage'
import { Investigations } from './cases/Registry'
import { home } from './format'
import { useSession } from './session'
import { Empty } from './ui/common'

export function Pages({ route }: { route: string }) {
  const { user } = useSession()
  const start = home(user.role)
  const [, page, id, section] = route.split('/')
  if (page === 'cases' && start === '/cases') {
    if (!id) return <Investigations />
    if (/^\d+$/.test(id)) return <CasePage id={Number(id)} section={section} />
  }
  return <div className="wrap page">
    <Empty title="Раздел недоступен"><a href={'#' + start}>Вернуться на главную</a></Empty>
  </div>
}
