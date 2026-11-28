import { useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, CreditCard, Loader2, Lock, ShieldCheck, TimerOff, X } from 'lucide-react';
import { api } from '../lib/api.js';
import { money, showTime } from '../lib/format.js';
import { payWithRazorpay } from '../lib/payment.js';
import { useLoad } from '../lib/useLoad.js';
import { uuid } from '../lib/uuid.js';
import LockTimer from '../components/LockTimer.jsx';
import Steps from '../components/Steps.jsx';
import { Card, EmptyState, Field, Notice, Skeleton } from '../components/ui.jsx';

const NAME = /^[\p{L} .'-]{2,80}$/u;
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE = /^\+?[0-9][0-9 -]{6,18}$/;

/** Same seats, same checkout: reloading or double-clicking reuses the key, so the server never books twice. */
function checkoutKey(showId, seatIds) {
  const slot = `seatlock.checkout.${showId}.${[...seatIds].sort((a, b) => a - b).join('-')}`;
  try {
    const existing = window.sessionStorage.getItem(slot);
    if (existing) return existing;
    const key = uuid();
    window.sessionStorage.setItem(slot, key);
    return key;
  } catch {
    return uuid();
  }
}

export function validate(form) {
  const errors = {};
  if (!NAME.test(form.name.trim())) errors.name = 'Enter your name (letters only).';
  if (!EMAIL.test(form.email.trim())) errors.email = 'Enter a valid email address.';
  if (!PHONE.test(form.phone.trim())) errors.phone = 'Enter a valid phone number.';
  return errors;
}

/** Step 2 and 3: details, then payment. The seats stay locked while the timer runs. */
export default function CheckoutPage() {
  const { showId } = useParams();
  const navigate = useNavigate();
  const { data, error } = useLoad(async () => {
    const [show, holds] = await Promise.all([api.show(showId), api.myHolds(showId)]);
    return { show, holds };
  }, [showId]);
  const [form, setForm] = useState({ name: '', email: '', phone: '' });
  const [errors, setErrors] = useState({});
  const [busy, setBusy] = useState(false);
  const [problem, setProblem] = useState(null);
  const [checkout, setCheckout] = useState(null); // { booking, payment } once created
  const [demoOpen, setDemoOpen] = useState(false);
  const [expired, setExpired] = useState(false);

  const seats = useMemo(() => {
    if (!data) return [];
    const held = new Map(data.holds.map((h) => [h.seatId, Date.parse(h.expiresAt)]));
    return data.show.rows.flatMap((row) =>
      row.seats.filter((s) => held.has(s.id)).map((s) => ({ ...s, label: `${row.label}${s.number}`, expiresAt: held.get(s.id) })),
    );
  }, [data]);
  const total = seats.reduce((sum, s) => sum + s.pricePaise, 0);
  const lockEnds = checkout?.booking?.expiresAt ? Date.parse(checkout.booking.expiresAt) : Math.min(...seats.map((s) => s.expiresAt));

  function update(field) {
    return (e) => {
      setForm((f) => ({ ...f, [field]: e.target.value }));
      setErrors((errs) => ({ ...errs, [field]: undefined }));
    };
  }

  async function finish(result) {
    if (['CONFIRMED', 'ALREADY_CONFIRMED', 'REFUNDED', 'REFUND_PENDING'].includes(result.outcome)) {
      navigate(`/bookings/${result.booking.reference}`, { state: { message: result.message, outcome: result.outcome } });
      return;
    }
    setProblem(result.message);
  }

  async function pay(current) {
    if (current.payment.gateway === 'SIMULATED') {
      setDemoOpen(true);
      return;
    }
    const paid = await payWithRazorpay(current.payment, current.booking);
    if (!paid) {
      setProblem('Payment window closed. Your seats are still locked, so you can try again.');
      return;
    }
    await finish(await api.verifyPayment(paid.orderId, paid.paymentId, paid.signature));
  }

  async function submit(e) {
    e.preventDefault();
    const found = validate(form);
    setErrors(found);
    if (Object.keys(found).length > 0) return;
    setBusy(true);
    setProblem(null);
    try {
      const current =
        checkout ??
        (await api.checkout(
          { showId: Number(showId), seatIds: seats.map((s) => s.id), name: form.name.trim(), email: form.email.trim(), phone: form.phone.trim() },
          checkoutKey(showId, seats.map((s) => s.id)),
        ));
      setCheckout(current);
      await pay(current);
    } catch (err) {
      setProblem(err.status === 0 ? `${err.message} Retrying is safe: you won't be charged twice.` : err.message);
    } finally {
      setBusy(false);
    }
  }

  async function demoPay(outcome) {
    setDemoOpen(false);
    setBusy(true);
    try {
      await finish(await api.simulatePayment(checkout.booking.reference, outcome));
    } catch (err) {
      setProblem(err.message);
    } finally {
      setBusy(false);
    }
  }

  async function cancel() {
    try {
      if (checkout) await api.cancelBooking(checkout.booking.reference);
      else await api.releaseLocks(showId);
    } catch {
      // the lock or booking may already have ended; going back is what matters
    }
    navigate(`/shows/${showId}`);
  }

  if (error) {
    return <EmptyState icon={TimerOff} title="Couldn't load checkout" text={error.message} action={<Link to="/" className="btn-secondary">All movies</Link>} />;
  }
  if (!data) {
    return (
      <div className="grid gap-6 lg:grid-cols-[1fr_380px]" role="status" aria-label="Loading checkout">
        <Skeleton className="h-96 rounded-2xl" />
        <Skeleton className="h-72 rounded-2xl" />
      </div>
    );
  }
  if (seats.length === 0 || expired) {
    return (
      <EmptyState
        icon={TimerOff}
        title="Your seat lock has ended"
        text="Seats are locked for 5 minutes. They may still be free, so pick them again."
        action={<Link to={`/shows/${showId}`} className="btn-primary">Choose seats</Link>}
      />
    );
  }

  const { show } = data;
  return (
    <>
      <Steps current={checkout ? 'Payment' : 'Details'} />
      <Link to={`/shows/${showId}`} className="mb-6 inline-flex items-center gap-1.5 text-sm font-medium text-gray-400 hover:text-white">
        <ArrowLeft className="h-4 w-4" aria-hidden="true" /> Change seats
      </Link>

      <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_380px]">
        <Card className="p-6 sm:p-8">
          <h1 className="text-2xl font-bold text-white">Your details</h1>
          <p className="mt-1 text-sm text-gray-400">No account needed. We use these only for your ticket.</p>
          <form onSubmit={submit} noValidate className="mt-6 space-y-5">
            <Field id="name" label="Full name" autoComplete="name" value={form.name} onChange={update('name')} error={errors.name} disabled={Boolean(checkout)} />
            <Field id="email" label="Email" type="email" autoComplete="email" value={form.email} onChange={update('email')} error={errors.email}
              hint="Use it with your booking reference to find your booking later." disabled={Boolean(checkout)} />
            <Field id="phone" label="Phone" type="tel" autoComplete="tel" value={form.phone} onChange={update('phone')} error={errors.phone} disabled={Boolean(checkout)} />

            <Notice type="error">{problem}</Notice>

            <button type="submit" disabled={busy} className="btn-primary w-full py-3.5">
              {busy ? <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" /> : <CreditCard className="h-4 w-4" aria-hidden="true" />}
              {busy ? 'Working…' : `Pay ${money(total)}`}
            </button>
            <p className="flex items-center justify-center gap-2 text-xs text-gray-500">
              <ShieldCheck className="h-4 w-4 text-emerald-400" aria-hidden="true" />
              Test mode: no real money is charged.
            </p>
          </form>
        </Card>

        <div className="space-y-4 lg:sticky lg:top-24">
          <LockTimer expiresAt={lockEnds} onExpire={() => setExpired(true)} />
          <Card className="p-5 sm:p-6">
            <p className="eyebrow">Order summary</p>
            <h2 className="mt-2 text-lg font-semibold text-white">{show.movie?.title ?? show.title}</h2>
            <p className="mt-1 text-sm text-gray-400">{showTime(show.startsAt)}</p>
            <p className="text-sm text-gray-400">{show.cinema ? `${show.cinema.name} · ${show.screen}` : show.venue}</p>
            <ul className="mt-4 divide-y divide-ink-600 rounded-xl border border-ink-600" aria-label="Seats">
              {seats.map((s) => (
                <li key={s.id} className="flex justify-between px-4 py-2.5 text-sm">
                  <span className="font-medium text-gray-200">Seat {s.label}</span>
                  <span className="text-gray-400">{money(s.pricePaise)}</span>
                </li>
              ))}
            </ul>
            <div className="mt-4 flex items-baseline justify-between">
              <span className="text-sm text-gray-400">Total</span>
              <span className="font-display text-2xl font-bold text-white">{money(total)}</span>
            </div>
            <button type="button" onClick={cancel} className="btn-ghost mt-4 w-full text-sm">
              Cancel and release seats
            </button>
          </Card>
        </div>
      </div>

      {demoOpen && <DemoPayment amount={money(total)} onPay={() => demoPay('SUCCESS')} onFail={() => demoPay('FAILURE')} onClose={() => setDemoOpen(false)} />}
    </>
  );
}

/** Stands in for Razorpay Checkout when the server runs without Razorpay keys. Clearly labelled as a demo. */
function DemoPayment({ amount, onPay, onFail, onClose }) {
  const payButton = useRef(null);
  useEffect(() => payButton.current?.focus(), []);
  return (
    <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/70 p-4 backdrop-blur-sm" role="dialog" aria-modal="true" aria-labelledby="demo-title">
      <div className="card w-full max-w-sm animate-fade-in p-6">
        <div className="flex items-start justify-between">
          <div>
            <p className="eyebrow">Demo payment</p>
            <h2 id="demo-title" className="mt-2 text-xl font-bold text-white">Pay {amount}</h2>
          </div>
          <button type="button" onClick={onClose} className="btn-ghost p-2" aria-label="Close">
            <X className="h-4 w-4" aria-hidden="true" />
          </button>
        </div>
        <p className="mt-3 text-sm text-gray-400">
          Razorpay isn't connected on this server, so payments are simulated. The server still checks a signed payment,
          exactly as it would with Razorpay.
        </p>
        <div className="mt-6 space-y-3">
          <button ref={payButton} type="button" onClick={onPay} className="btn-primary w-full">
            <Lock className="h-4 w-4" aria-hidden="true" /> Pay {amount}
          </button>
          <button type="button" onClick={onFail} className="btn-secondary w-full">
            Simulate a declined card
          </button>
        </div>
      </div>
    </div>
  );
}
