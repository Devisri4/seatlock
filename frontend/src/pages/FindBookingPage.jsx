import { useState } from 'react';
import { Loader2, Search } from 'lucide-react';
import { api } from '../lib/api.js';
import TicketCard from '../components/TicketCard.jsx';
import { Card, Field, Notice, PageHeader } from '../components/ui.jsx';

/** No account: a booking is found with its reference plus the email it was made with. */
export default function FindBookingPage() {
  const [reference, setReference] = useState('');
  const [email, setEmail] = useState('');
  const [booking, setBooking] = useState(null);
  const [problem, setProblem] = useState(null);
  const [busy, setBusy] = useState(false);

  async function find(e) {
    e.preventDefault();
    setBusy(true);
    setProblem(null);
    setBooking(null);
    try {
      setBooking(await api.booking(reference.trim(), email.trim()));
    } catch (err) {
      setProblem(err.status === 404 ? 'No booking matches that reference and email.' : err.message);
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="mx-auto max-w-3xl">
      <PageHeader eyebrow="No account needed" title="Find my booking" description="Enter the booking reference from your confirmation and the email you booked with." />
      <Card className="p-6">
        <form onSubmit={find} className="grid gap-4 sm:grid-cols-[1fr_1fr_auto] sm:items-end">
          <Field id="reference" label="Booking reference" placeholder="SL-7K3PQ9XD" value={reference} onChange={(e) => setReference(e.target.value)} required />
          <Field id="find-email" label="Email" type="email" value={email} onChange={(e) => setEmail(e.target.value)} required />
          <button type="submit" disabled={busy || !reference.trim() || !email.trim()} className="btn-primary">
            {busy ? <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" /> : <Search className="h-4 w-4" aria-hidden="true" />}
            Find
          </button>
        </form>
      </Card>
      <div className="mt-6 space-y-4">
        <Notice type="error">{problem}</Notice>
        {booking && <TicketCard booking={booking} />}
      </div>
    </div>
  );
}
