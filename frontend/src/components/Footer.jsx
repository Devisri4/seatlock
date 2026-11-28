import { Github, ShieldCheck } from 'lucide-react';
import Logo from './Logo.jsx';

export default function Footer() {
  return (
    <footer className="no-print border-t border-ink-600 bg-ink-900">
      <div className="page-container flex flex-col gap-6 py-10 md:flex-row md:items-center md:justify-between">
        <div className="max-w-md">
          <Logo />
          <p className="mt-3 text-sm text-gray-400">
            A movie-booking demo built around one hard problem: many people click the same seat at the same moment,
            and exactly one of them gets it.
          </p>
          <p className="mt-3 flex items-center gap-2 text-xs text-gray-500">
            <ShieldCheck className="h-4 w-4 text-emerald-400" aria-hidden="true" />
            Payments run in Razorpay test mode. No real money is charged.
          </p>
        </div>
        <a href="https://github.com/Devisri4/seatlock" className="inline-flex items-center gap-2 text-sm font-medium text-gray-400 transition hover:text-white">
          <Github className="h-4 w-4" aria-hidden="true" />
          Source on GitHub
        </a>
      </div>
    </footer>
  );
}
