const paths = {
  exit: 'M11 3H4v18h7m4-14 5 5-5 5M20 12H9',
  check: 'M4 12l5 5L20 6',
  edit: 'M4 16 16.5 3.5a2 2 0 0 1 3 3L7 19l-4 1zM14 6l4 4M12 20h9',
  pin: 'M20 10c0 5-8 12-8 12S4 15 4 10a8 8 0 0 1 16 0Zm-5 0a3 3 0 1 1-6 0 3 3 0 0 1 6 0Z',
  download: 'M12 3v12m-5-5 5 5 5-5M4 15v5h16v-5',
  clip: 'M20 11 10 21a6 6 0 0 1-8-8L13 2a4 4 0 0 1 6 6L8 19a2 2 0 1 1-3-3L15 6',
  camera: 'M2 7h5l2-3h6l2 3h5v13H2ZM16 13a4 4 0 1 1-8 0 4 4 0 0 1 8 0Z',
  lock: 'M5 10h14v11H5zM8 10V7a4 4 0 1 1 8 0v3M12 14v3',
  archive: 'M3 4h18v5H3zM5 9v11h14V9M10 13h4',
  retry: 'M3 4v6h6M3 10a9 9 0 1 1 1 7',
  fit: 'M3 9V3h6m6 0h6v6M3 15v6h6m12-6v6h-6',
  alert: 'M12 3 2 21h20ZM12 9v5m0 3v.2',
  eye: 'M2 12Q12 -3 22 12 12 27 2 12ZM15 12a3 3 0 1 1-6 0 3 3 0 1 1 6 0Z',
  hidden: 'M3 3l18 18M9 5Q17 3 22 12l-3 4M6 7l-4 5q6 9 14 6M9 9a4 4 0 0 0 6 6',
  print: 'M6 9V3h12v6M6 17H3V9h18v8h-3M6 14h12v7H6zM17 11h1',
  link: 'M9 15l6-6M11 6l2-2a5 5 0 0 1 7 7l-3 3m-4 4-2 2a5 5 0 0 1-7-7l3-3',
}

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

export type IconName = keyof typeof paths | keyof typeof glyphs | Picture

export function Icon({ name, size = 16 }: { name: IconName; size?: number }) {
  if (name in paths) return <svg viewBox="0 0 24 24" width={size} height={size} aria-hidden="true" fill="none"
    stroke="currentColor" strokeWidth="2" strokeLinejoin="miter" shapeRendering="crispEdges">
    <path d={paths[name as keyof typeof paths]} />
  </svg>
  return <svg width={size} height={size} viewBox="0 0 16 16" shapeRendering="crispEdges" aria-hidden="true">
    {name in glyphs ? <path fill="currentColor" d={glyphs[name as keyof typeof glyphs]} /> :
      <use href={'/stamps.svg#' + name} />}
  </svg>
}
