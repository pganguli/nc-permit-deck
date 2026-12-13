import type { ComponentChildren } from 'preact';
import { SIGN_INFO, type SignType } from '../domain/signs';

// Official MUTCD traffic sign colors — physical sign colors, identical in both themes.
const RED = '#C8102E';
const YELLOW = '#FFCD00';
const ORANGE = '#FF6A13';
const GREEN = '#006A4E';
const BLACK = '#111827';
const WHITE = '#FFFFFF';

/** Drawn on a 100×100 canvas; `S` is the base stroke width the Android drawings scaled from. */
const S = 4.5;

function Label({ x, y, size, fill, children }: { x: number; y: number; size: number; fill: string; children: string }) {
  return (
    <text
      x={x}
      y={y}
      fill={fill}
      font-size={size}
      font-weight={800}
      text-anchor="middle"
      dominant-baseline="central"
      font-family="'Plus Jakarta Sans Variable', system-ui, sans-serif"
      style={{ whiteSpace: 'pre' }}
    >
      {children}
    </text>
  );
}

const poly = (points: [number, number][]) => points.map(([x, y]) => `${x},${y}`).join(' ');

function octagonPoints(cx: number, cy: number, r: number): string {
  return poly(
    Array.from({ length: 8 }, (_, i) => {
      const a = ((22.5 + i * 45) * Math.PI) / 180;
      return [+(cx + r * Math.cos(a)).toFixed(2), +(cy + r * Math.sin(a)).toFixed(2)] as [number, number];
    }),
  );
}

function Diamond({ fill = YELLOW }: { fill?: string }) {
  return <polygon points="50,8 92,50 50,92 8,50" fill={fill} stroke={BLACK} stroke-width={S * 0.75} stroke-linejoin="round" />;
}

/** Filled triangular arrowhead with its tip at (x, y), pointing up, right, or down. */
function ArrowHead({ x, y, size, dir }: { x: number; y: number; size: number; dir: 'u' | 'd' | 'r' }) {
  const h = size * 0.55;
  const pts: [number, number][] =
    dir === 'u'
      ? [[x, y], [x - h, y + size], [x + h, y + size]]
      : dir === 'd'
        ? [[x, y], [x - h, y - size], [x + h, y - size]]
        : [[x, y], [x - size, y - h], [x - size, y + h]];
  return <polygon points={poly(pts)} fill={BLACK} />;
}

const line = (x1: number, y1: number, x2: number, y2: number, width: number, cap: 'round' | 'butt' | 'square' = 'butt', color = BLACK) => (
  <line x1={x1} y1={y1} x2={x2} y2={y2} stroke={color} stroke-width={width} stroke-linecap={cap} />
);

function drawing(sign: SignType, showText: boolean): ComponentChildren {
  switch (sign) {
    case 'STOP_OCTAGON': {
      const pts = octagonPoints(50, 50, 45);
      return (
        <>
          <polygon points={pts} fill={RED} stroke={WHITE} stroke-width={S * 0.7} stroke-linejoin="round" />
          {showText && <Label x={50} y={50} size={22} fill={WHITE}>STOP</Label>}
        </>
      );
    }
    case 'YIELD_TRIANGLE':
      return (
        <>
          <polygon points="8,14 92,14 50,90" fill={RED} />
          <polygon points={poly([[8 + S * 1.9, 22], [92 - S * 1.9, 22], [50, 77]])} fill={WHITE} />
          {showText && <Label x={50} y={36} size={13} fill={RED}>YIELD</Label>}
        </>
      );
    case 'SCHOOL_PENTAGON':
      return (
        <>
          <polygon points="50,8 90,42 78,90 22,90 10,42" fill={YELLOW} stroke={BLACK} stroke-width={S * 0.75} stroke-linejoin="round" />
          <circle cx={42} cy={42} r={6} fill={BLACK} />
          {line(42, 48, 42, 67, S * 0.9, 'round')}
          {line(42, 67, 34, 80, S * 0.75, 'round')}
          {line(42, 67, 50, 80, S * 0.75, 'round')}
          <circle cx={61} cy={48} r={4.8} fill={BLACK} />
          {line(61, 53, 61, 69, S * 0.8, 'round')}
          {line(61, 69, 56, 80, S * 0.7, 'round')}
          {line(61, 69, 67, 80, S * 0.7, 'round')}
        </>
      );
    case 'NO_PASSING_PENNANT':
      return (
        <>
          <polygon points="8,22 94,50 8,78" fill={YELLOW} stroke={BLACK} stroke-width={S * 0.75} stroke-linejoin="round" />
          {showText && (
            <>
              <Label x={36} y={39} size={8.5} fill={BLACK}>NO</Label>
              <Label x={36} y={50} size={8.5} fill={BLACK}>PASSING</Label>
              <Label x={36} y={61} size={8.5} fill={BLACK}>ZONE</Label>
            </>
          )}
        </>
      );
    case 'RAILROAD_CIRCLE': {
      const r = 44;
      const d = r * 0.66;
      return (
        <>
          <circle cx={50} cy={50} r={r} fill={YELLOW} />
          <circle cx={50} cy={50} r={r * 0.94} fill="none" stroke={BLACK} stroke-width={S * 0.75} />
          {line(50 - d, 50 - d, 50 + d, 50 + d, S * 1.1)}
          {line(50 + d, 50 - d, 50 - d, 50 + d, S * 1.1)}
          <Label x={50 - r * 0.46} y={50} size={16} fill={BLACK}>R</Label>
          <Label x={50 + r * 0.46} y={50} size={16} fill={BLACK}>R</Label>
        </>
      );
    }
    case 'RAILROAD_CROSSBUCK':
      return (
        <>
          {line(14, 14, 86, 86, S * 3.4, 'square')}
          {line(14, 14, 86, 86, S * 2.6, 'square', WHITE)}
          {showText && (
            <g transform="rotate(45 50 50)">
              <Label x={50} y={50} size={8} fill={BLACK}>RAIL   ROAD</Label>
            </g>
          )}
          {line(86, 14, 14, 86, S * 3.4, 'square')}
          {line(86, 14, 14, 86, S * 2.6, 'square', WHITE)}
          {showText && (
            <g transform="rotate(-45 50 50)">
              <Label x={50} y={50} size={8} fill={BLACK}>CROSSING</Label>
            </g>
          )}
        </>
      );
    case 'WORK_ZONE_ORANGE':
      return <Diamond fill={ORANGE} />;
    case 'WARNING_CURVE':
      return (
        <>
          <Diamond />
          <path d="M42,72 L42,54 Q42,42 59,33" fill="none" stroke={BLACK} stroke-width={S * 1.4} stroke-linecap="round" />
          <polygon points="67,29 51,27 59,42" fill={BLACK} />
        </>
      );
    case 'WARNING_MERGE':
      return (
        <>
          <Diamond />
          {line(46, 72, 46, 32, S * 1.3, 'round')}
          {line(64, 62, 46, 42, S * 1.15, 'round')}
          <polygon points="46,24 37,36 55,36" fill={BLACK} />
        </>
      );
    case 'WARNING_SLIPPERY':
      return (
        <>
          <Diamond />
          <rect x={36} y={27} width={28} height={16} rx={4} fill={BLACK} />
          <path d="M42,46 C32,56 52,62 38,74" fill="none" stroke={BLACK} stroke-width={S * 0.85} stroke-linecap="round" />
          <path d="M58,46 C48,56 68,62 54,74" fill="none" stroke={BLACK} stroke-width={S * 0.85} stroke-linecap="round" />
        </>
      );
    case 'WARNING_TWO_WAY':
      return (
        <>
          <Diamond />
          {line(39, 30, 39, 66, S * 1.1, 'round')}
          <polygon points="39,73 32,62 46,62" fill={BLACK} />
          {line(61, 34, 61, 70, S * 1.1, 'round')}
          <polygon points="61,27 54,38 68,38" fill={BLACK} />
        </>
      );
    case 'STOP_AHEAD':
      return (
        <>
          <Diamond />
          {line(50, 50, 50, 33, S * 1.2)}
          <ArrowHead x={50} y={22} size={12} dir="u" />
          <polygon points={octagonPoints(50, 64, 11)} fill={RED} />
        </>
      );
    case 'SIGNAL_AHEAD': {
      const hw = 17;
      const hh = 42;
      const lamp = hw * 0.32;
      return (
        <>
          <Diamond />
          <rect x={50 - hw / 2} y={50 - hh / 2} width={hw} height={hh} rx={3} fill={BLACK} />
          <circle cx={50} cy={37} r={lamp} fill={RED} />
          <circle cx={50} cy={50} r={lamp} fill={YELLOW} />
          <circle cx={50} cy={63} r={lamp} fill={GREEN} />
        </>
      );
    }
    case 'WARNING_RIGHT_TURN':
      return (
        <>
          <Diamond />
          {/* A sharp right angle, unlike the smooth arc of the curve sign. */}
          <path d="M40,72 L40,42 L58,42" fill="none" stroke={BLACK} stroke-width={S * 1.4} stroke-linejoin="miter" />
          <ArrowHead x={72} y={42} size={14} dir="r" />
        </>
      );
    case 'CROSS_ROAD':
      return (
        <>
          <Diamond />
          {line(50, 24, 50, 76, S * 1.7)}
          {line(24, 50, 76, 50, S * 1.7)}
        </>
      );
    case 'SIDE_ROAD':
      return (
        <>
          <Diamond />
          {line(46, 24, 46, 76, S * 1.7)}
          {line(46, 50, 74, 50, S * 1.7)}
        </>
      );
    case 'DO_NOT_ENTER': {
      const r = 36;
      return (
        <>
          <rect x={8} y={8} width={84} height={84} rx={8} fill={WHITE} stroke={BLACK} stroke-width={S * 0.6} />
          <circle cx={50} cy={50} r={r} fill={RED} />
          <rect x={50 - r * 0.7} y={50 - r * 0.16} width={r * 1.4} height={r * 0.32} fill={WHITE} />
          {showText && (
            <>
              <Label x={50} y={50 - r * 0.44} size={9.2} fill={WHITE}>DO NOT</Label>
              <Label x={50} y={50 + r * 0.44} size={9.2} fill={WHITE}>ENTER</Label>
            </>
          )}
        </>
      );
    }
    case 'REGULATORY_RECTANGLE':
      return (
        <>
          <rect x={16} y={8} width={68} height={84} rx={6} fill={WHITE} stroke={BLACK} stroke-width={S * 0.75} />
          <Label x={50} y={30} size={10} fill={BLACK}>SPEED</Label>
          <Label x={50} y={44} size={10} fill={BLACK}>LIMIT</Label>
          <Label x={50} y={67} size={22} fill={BLACK}>50</Label>
        </>
      );
    case 'GUIDE_GREEN':
      return (
        <>
          <rect x={6} y={22} width={88} height={56} rx={6} fill={GREEN} />
          <rect
            x={6 + S * 0.6}
            y={22 + S * 0.6}
            width={88 - S * 1.2}
            height={56 - S * 1.2}
            rx={4}
            fill="none"
            stroke={WHITE}
            stroke-width={S * 0.5}
          />
          <Label x={50} y={43} size={13} fill={WHITE}>EXIT 14</Label>
          <Label x={50} y={60} size={11} fill={WHITE}>RALEIGH</Label>
        </>
      );
  }
}

/**
 * A traffic sign drawn from its shape and colors. In tests the wording is hidden
 * (`showText` false) so the learner identifies the sign the way the DMV signs test asks.
 */
export function RoadSign({ sign, size = 112, showText = false }: { sign: SignType; size?: number; showText?: boolean }) {
  return (
    <svg
      class="road-sign"
      width={size}
      height={size}
      viewBox="0 0 100 100"
      role="img"
      aria-label={`Traffic sign diagram: ${SIGN_INFO[sign].shapeAndColor}`}
    >
      {drawing(sign, showText)}
    </svg>
  );
}
