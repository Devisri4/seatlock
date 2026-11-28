import { Link, NavLink } from 'react-router-dom';
import { Film, Search, Ticket } from 'lucide-react';
import ApiStatus from './ApiStatus.jsx';
import Logo from './Logo.jsx';

const LINKS = [
  { to: '/', label: 'Movies', icon: Film },
  { to: '/find', label: 'Find booking', icon: Search },
  { to: '/bookings', label: 'My bookings', icon: Ticket },
];

const linkClass = ({ isActive }) =>
  `inline-flex items-center gap-2 rounded-lg px-3 py-2 text-sm font-medium transition ${
    isActive ? 'bg-ink-700 text-white' : 'text-gray-400 hover:bg-ink-800 hover:text-white'
  }`;

export default function Navbar() {
  return (
    <header className="no-print sticky top-0 z-40 border-b border-ink-600/80 bg-ink/80 backdrop-blur-md">
      <div className="page-container flex h-16 items-center gap-3 sm:gap-6">
        <Link to="/" aria-label="SeatLock home" className="shrink-0 rounded-lg">
          <Logo />
        </Link>
        <nav className="flex items-center gap-0.5 sm:gap-1" aria-label="Main">
          {LINKS.map(({ to, label, icon: Icon }) => (
            <NavLink key={to} to={to} end className={linkClass} title={label}>
              <Icon className="h-4 w-4" aria-hidden="true" />
              <span className="hidden md:inline">{label}</span>
            </NavLink>
          ))}
        </nav>
        <div className="ml-auto hidden sm:block">
          <ApiStatus />
        </div>
      </div>
    </header>
  );
}
