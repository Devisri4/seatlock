import { useEffect, useState } from 'react';
import { Clock } from 'lucide-react';
import { countdown } from '../lib/format.js';

const LOCK_MS = 5 * 60 * 1000;

/**
 * Countdown to the end of the seat lock. The server decides when a lock really ends; this only tells the guest how
 * long they have. Calls onExpire once when it reaches zero.
 */
export default function LockTimer({ expiresAt, onExpire, label = 'Seats locked for you' }) {
  const [now, setNow] = useState(() => Date.now());

  useEffect(() => {
    const tick = setInterval(() => setNow(Date.now()), 1000);
    return () => clearInterval(tick);
  }, []);

  const left = expiresAt - now;
  const over = left <= 0;
  useEffect(() => {
    if (over) onExpire?.();
    // fire once, when the time runs out
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [over]);

  const urgent = left < 60 * 1000;
  const percent = Math.max(0, Math.min(100, (left / LOCK_MS) * 100));

  return (
    <div className={`rounded-xl border p-4 ${urgent ? 'border-red-500/40 bg-red-500/10' : 'border-accent-400/30 bg-accent-500/10'}`}>
      <div className="flex items-center justify-between">
        <span className={`flex items-center gap-2 text-sm font-medium ${urgent ? 'text-red-200' : 'text-accent-100'}`}>
          <Clock className="h-4 w-4" aria-hidden="true" />
          {label}
        </span>
        <span className={`font-mono text-lg font-bold tabular-nums ${urgent ? 'text-red-200' : 'text-white'}`} role="timer">
          {countdown(left)}
        </span>
      </div>
      <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-ink-700">
        <div
          className={`h-full rounded-full transition-[width] duration-1000 ease-linear ${urgent ? 'bg-red-400' : 'bg-gradient-to-r from-brand-500 to-accent-400'}`}
          style={{ width: `${percent}%` }}
        />
      </div>
    </div>
  );
}
