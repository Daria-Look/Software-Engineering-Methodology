export const roles = {
  DETECTIVE: 'Детектив', ASSISTANT: 'Ассистент', INSPECTOR: 'Инспектор',
  AGENT: 'Агент', LAB_ANALYST: 'Лаборант', ADMIN: 'Администратор',
} as const
export const priorities = { HIGH: 'Высокий', MEDIUM: 'Средний', LOW: 'Низкий' } as const
export const caseStates = { IN_PROGRESS: 'В работе', NEW: 'Новое', CLOSED: 'Закрыто' } as const
export const evidenceTypes = {
  MATERIAL: 'Вещественная', BIOLOGICAL: 'Биологическая', CHEMICAL: 'Химическая',
  TESTIMONY: 'Свидетельское показание', DIGITAL: 'Цифровая', DOCUMENT: 'Документ',
} as const
export const evidenceStates = {
  REGISTERED: 'Зарегистрирована', UNDER_EXAMINATION: 'На экспертизе', EXAMINED: 'Исследована',
} as const
export const taskStates = {
  ASSIGNED: 'Назначена', IN_PROGRESS: 'В работе', COMPLETED: 'Выполнена', CHECKING: 'На проверке',
  REWORK: 'На доработке', ACCEPTED: 'Принята', OVERDUE: 'Просрочена', NOT_COMPLETED: 'Не выполнена',
  CANCELLED: 'Отменена',
} as const
export const labStates = { CREATED: 'Создан', IN_PROGRESS: 'В работе', COMPLETED: 'Завершён' } as const
export const nodeTypes = {
  CASE: 'Дело', EVIDENCE: 'Улика', PERSON: 'Персона', LOCATION: 'Место', INTERVIEW: 'Опрос', HYPOTHESIS: 'Гипотеза',
  TASK: 'Результат поручения', LAB: 'Заключение экспертизы',
} as const
export const theoryStates = {
  DRAFT: 'Черновик', ACTIVE: 'На проверке', CONFIRMED: 'Подтверждена', REJECTED: 'Опровергнута',
} as const

export type Role = keyof typeof roles
export type Priority = keyof typeof priorities
export type CaseStatus = keyof typeof caseStates
export type TaskStatus = keyof typeof taskStates
export type LabStatus = keyof typeof labStates
export type NodeType = keyof typeof nodeTypes
export type TheoryStatus = keyof typeof theoryStates
export type FactRole = 'SUPPORTS' | 'REFUTES'

export interface Page<T> {
  items: T[]
  page: number
  size: number
  total: number
}
export interface PersonName { id: number; fullName: string; role: Role }
export interface Employee extends PersonName { active: boolean }
export interface Account extends PersonName {
  login: string
  officeAddress: string | null
  jobTitle: string | null
  version: number
}
export interface Token { token: string; expiresAt: string; user: Account }
export interface UserRow extends PersonName { login: string; status: 'ACTIVE' | 'BLOCKED'; version: number }
export interface UserDetails { user: UserRow; jobTitle: string | null; officeAddress: string | null; caseIds: number[] }
export interface AuditEntry {
  id: number
  actorId: number | null
  actorName: string | null
  action: string
  objectType: string
  objectId: number | null
  occurredAt: string
  details: Record<string, unknown>
}
export interface Notice {
  id: number
  type: string
  objectType: string
  objectId: number
  caseId: number | null
  message: string
  createdAt: string
  readAt: string | null
}
export interface Inbox { notifications: Page<Notice>; unread: number; accountVersion: number }

export interface CaseOption { id: number; title: string; number: string }
export interface CaseRow extends CaseOption {
  status: CaseStatus
  priority: Priority
  openedAt: string
  responsible: Employee
  category: string
}
export interface Registry { cases: Page<CaseRow>; totals: Partial<Record<CaseStatus, number>> }
export interface CaseDetail {
  summary: CaseRow
  description: string
  createdBy: number
  closedAt: string | null
  closedBy: number | null
  version: number
  members: Employee[]
  openTasks: number
  openLabs: number
  taskCount: number
  labCount: number
  evidenceCount: number
}

export interface Coordinates { latitude: number; longitude: number }
export interface FileInfo {
  id: number
  name: string
  type: string
  size: number
  sha256: string
  uploadedBy: number
  uploadedAt: string
}
export interface Evidence {
  id: number
  caseId: number
  inventoryNumber: string
  title: string
  type: keyof typeof evidenceTypes
  description: string
  importance: Priority
  status: keyof typeof evidenceStates
  foundAt: string
  location: string
  coordinates: Coordinates | null
  createdBy: number
  createdAt: string
  version: number
  files: FileInfo[]
}
export interface Revision { revision: number; description: string; changedBy: number; changedAt: string }
export interface Participant {
  id: number
  fullName: string
  roleInCase: string
  alias: string | null
  contacts: string | null
  description: string | null
  version: number
}
export interface Scene {
  id: number
  address: string
  coordinates: Coordinates | null
  observedAt: string | null
  description: string
  version: number
}
export interface Interview {
  id: number
  personId: number
  interviewerId: number
  interviewedAt: string
  transcript: string
  credibility: number | null
  version: number
}
export interface Materials { people: Participant[]; scenes: Scene[]; interviews: Interview[] }

interface Work {
  id: number
  caseId: number
  caseNumber: string
  caseTitle: string
  caseClosed: boolean
  number: string
  deadline: string
  version: number
}
export interface Task extends Work {
  title: string
  description: string
  priority: Priority
  status: TaskStatus
  assigneeId: number
  assigneeName: string
  createdBy: number
  submittedAt: string | null
  resultText: string | null
  failureReason: string | null
  reviewComment: string | null
  reviewedBy: number | null
  coordinates: Coordinates | null
  files: FileInfo[]
}
export interface LabResult {
  id: number
  analystId: number
  conclusion: string
  resultText: string
  completedAt: string
  files: FileInfo[]
}
export interface Lab extends Work {
  evidenceId: number
  inventoryNumber: string
  evidenceTitle: string
  evidenceDescription: string
  evidenceFiles: FileInfo[]
  taskId: number
  taskStatus: TaskStatus
  analystId: number | null
  analystName: string | null
  initiatedBy: number
  analysisType: string
  questions: string
  createdAt: string
  status: LabStatus
  result: LabResult | null
  assessment: { text: string; authorId: number; authorName: string; updatedAt: string } | null
}

export interface NodeRef { type: NodeType; id: number }
export interface Subject { ref: NodeRef; label: string }
export interface GraphNode extends Subject { detail: string; version: number }
export interface Edge {
  id: number
  source: NodeRef
  target: NodeRef
  relationshipType: string
  confidence: number
  importance: Priority
}
export interface Graph {
  version: number
  nodes: GraphNode[]
  relationships: Edge[]
  total: number
  page: number
  limit: number
}
export interface Fact { relationshipId: number; role: FactRole }
export interface Theory {
  id: number
  title: string
  description: string
  confidenceLevel: number
  status: TheoryStatus
  facts: Fact[]
  createdBy: number
  createdAt: string
  version: number
}
export interface Analysis { version: number; hypotheses: Theory[]; relationships: Edge[]; subjects: Subject[] }
export interface ReportPreview {
  title: string
  sections: { heading: string; paragraphs: string[] }[]
  openLabs: string[]
  includesHypotheses: boolean
  fingerprint: string
}
export interface Report {
  id: number
  number: string
  title: string
  author: string
  approvedAt: string
  file: FileInfo
}
