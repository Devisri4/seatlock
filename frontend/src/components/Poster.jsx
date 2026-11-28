// Original poster art for each film, drawn as SVG (no copyrighted posters). The API sends a posterStyle;
// each style has its own colours and motif. Decorative only: the title is real text for screen readers.

const STARS = [
  [18, 22], [44, 60], [72, 30], [120, 18], [150, 52], [176, 28], [30, 110], [168, 96], [96, 70], [60, 140], [140, 128],
];

const STYLES = {
  monsoon: {
    from: '#0f172a', to: '#4c1d95',
    art: (
      <>
        {Array.from({ length: 22 }, (_, i) => (
          <line key={i} x1={i * 11 - 20} y1={0} x2={i * 11 + 20} y2={300} stroke={i % 3 ? '#22d3ee' : '#f472b6'} strokeOpacity="0.35" strokeWidth="1.2" />
        ))}
        {[[10, 190, 26, 110], [40, 160, 22, 140], [66, 200, 30, 100], [100, 140, 24, 160], [128, 180, 34, 120], [166, 150, 26, 150]].map(([x, y, w, h], i) => (
          <rect key={i} x={x} y={y} width={w} height={h} fill="#020617" stroke="#a855f7" strokeOpacity="0.6" />
        ))}
      </>
    ),
  },
  orbit: {
    from: '#020617', to: '#0c4a6e',
    art: (
      <>
        {STARS.map(([x, y], i) => <circle key={i} cx={x} cy={y} r={i % 3 ? 1 : 1.6} fill="#e0f2fe" opacity="0.8" />)}
        <circle cx="100" cy="135" r="52" fill="url(#planet)" />
        <ellipse cx="100" cy="135" rx="88" ry="18" fill="none" stroke="#7dd3fc" strokeWidth="3" strokeOpacity="0.8" transform="rotate(-18 100 135)" />
        <defs>
          <radialGradient id="planet" cx="35%" cy="30%">
            <stop offset="0" stopColor="#c4b5fd" />
            <stop offset="1" stopColor="#4338ca" />
          </radialGradient>
        </defs>
      </>
    ),
  },
  lighthouse: {
    from: '#111827', to: '#134e4a',
    art: (
      <>
        <polygon points="100,95 300,40 300,150" fill="#fde68a" opacity="0.18" />
        <polygon points="92,210 108,210 104,100 96,100" fill="#f8fafc" />
        <rect x="93" y="88" width="14" height="14" fill="#fbbf24" />
        {[0, 1, 2].map((i) => (
          <path key={i} d={`M0 ${222 + i * 14} Q 50 ${212 + i * 14} 100 ${222 + i * 14} T 200 ${222 + i * 14}`} stroke="#5eead4" strokeOpacity={0.5 - i * 0.12} fill="none" strokeWidth="2" />
        ))}
      </>
    ),
  },
  chai: {
    from: '#431407', to: '#c2410c',
    art: (
      <>
        <path d="M62 150 h76 v40 a38 38 0 0 1 -76 0 z" fill="#fff7ed" opacity="0.92" />
        <path d="M138 162 a14 14 0 0 1 0 26" stroke="#fff7ed" strokeWidth="5" fill="none" opacity="0.92" />
        {[78, 100, 122].map((x, i) => (
          <path key={i} d={`M${x} 140 c -10 -16 10 -24 0 -40 c -10 -16 10 -24 0 -40`} stroke="#fed7aa" strokeWidth="3" fill="none" opacity="0.7" />
        ))}
      </>
    ),
  },
  raga: {
    from: '#1e1b4b', to: '#9d174d',
    art: (
      <>
        {[30, 50, 70, 90, 110].map((r, i) => (
          <circle key={r} cx="100" cy="130" r={r} fill="none" stroke={i % 2 ? '#f9a8d4' : '#c4b5fd'} strokeOpacity={0.7 - i * 0.12} strokeWidth="2" />
        ))}
        <circle cx="100" cy="130" r="10" fill="#fdf2f8" />
      </>
    ),
  },
  hampi: {
    from: '#451a03', to: '#b45309',
    art: (
      <>
        <circle cx="140" cy="80" r="34" fill="#fde047" opacity="0.85" />
        {[20, 70, 120].map((x) => (
          <path key={x} d={`M${x} 230 v-60 a30 30 0 0 1 60 0 v60 h-12 v-56 a18 18 0 0 0 -36 0 v56 z`} fill="#1c0a00" opacity="0.85" />
        ))}
      </>
    ),
  },
  kites: {
    from: '#0c4a6e', to: '#0891b2',
    art: (
      <>
        {[[60, 80, '#f472b6'], [130, 60, '#facc15'], [110, 140, '#a78bfa']].map(([x, y, c], i) => (
          <g key={i}>
            <polygon points={`${x},${y - 22} ${x + 16},${y} ${x},${y + 26} ${x - 16},${y}`} fill={c} opacity="0.9" />
            <path d={`M${x} ${y + 26} q 10 30 -6 60 t 4 70`} stroke="#e0f2fe" strokeOpacity="0.6" fill="none" />
          </g>
        ))}
      </>
    ),
  },
  veil: {
    from: '#09090b', to: '#7f1d1d',
    art: (
      <>
        {Array.from({ length: 10 }, (_, i) => (
          <line key={`h${i}`} x1="0" y1={i * 30} x2="200" y2={i * 30} stroke="#fca5a5" strokeOpacity="0.12" />
        ))}
        {Array.from({ length: 7 }, (_, i) => (
          <line key={`v${i}`} x1={i * 33} y1="0" x2={i * 33} y2="300" stroke="#fca5a5" strokeOpacity="0.12" />
        ))}
        <path d="M40 130 Q100 80 160 130 Q100 180 40 130 z" fill="none" stroke="#f87171" strokeWidth="3" />
        <circle cx="100" cy="130" r="16" fill="#f87171" />
      </>
    ),
  },
};

export default function Poster({ style, title, certificate, className = '', showTitle = true }) {
  const look = STYLES[style] ?? STYLES.orbit;
  const gradientId = `bg-${style ?? 'default'}`;
  return (
    <div className={`relative isolate overflow-hidden bg-ink-800 ${className}`}>
      <svg viewBox="0 0 200 300" preserveAspectRatio="xMidYMid slice" className="absolute inset-0 h-full w-full" aria-hidden="true">
        <defs>
          <linearGradient id={gradientId} x1="0" y1="0" x2="1" y2="1">
            <stop offset="0" stopColor={look.from} />
            <stop offset="1" stopColor={look.to} />
          </linearGradient>
        </defs>
        <rect width="200" height="300" fill={`url(#${gradientId})`} />
        {look.art}
      </svg>
      <div className="absolute inset-x-0 bottom-0 h-1/2 bg-gradient-to-t from-black/85 via-black/40 to-transparent" aria-hidden="true" />
      {certificate && (
        <span className="absolute left-3 top-3 rounded bg-black/60 px-1.5 py-0.5 text-[10px] font-bold tracking-wider text-white ring-1 ring-white/20">
          {certificate}
        </span>
      )}
      {showTitle && (
        <p className="absolute inset-x-0 bottom-0 p-4 font-display text-lg font-bold leading-tight text-white drop-shadow sm:text-xl" aria-hidden="true">
          {title}
        </p>
      )}
    </div>
  );
}
