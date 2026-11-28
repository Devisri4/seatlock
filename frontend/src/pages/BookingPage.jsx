import { Link, useLocation, useParams } from 'react-router-dom';
import { CircleCheck, Hourglass, Printer, ReceiptText, RotateCcw, SearchX, Ticket, TimerOff } from 'lucide-react';
import { api } from '../lib/api.js';
import { useLoad } from '../lib/useLoad.js';
import Steps from '../components/Steps.jsx';
import TicketCard from '../components/TicketCard.jsx';
import { EmptyState, Notice, Skeleton } from '../components/ui.jsx';

const HEADLINES = {
  CONFIRMED: { icon: CircleCheck, color: 'text-emerald-300', title: "You're going!", text: 'Your seats are booked. Show the QR code at the cinema.' },
  PENDING: { icon: Hourglass, color: 'text-amber-300', title: 'Waiting for payment', text: 'Your seats are held until the timer runs out.' },
  EXPIRED: { icon: TimerOff, color: 'text-gray-400', title: 'This booking expired', text: 'It was not paid within 5 minutes, so the seats were released. Nothing was charged.' },
  CANCELLED: { icon: RotateCcw, color: 'text-gray-400', title: 'Booking cancelled', text: 'The seats were released. Nothing was charged.' },
  FAILED: { icon: TimerOff, color: 'text-red-300', title: 'Payment failed', text: 'Nothing was charged.' },
  REFUND_PENDING: { icon: ReceiptText, color: 'text-amber-300', title: 'Refund in progress', text: 'Your payment arrived after the seats were released, so it is being refunded in full.' },
  REFUNDED: { icon: ReceiptText, color: 'text-accent-300', title: 'Payment refunded', text: 'Your payment arrived after the seats were released, so it was refunded in full.' },
};

/** Step 4: the result. Confirmed bookings show the ticket; every other state explains what happened. */
export default function BookingPage() {
  const { reference } = useParams();
  const { state } = useLocation();
  const { data: booking, error } = useLoad(() => api.booking(reference), [reference]);

  if (error) {
    return (
      <EmptyState
        icon={SearchX}
        title="Booking not found"
        text="Bookings open in the browser they were made in. Elsewhere, find yours with its reference and email."
        action={<Link to="/find" className="btn-primary">Find my booking</Link>}
      />
    );
  }
  if (!booking) {
    return <Skeleton className="h-64 w-full rounded-2xl" />;
  }

  const headline = HEADLINES[booking.status] ?? HEADLINES.CONFIRMED;
  const Icon = headline.icon;
  const confirmed = booking.status === 'CONFIRMED';

  return (
    <div className="mx-auto max-w-3xl">
      {confirmed && <Steps current="Ticket" />}
      <div className="no-print text-center">
        <Icon className={`mx-auto h-12 w-12 ${headline.color}`} aria-hidden="true" />
        <h1 className="mt-4 text-3xl font-bold text-white sm:text-4xl">{headline.title}</h1>
        <p className="mx-auto mt-2 max-w-md text-gray-400">{headline.text}</p>
        {state?.message && !confirmed && (
          <div className="mx-auto mt-4 max-w-md text-left">
            <Notice type="info">{state.message}</Notice>
          </div>
        )}
      </div>

      <div className="mt-8">
        <TicketCard booking={booking} />
      </div>

      {booking.customerName && (
        <p className="mt-4 text-center text-sm text-gray-500">
          Booked by {booking.customerName} · {booking.customerEmail}
        </p>
      )}

      <div className="no-print mt-8 flex flex-wrap justify-center gap-3">
        {confirmed && (
          <>
            <button type="button" onClick={() => window.print()} className="btn-secondary">
              <Printer className="h-4 w-4" aria-hidden="true" /> Print ticket
            </button>
            {booking.ticketReference && (
              <Link to={`/tickets/${booking.ticketReference}`} className="btn-secondary">
                <Ticket className="h-4 w-4" aria-hidden="true" /> Open ticket
              </Link>
            )}
          </>
        )}
        {booking.status === 'PENDING' && (
          <Link to={`/shows/${booking.showId}/checkout`} className="btn-primary">Continue to payment</Link>
        )}
        <Link to="/bookings" className="btn-ghost">My bookings</Link>
        <Link to="/" className="btn-ghost">Book more</Link>
      </div>
    </div>
  );
}
