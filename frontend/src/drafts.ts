import { useRef, useState } from 'react'
import { useSession } from './session'

const root = (userId: number) => 'casebook.draft.' + userId + '.'
const memory = new Map<string, string>()
const attachments = new Map<string, File[]>()

export function attachmentError(files: Pick<File, 'name' | 'size'>[]) {
  if (files.length > 5) return 'За один раз можно отправить до пяти файлов.'
  for (const file of files) {
    if (!file.size) return file.name + ' — файл пуст'
    if (file.size > 50 * 1024 * 1024) return file.name + ' — размер превышает 50 МБ'
    if (!/\.(jpe?g|png|webp|pdf|docx|txt)$/i.test(file.name)) return file.name + ' — формат не поддерживается'
  }
}

function read(key: string) {
  try {
    const raw = memory.get(key) ?? sessionStorage.getItem(key)
    return raw && JSON.parse(raw)
  } catch {
    return null
  }
}

function remove(key: string) {
  memory.delete(key)
  attachments.delete(key)
  try {
    sessionStorage.removeItem(key)
  } catch {
    // Вкладка без доступа к хранилищу использует только память.
  }
}

function keys(userId: number) {
  const keys = new Set([...memory.keys(), ...attachments.keys()])
  try {
    for (const key of Object.keys(sessionStorage)) keys.add(key)
  } catch {
    // В памяти остаются черновики текущей страницы.
  }
  return [...keys].filter(key => key.startsWith(root(userId)))
}

export function hasDrafts(userId: number) {
  return keys(userId).length > 0
}

export function clearDrafts(userId: number) {
  keys(userId).forEach(remove)
}

export function useDraft<T extends object>(name: string, initial: T) {
  const { user } = useSession()
  const key = root(user.id) + name
  const [saved] = useState<{ data: T; fileNames: string[] } | null>(() => read(key))
  const [data, setData] = useState<T>(() => saved?.data ?? initial)
  const [files, setFiles] = useState(() => attachments.get(key) ?? [])
  const [fileError, setFileError] = useState<string>()
  const [restored, setRestored] = useState(!!saved)
  const [missing, setMissing] = useState(() => !files.length && saved?.fileNames || [])
  const current = useRef(data)
  const [volatile, setVolatile] = useState(false)

  function persist(next: T, fileNames: string[]) {
    const raw = JSON.stringify({ data: next, fileNames })
    memory.set(key, raw)
    try {
      sessionStorage.setItem(key, raw)
      setVolatile(false)
    } catch {
      setVolatile(true)
    }
  }

  function update(patch: Partial<T>) {
    current.current = { ...current.current, ...patch }
    setData(current.current)
    persist(current.current, [...files.map(f => f.name), ...missing])
  }

  function changeFiles(list: File[]) {
    const error = attachmentError(list)
    setFileError(error)
    if (error) return
    setFiles(list)
    attachments.set(key, list)
    const absent = missing.filter(name => !list.some(file => file.name === name))
    setMissing(absent)
    persist(current.current, [...list.map(f => f.name), ...absent])
  }

  function forgetMissing() {
    setMissing([])
    persist(current.current, files.map(f => f.name))
  }

  function discard() {
    remove(key)
    current.current = initial
    setData(initial)
    setRestored(false)
    setMissing([])
    setFiles([])
    setFileError(undefined)
    setVolatile(false)
  }

  const filesReady = !fileError && missing.length === 0
  return { data, update, files, changeFiles, discard, restored, volatile, missing, forgetMissing, fileError, filesReady }
}
