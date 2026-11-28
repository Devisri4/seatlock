import { money } from '../lib/format.js';

/** How a seat looks; the legend under the map uses the same colours. */
const LOOK = {
  available: 'border-seat-available/70 bg-seat-available/10 text-emerald-200 hover:bg-seat-available/25 cursor-pointer',
  selected: 'border-seat-selected bg-seat-selected text-white shadow-[0_0_12px_rgba(59,130,246,0.6)] cursor-pointer',
  locked: 'border-seat-locked/70 bg-seat-locked/20 text-amber-200 cursor-not-allowed',
  booked: 'border-seat-booked/60 bg-seat-booked/25 text-red-200 cursor-not-allowed',
  unavailable: 'border-seat-unavailable bg-seat-unavailable/30 text-gray-500 cursor-not-allowed',
};

const SPOKEN = {
  available: 'available',
  selected: 'selected, click to unselect',
  locked: 'locked by another customer',
  booked: 'booked',
  unavailable: 'unavailable',
};

const TYPE_NAME = { STANDARD: 'Standard', PREMIUM: 'Premium', RECLINER: 'Recliner' };

export const LEGEND = [
  { kind: 'available', label: 'Available' },
  { kind: 'selected', label: 'Selected' },
  { kind: 'locked', label: 'Locked by others' },
  { kind: 'booked', label: 'Booked' },
];

/** The seat's state for this visitor. Seats this guest locked count as their selection. */
export function seatKind(seat, selected) {
  if (seat.status === 'SOLD') return 'booked';
  if (selected.has(seat.id)) return 'selected';
  if (seat.status === 'HELD' && !seat.heldByYou) return 'locked';
  return 'available';
}

/**
 * The seat map: rows A..J from the screen, an aisle in the middle, recliners drawn wider.
 * Only available and selected seats can be clicked; the page decides what a click does.
 */
export default function SeatMap({ rows, selected, onToggle, disabled = false }) {
  return (
    <div className="overflow-x-auto pb-2">
      <div className="mx-auto w-max min-w-full">
        <div className="mx-auto mb-10 max-w-lg" aria-hidden="true">
          <div className="h-2 rounded-[100%] bg-gradient-to-r from-transparent via-accent-300 to-transparent shadow-[0_8px_30px_rgba(56,189,248,0.45)]" />
          <p className="mt-3 text-center text-[11px] font-semibold uppercase tracking-[0.4em] text-gray-500">Screen this way</p>
        </div>

        <div className="space-y-2">
          {rows.map((row) => (
            <div key={row.label} className="flex items-center justify-center gap-2 sm:gap-3">
              <span className="w-4 text-center text-xs font-semibold text-gray-500">{row.label}</span>
              <div className="flex gap-1 sm:gap-1.5">
                {row.seats.map((seat, index) => {
                  const kind = seatKind(seat, selected);
                  const clickable = !disabled && (kind === 'available' || kind === 'selected');
                  const aisle = index === Math.floor(row.seats.length / 2) - 1;
                  const wide = seat.seatType === 'RECLINER';
                  return (
                    <button
                      key={seat.id}
                      type="button"
                      disabled={!clickable}
                      onClick={() => onToggle(seat, row.label)}
                      aria-label={`Seat ${row.label}${seat.number}, ${TYPE_NAME[seat.seatType] ?? 'Standard'}, ${money(seat.pricePaise)}, ${SPOKEN[kind]}`}
                      aria-pressed={kind === 'selected'}
                      title={`${row.label}${seat.number} · ${TYPE_NAME[seat.seatType] ?? 'Standard'} · ${money(seat.pricePaise)}`}
                      className={`flex h-7 items-center justify-center rounded-t-lg rounded-b border text-[10px] font-semibold transition sm:h-8 sm:text-xs ${
                        wide ? 'w-10 sm:w-12' : 'w-7 sm:w-8'
                      } ${LOOK[kind]} ${aisle ? 'mr-4 sm:mr-6' : ''}`}
                    >
                      {seat.number}
                    </button>
                  );
                })}
              </div>
              <span className="w-4 text-center text-xs font-semibold text-gray-500">{row.label}</span>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}

export function SeatLegend() {
  return (
    <ul className="flex flex-wrap gap-x-5 gap-y-2 text-sm text-gray-400" aria-label="Seat colours">
      {LEGEND.map(({ kind, label }) => (
        <li key={kind} className="flex items-center gap-2">
          <span className={`h-4 w-4 rounded-t-md rounded-b-sm border ${LOOK[kind].replace(/cursor-\S+|hover:\S+|shadow-\S+/g, '')}`} aria-hidden="true" />
          {label}
        </li>
      ))}
    </ul>
  );
}

/** "Recliner ₹400 · Premium ₹250 · Standard ₹180" from the seats themselves. */
export function priceList(rows) {
  const prices = new Map();
  rows.forEach((row) => row.seats.forEach((s) => prices.set(s.seatType ?? 'STANDARD', s.pricePaise)));
  return ['RECLINER', 'PREMIUM', 'STANDARD']
    .filter((type) => prices.has(type))
    .map((type) => ({ type: TYPE_NAME[type], price: money(prices.get(type)) }));
}
