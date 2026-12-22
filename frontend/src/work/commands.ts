import type { Account, Task } from '../model'

export const commands = {
  START: 'Взять в работу',
  SUBMIT: 'Сдать результат',
  FAIL: 'Не выполнено',
  REVIEW: 'Начать проверку',
  REWORK: 'На доработку',
  ACCEPT: 'Принять результат',
  REASSIGN: 'Переназначить',
  EXTEND_DEADLINE: 'Продлить срок',
  CANCEL: 'Отменить задачу',
}
export type Command = keyof typeof commands

export function availableCommands(user: Pick<Account, 'role' | 'id'>, task: Pick<Task, 'status' | 'caseClosed' | 'assigneeId'>) {
  const result: Command[] = []
  if (task.caseClosed) return result
  const own = user.id === task.assigneeId
  const manage = user.role === 'DETECTIVE' || user.role === 'ASSISTANT'
  const status = task.status
  if (status === 'COMPLETED' && manage && !own) result.push('REVIEW')
  if (status === 'CHECKING' && manage && !own) result.push('ACCEPT', 'REWORK')
  if (['ASSIGNED', 'IN_PROGRESS', 'REWORK', 'OVERDUE'].includes(status)) {
    if (own && (user.role === 'AGENT' || user.role === 'ASSISTANT')) {
      result.push(status === 'ASSIGNED' || status === 'REWORK' ? 'START' : 'SUBMIT', 'FAIL')
    }
    if (manage) result.push('REASSIGN', 'EXTEND_DEADLINE', 'CANCEL')
  }
  return result
}
