const glyphs = {
  down: 'M3 6h10L8 11z',
  right: 'M6 3l5 5-5 5z',
  back: 'M10 3L5 8l5 5z',
  plus: 'M7 2h2v5h5v2H9v5H7V9H2V7h5z',
  minus: 'M2 7h12v2H2z',
  close: 'M2 3h3l3 3 3-3h3L9 8l5 5h-3l-3-3-3 3H2l5-5z',
  flag: 'M2 1h1v14H2zM4 2h5v1h4v6H9V8H4z',
  filter: 'M1 2h14v2l-6 6v3l-2 1v-4L1 4z',
}

type Picture = 'folder' | 'search' | 'tasks' | 'lab' | 'users' | 'user' | 'graph' | 'document' | 'notes'
  | 'bell' | 'sun' | 'moon' | 'bottle' | 'key' | 'gem' | 'mail' | 'feather' | 'clock'
  | 'exit' | 'check' | 'edit' | 'pin' | 'download' | 'clip' | 'camera' | 'lock' | 'archive'
  | 'retry' | 'fit' | 'alert' | 'eye' | 'hidden' | 'print' | 'link'

export type IconName = keyof typeof glyphs | Picture

export function Icon({ name, size = 16 }: { name: IconName; size?: number }) {
  return <svg width={size} height={size} viewBox="0 0 16 16" shapeRendering="crispEdges" aria-hidden="true">
    {name in glyphs ? <path fill="currentColor" d={glyphs[name as keyof typeof glyphs]} /> :
      <use href={'/stamps.svg#' + name} />}
  </svg>
}
