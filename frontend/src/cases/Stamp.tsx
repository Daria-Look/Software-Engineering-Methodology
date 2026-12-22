type CategoryIcon = 'bottle' | 'key' | 'gem' | 'mail' | 'feather' | 'clock' | 'folder'
export type StampName = CategoryIcon | 'search' | 'lab' | 'tasks' | 'notes' | 'graph' | 'document'

export const categories = new Map<string, CategoryIcon>([
  ['Убийство', 'bottle'], ['Мошенничество', 'key'], ['Кража', 'gem'], ['Шантаж', 'mail'],
  ['Угроза', 'feather'], ['Исчезновение', 'clock'], ['Другое', 'folder'],
])

export function Stamp({ icon, label }: { icon: StampName; label?: string }) {
  return <span className="stamp" title={label}>
    <svg width="32" height="32" shapeRendering="crispEdges" aria-hidden="true">
      <use href={'/stamps.svg#' + icon} />
    </svg>
  </span>
}
