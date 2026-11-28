import { CalendarDays, MapPin } from 'lucide-react';
import { ticketQrUrl } from '../lib/api.js';
import { money, showTime } from '../lib/format.js';
import Poster from './Poster.jsx';
import { Badge } from './ui.jsx';

const STATUS = {
  CONFIRMED: { tone: 'green', label: 'Confirmed' },
  PENDING: { tone: 'amber', label: 'Waiting for payment' },
  EXPIRED: { tone: 'neutral', label: 'Expired' },
  CANCELLED: { tone: 'neutral', label: 'Cancelled' },
  FAILED: { tone: 'red', label: 'Failed' },
  REFUND_PENDING: { tone: 'amber', label: 'Refund in progress' },
  REFUNDED: { tone: 'accent', label: 'Refunded' },
};

export function StatusBadge({ status }) {
  const { tone, label } = STATUS[status] ?? { tone: 'neutral', label: status };
  return <Badge tone={tone}>{label}</Badge>;
}

/**
 * A booking as a cinema ticket: poster strip, film and seats, and a tear-off stub with the QR code when confirmed.
 * Works for the booking API's view and for the public ticket view (which has no contact details).
 */
export default function TicketCard({ booking, ticketReference = booking.ticketReference, showQr = true }) {
  const reference = booking.reference ?? booking.bookingReference;
  const confirmed = booking.status === 'CONFIRMED';
  return (
    <article className="card flex flex-col overflow-hidden sm:flex-row" aria-label={`Booking ${reference} for ${booking.showTitle}`}>
      <Poster style={booking.posterStyle} title={booking.showTitle} showTitle={false} className="h-28 w-full shrink-0 sm:h-auto sm:w-28" />
      <div className="flex-1 p-5 sm:p-6">
        <div className="flex items-start justify-between gap-3">
          <h3 className="text-lg font-semibold text-white">{booking.showTitle}</h3>
          <StatusBadge status={booking.status} />
        </div>
        <p className="mt-3 flex items-center gap-2 text-sm text-gray-400">
          <CalendarDays className="h-4 w-4 text-gray-500" aria-hidden="true" />
          {showTime(booking.startsAt)}
        </p>
        <p className="mt-1.5 flex items-center gap-2 text-sm text-gray-400">
          <MapPin className="h-4 w-4 text-gray-500" aria-hidden="true" />
          {booking.venue}
        </p>
        <ul className="mt-4 flex flex-wrap gap-2" aria-label="Seats">
          {booking.seats.map((seat) => (
            <li key={seat} className="rounded-md bg-seat-selected/15 px-2.5 py-1 text-sm font-semibold text-blue-200 ring-1 ring-inset ring-seat-selected/30">
              {seat}
            </li>
          ))}
        </ul>
      </div>
      <div className="flex items-center justify-between gap-4 border-t-2 border-dashed border-ink-500 bg-ink-900 px-5 py-4 sm:w-48 sm:flex-col sm:items-start sm:justify-center sm:border-l-2 sm:border-t-0">
        {confirmed && showQr && ticketReference ? (
          <img src={ticketQrUrl(ticketReference)} alt={`QR code for ticket ${ticketReference}`} className="h-24 w-24 rounded-lg bg-white p-1 sm:h-28 sm:w-28" />
        ) : null}
        <div>
          <p className="text-[11px] uppercase tracking-wider text-gray-500">Booking</p>
          <p className="font-mono text-sm font-semibold text-white">{reference}</p>
          <p className="mt-2 text-[11px] uppercase tracking-wider text-gray-500">Total</p>
          <p className="text-lg font-bold text-white">{money(booking.totalPaise)}</p>
        </div>
      </div>
    </article>
  );
}
