import { createContext, useContext } from 'react'
import type { Account } from './model'

export interface Session {
  user: Account
  setUser: (next: Account) => void
  message: (text: string) => void
  flash: string
  signOut: () => void
}

export const SessionContext = createContext<Session | null>(null)

export function useSession() {
  const session = useContext(SessionContext)
  if (!session) throw new Error('Войдите в систему')
  return session
}
