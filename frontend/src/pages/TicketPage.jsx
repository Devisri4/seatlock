import { Link, useParams } from 'react-router-dom';
import { CalendarDays, MapPin, Printer, SearchX } from 'lucide-react';
import { api, ticketQrUrl } from '../lib/api.js';
import { money, showTime } from '../lib/format.js';
import { useLoad } from '../lib/useLoad.js';
import Poster from '../components/Poster.jsx';
import { StatusBadge } from '../components/TicketCard.jsx';
import { EmptyState, Skeleton } from '../components/ui.jsx';

/** The public ticket the QR code points to: everything needed at the door, no email or phone number. */
export default function TicketPage() {
  const { ticketReference } = useParams();
  const { data: ticket, error } = useLoad(() => api.ticket(ticketReference), [ticketReference]);

  if (error) {
    return <EmptyState icon={SearchX} title="Ticket not found" text="Check the link or the QR code." action={<Link to="/" className="btn-secondary">Home</Link>} />;
  }
  if (!ticket) {
    return <Skeleton className="mx-auto h-[32rem] w-full max-w-md rounded-3xl" />;
  }

  return (
    <div className="mx-auto max-w-md">
      <article className="card overflow-hidden" aria-label={`Ticket ${ticket.ticketReference}`}>
        <Poster style={ticket.posterStyle} title={ticket.showTitle} className="h-40" />
        <div className="space-y-4 p-6">
          <div className="flex items-start justify-between gap-3">
            <h1 className="text-2xl font-bold text-white">{ticket.showTitle}</h1>
            <StatusBadge status={ticket.status} />
          </div>
          <p className="flex items-center gap-2 text-sm text-gray-300"><CalendarDays className="h-4 w-4 text-gray-500" aria-hidden="true" />{showTime(ticket.startsAt)}</p>
          <p className="flex items-center gap-2 text-sm text-gray-300"><MapPin className="h-4 w-4 text-gray-500" aria-hidden="true" />{ticket.venue}</p>
          <div className="flex flex-wrap gap-2">
            {ticket.seats.map((s) => (
              <span key={s} className="rounded-md bg-seat-selected/15 px-3 py-1 font-semibold text-blue-200 ring-1 ring-inset ring-seat-selected/30">{s}</span>
            ))}
          </div>
        </div>
        <div className="flex flex-col items-center gap-3 border-t-2 border-dashed border-ink-500 bg-ink-900 p-6">
          {ticket.status === 'CONFIRMED' && (
            <img src={ticketQrUrl(ticket.ticketReference)} alt={`QR code for ticket ${ticket.ticketReference}`} className="h-44 w-44 rounded-xl bg-white p-2" />
          )}
          <p className="font-mono text-sm font-semibold tracking-wider text-white">{ticket.ticketReference}</p>
          <p className="text-xs text-gray-500">
            {ticket.holderName ? `${ticket.holderName} · ` : ''}Booking {ticket.bookingReference} · {money(ticket.totalPaise)}
          </p>
        </div>
      </article>
      <div className="no-print mt-6 flex justify-center">
        <button type="button" onClick={() => window.print()} className="btn-secondary">
          <Printer className="h-4 w-4" aria-hidden="true" /> Print
        </button>
      </div>
    </div>
  );
}
