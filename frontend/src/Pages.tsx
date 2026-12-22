import { Investigations } from './cases/Registry'
import { home } from './format'
import { useSession } from './session'
import { Empty } from './ui/common'

export function Pages({ route }: { route: string }) {
  const { user } = useSession()
  const start = home(user.role)
  if (route === '/cases' && start === '/cases') return <Investigations />
  return <div className="wrap page">
    <Empty title="Раздел недоступен"><a href={'#' + start}>Вернуться на главную</a></Empty>
  </div>
}
