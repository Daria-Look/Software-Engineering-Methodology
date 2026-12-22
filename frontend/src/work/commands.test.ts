import { describe, expect, it } from 'vitest'
import type { Role, TaskStatus } from '../model'
import { availableCommands } from './commands'

function allowed(role: Role, status: TaskStatus, own = false, caseClosed = false) {
  return availableCommands({ role, id: 8 }, { status, caseClosed, assigneeId: own ? 8 : 9 })
}

describe('Поручение', () => {
  it('агент сдаёт результат после срока и не может менять чужое поручение', () => {
    expect(allowed('AGENT', 'OVERDUE', true)).toEqual(['SUBMIT', 'FAIL'])
    expect(allowed('AGENT', 'OVERDUE')).toEqual([])
  })

  it('работу ассистента проверяет другой сотрудник', () => {
    expect(allowed('ASSISTANT', 'CHECKING', true)).toEqual([])
    expect(allowed('ASSISTANT', 'COMPLETED', true)).toEqual([])
    expect(allowed('DETECTIVE', 'COMPLETED')).toEqual(['REVIEW'])
    expect(allowed('DETECTIVE', 'CHECKING')).toEqual(['ACCEPT', 'REWORK'])
    expect(allowed('AGENT', 'REWORK', true)).toEqual(['START', 'FAIL'])
  })

  it('завершённое поручение и закрытое дело доступны для чтения', () => {
    expect(allowed('DETECTIVE', 'ACCEPTED')).toEqual([])
    expect(allowed('DETECTIVE', 'ASSIGNED', false, true)).toEqual([])
    expect(allowed('AGENT', 'IN_PROGRESS', true, true)).toEqual([])
    expect(allowed('INSPECTOR', 'ASSIGNED')).toEqual([])
  })
})
