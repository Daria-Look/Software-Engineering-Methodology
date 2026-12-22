const paths = {
  logo: 'M16 10a7 7 0 1 1-14 0 7 7 0 1 1 14 0M14 15l7 7m-6-8 7 7M5 10a4 4 0 0 1 4-4',
  search: 'M16.5 10a6.5 6.5 0 1 1-13 0 6.5 6.5 0 1 1 13 0ZM15 15l6 6',
  folder: 'M2 6q0-2 2-2h6l2 3h8q2 0 2 2v10H2zM2 10h20',
  tasks: 'M9 5H5v16h14V5h-4M9 3h6v4H9zM8 12l2 2 5-5M8 17h7',
  lab: 'M8 3h8m-6 0v7L3 20q0 1 2 1h14q2 0 2-1l-7-10V3M7 14h10',
  users: 'M15 20v-2a6 5 0 0 0-12 0v2M12 7a3 3 0 1 1-6 0 3 3 0 1 1 6 0M16 5q6 3 0 6m1 3q5 1 5 6',
  user: 'M16 7a4 4 0 1 1-8 0 4 4 0 1 1 8 0ZM4 21v-2a8 5 0 0 1 16 0v2',
  plus: 'M12 4v16M4 12h16',
  minus: 'M4 12h16',
  right: 'M9 6l6 6-6 6',
  back: 'M15 6l-6 6 6 6',
  down: 'M6 9l6 6 6-6',
  filter: 'M3 7h3m4 0h11M3 17h11m4 0h3M10 7a2 2 0 1 1-4 0 2 2 0 1 1 4 0M18 17a2 2 0 1 1-4 0 2 2 0 1 1 4 0',
  flag: 'M5 22V3q4-2 8 0t8 0v10q-4 2-8 0t-8 0',
  bottle: 'M9 2h6v3H9zM10 5v4l-5 5v6q0 2 2 2h10q2 0 2-2v-6l-5-5V5M5 15h14M8 18h4m-2-2v4',
  key: 'M14 11a5 5 0 1 1 2 2L7 22H3v-4zM19 7a1 1 0 1 1-2 0 1 1 0 1 1 2 0M6 15l3 3',
  gem: 'M2 9l5-6h10l5 6-10 12zM2 9h20M7 3l1 6 4 12 4-12 1-6M8 9l4-6 4 6',
  feather: 'M3 22 17 7M6 18Q4 6 21 2l-1 8-5 2h4q-3 6-13 6',
  clock: 'M21 13a9 9 0 1 1-18 0 9 9 0 1 1 18 0M12 7v6l4 2M10 1h4m-2-2v3',
  mail: 'M2 5h20v14H2zM2 5l10 8L22 5M2 19l7-8m13 8-7-8',
  graph: 'M6 6a2 2 0 1 1-4 0 2 2 0 1 1 4 0M22 6a2 2 0 1 1-4 0 2 2 0 1 1 4 0M14 19a2 2 0 1 1-4 0 2 2 0 1 1 4 0M6 6h12M5 8l6 9m2 0 6-9',
  document: 'M5 2h10l5 5v15H5zM14 2v6h6M9 12h7m-7 4h7',
  close: 'M5 5l14 14M19 5 5 19',
  bell: 'M5 10a7 7 0 1 1 14 0v4l2 4H3l2-4zM10 21q2 2 4 0M12 2V1',
  sun: 'M17 12a5 5 0 1 1-10 0 5 5 0 0 1 10 0ZM12 1v2m0 18v2M1 12h2m18 0h2M4 4l1.5 1.5M18.5 18.5 20 20M4 20l1.5-1.5M18.5 5.5 20 4',
  moon: 'M21 14A9 9 0 1 1 10 3a8 8 0 0 0 11 11Z',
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
  notes: 'M3 4h18v13H9l-5 4v-4H3zM7 8h10M7 12h7',
}
export type IconName = keyof typeof paths

export function Icon({ name, size = 19 }: { name: IconName; size?: number }) {
  return <svg viewBox="0 0 24 24" width={size} height={size} aria-hidden="true" fill="none"
    stroke="currentColor" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round">
    <path d={paths[name]} />
  </svg>
}
