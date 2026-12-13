import type { SVGAttributes } from 'preact';

/** Simple 24×24 line icons drawn for this app; they inherit the text color. */
const PATHS = {
  home: 'M3.5 10.5 12 3.5l8.5 7M5.5 9v11h4.5v-6h4v6h4.5V9',
  cards: 'M8 3.5h11a1.5 1.5 0 0 1 1.5 1.5v11M5 7h11a1.5 1.5 0 0 1 1.5 1.5v11A1.5 1.5 0 0 1 16 21H5a1.5 1.5 0 0 1-1.5-1.5v-11A1.5 1.5 0 0 1 5 7Z',
  quiz: 'M9 9.2a3 3 0 1 1 4.2 2.75c-.75.33-1.2 1.05-1.2 1.85v.7M12 17.4v.1M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18Z',
  chart: 'M4 20h16M7 16.5V11M12 16.5V6M17 16.5v-8',
  calendar: 'M4.5 6.5h15v13h-15zM4.5 10.5h15M8.5 3.5v5M15.5 3.5v5',
  traffic: 'M9 3h6a2 2 0 0 1 2 2v14a2 2 0 0 1-2 2H9a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2ZM12 7.5v.01M12 12v.01M12 16.5v.01M7 7.5H4.5M7 12H4.5M19.5 7.5H17M19.5 12H17',
  chevronRight: 'm9.5 6 6 6-6 6',
  chevronLeft: 'm14.5 6-6 6 6 6',
  chevronDown: 'm6 9.5 6 6 6-6',
  chevronUp: 'm6 14.5 6-6 6 6',
  arrowBack: 'M19.5 12h-15M10.5 6l-6 6 6 6',
  timer: 'M12 21a8 8 0 1 0 0-16 8 8 0 0 0 0 16ZM12 9v4l2.5 2M9.5 2.5h5',
  flag: 'M5.5 21V4M5.5 4.5h11l-2.5 4 2.5 4h-11',
  check: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18ZM8 12.3l2.7 2.7L16.2 9.5',
  cross: 'M12 21a9 9 0 1 0 0-18 9 9 0 0 0 0 18ZM9 9l6 6M15 9l-6 6',
  refresh: 'M19.5 12a7.5 7.5 0 1 1-2.2-5.3M19.5 4v4.5H15',
  play: 'M7.5 4.5v15l12-7.5-12-7.5Z',
  download: 'M12 4v11M7 10.5l5 5 5-5M5 19.5h14',
  upload: 'M12 15.5v-11M7 9l5-5 5 5M5 19.5h14',
  install: 'M12 3.5v10M8 9.5l4 4 4-4M6.5 13.5H5a1.5 1.5 0 0 0-1.5 1.5v3.5A1.5 1.5 0 0 0 5 20h14a1.5 1.5 0 0 0 1.5-1.5V15a1.5 1.5 0 0 0-1.5-1.5h-1.5',
  share: 'M12 15V3.5M8 7.5l4-4 4 4M7 11H5.5v9.5h13V11H17',
  warning: 'M12 4 2.8 19.5h18.4L12 4ZM12 10v4.5M12 17v.01',
  close: 'M6 6l12 12M18 6 6 18',
} as const;

export type IconName = keyof typeof PATHS;

export function Icon({
  name,
  size = 20,
  filled = false,
  ...rest
}: { name: IconName; size?: number; filled?: boolean } & SVGAttributes<SVGSVGElement>) {
  return (
    <svg
      width={size}
      height={size}
      viewBox="0 0 24 24"
      fill={filled ? 'currentColor' : 'none'}
      stroke="currentColor"
      stroke-width={2}
      stroke-linecap="round"
      stroke-linejoin="round"
      aria-hidden="true"
      focusable="false"
      {...rest}
    >
      <path d={PATHS[name]} />
    </svg>
  );
}
