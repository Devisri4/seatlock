import { Link } from 'react-router-dom';
import { RefreshCw, Ticket } from 'lucide-react';
import { api } from '../lib/api.js';
import { useLoad } from '../lib/useLoad.js';
import TicketCard from '../components/TicketCard.jsx';
import { EmptyState, PageHeader, Skeleton } from '../components/ui.jsx';

export default function MyBookingsPage() {
  const { data: bookings, error, reload } = useLoad(() => api.myBookings(), []);

  return (
    <div className="mx-auto max-w-4xl">
      <PageHeader
        eyebrow="Your tickets"
        title="My bookings"
        description="Bookings made in this browser. On another device, use Find booking with your reference and email."
      />

      {error ? (
        <EmptyState
          icon={Ticket}
          title="Couldn't load your bookings"
          text={error.message}
          action={<button type="button" onClick={reload} className="btn-secondary"><RefreshCw className="h-4 w-4" aria-hidden="true" /> Try again</button>}
        />
      ) : bookings === null ? (
        <div className="space-y-4" role="status" aria-label="Loading bookings">
          <Skeleton className="h-40 w-full rounded-2xl" />
          <Skeleton className="h-40 w-full rounded-2xl" />
        </div>
      ) : bookings.length === 0 ? (
        <EmptyState icon={Ticket} title="No bookings yet" text="When you book seats, your tickets show up here." action={<Link to="/" className="btn-primary">Browse movies</Link>} />
      ) : (
        <div className="space-y-4">
          {bookings.map((booking) => (
            <Link key={booking.reference} to={`/bookings/${booking.reference}`} className="block rounded-2xl transition hover:ring-1 hover:ring-brand-400/50">
              <TicketCard booking={booking} showQr={false} />
            </Link>
          ))}
        </div>
      )}
    </div>
  );
}
