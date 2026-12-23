import { Icon } from '../ui/Icon'

type CategoryIcon = 'bottle' | 'key' | 'gem' | 'mail' | 'feather' | 'clock' | 'folder'
export type StampName = CategoryIcon | 'search' | 'lab' | 'tasks' | 'notes' | 'graph' | 'document'

export const categories = new Map<string, CategoryIcon>([
  ['Убийство', 'bottle'], ['Мошенничество', 'key'], ['Кража', 'gem'], ['Шантаж', 'mail'],
  ['Угроза', 'feather'], ['Исчезновение', 'clock'], ['Другое', 'folder'],
])

export function Stamp({ icon, label }: { icon: StampName; label?: string }) {
  return <span className="stamp" title={label}>
    <Icon name={icon} size={32} />
  </span>
}
