import { Clapperboard } from 'lucide-react';

export default function Logo() {
  return (
    <span className="flex items-center gap-2.5">
      <span className="flex h-9 w-9 items-center justify-center rounded-xl bg-gradient-to-br from-brand-500 to-accent-500 text-white shadow-glow">
        <Clapperboard className="h-5 w-5" aria-hidden="true" />
      </span>
      <span className="font-display text-lg font-bold tracking-tight text-white">
        Seat<span className="bg-gradient-to-r from-brand-300 to-accent-300 bg-clip-text text-transparent">Lock</span>
      </span>
    </span>
  );
}
