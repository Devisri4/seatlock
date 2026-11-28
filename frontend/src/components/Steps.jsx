import { Check } from 'lucide-react';

const STEPS = ['Seats', 'Details', 'Payment', 'Ticket'];

/** Where the guest is in the booking flow. */
export default function Steps({ current }) {
  const index = STEPS.indexOf(current);
  return (
    <ol className="no-print mb-8 flex items-center gap-2 text-xs font-medium sm:gap-3 sm:text-sm" aria-label="Booking steps">
      {STEPS.map((step, i) => {
        const done = i < index;
        const active = i === index;
        return (
          <li key={step} className="flex items-center gap-2 sm:gap-3" aria-current={active ? 'step' : undefined}>
            <span
              className={`flex h-6 w-6 items-center justify-center rounded-full text-[11px] font-bold ${
                done ? 'bg-emerald-500 text-white' : active ? 'bg-gradient-to-br from-brand-500 to-accent-500 text-white' : 'bg-ink-700 text-gray-500'
              }`}
            >
              {done ? <Check className="h-3.5 w-3.5" aria-hidden="true" /> : i + 1}
            </span>
            <span className={active ? 'text-white' : done ? 'text-gray-300' : 'text-gray-500'}>{step}</span>
            {i < STEPS.length - 1 && <span className="h-px w-4 bg-ink-500 sm:w-8" aria-hidden="true" />}
          </li>
        );
      })}
    </ol>
  );
}
