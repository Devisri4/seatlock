import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes, useLocation } from 'react-router-dom';
import { beforeEach, describe, expect, it } from 'vitest';
import CheckoutPage from './CheckoutPage.jsx';
import { booking, inFiveMinutes, mockApi, SHOW } from '../test/mockApi.js';

function BookingStub() {
  const { pathname, state } = useLocation();
  return <p>Booking page {pathname} {state?.outcome}</p>;
}

function renderCheckout() {
  return render(
    <MemoryRouter initialEntries={['/shows/41/checkout']}>
      <Routes>
        <Route path="/shows/:showId/checkout" element={<CheckoutPage />} />
        <Route path="/bookings/:reference" element={<BookingStub />} />
      </Routes>
    </MemoryRouter>,
  );
}

const lockedShow = ['GET', /^\/api\/shows\/41$/, () => ({ body: SHOW })];
const myLocks = ['GET', /^\/api\/shows\/41\/holds\/mine$/, () => ({ body: [{ seatId: 11, expiresAt: inFiveMinutes() }, { seatId: 21, expiresAt: inFiveMinutes() }] })];
const pending = { booking: booking({ status: 'PENDING', ticketReference: null }), payment: { gateway: 'SIMULATED', orderId: 'order_SIM1', amountPaise: 58000, currency: 'INR', keyId: '' } };

async function fillDetails() {
  await userEvent.type(await screen.findByLabelText('Full name'), 'Devi Sri');
  await userEvent.type(screen.getByLabelText('Email'), 'devi@example.com');
  await userEvent.type(screen.getByLabelText('Phone'), '+91 98765 43210');
}

describe('CheckoutPage', () => {
  beforeEach(() => window.sessionStorage.clear());

  it('shows the locked seats, the total and the countdown', async () => {
    mockApi([lockedShow, myLocks]);
    renderCheckout();

    expect(await screen.findByText('Seat A1')).toBeInTheDocument();
    expect(screen.getByText('Seat J1')).toBeInTheDocument();
    expect(screen.getByRole('button', { name: 'Pay ₹580' })).toBeEnabled();
    expect(screen.getByRole('timer')).toHaveTextContent(/^[45]:\d\d$/);
  });

  it('checks the details before anything is sent', async () => {
    const fetchSpy = mockApi([lockedShow, myLocks]);
    renderCheckout();

    await userEvent.type(await screen.findByLabelText('Email'), 'not-an-email');
    await userEvent.click(screen.getByRole('button', { name: 'Pay ₹580' }));

    expect(screen.getByText('Enter your name (letters only).')).toBeInTheDocument();
    expect(screen.getByText('Enter a valid email address.')).toBeInTheDocument();
    expect(fetchSpy.mock.calls.some(([, init]) => init?.method === 'POST')).toBe(false);
  });

  it('books, takes the demo payment and shows the booking', async () => {
    const fetchSpy = mockApi([
      lockedShow, myLocks,
      ['POST', /^\/api\/bookings$/, () => ({ status: 201, body: pending })],
      ['POST', /^\/api\/payments\/simulate$/, () => ({ body: { outcome: 'CONFIRMED', message: 'Payment received.', booking: booking() } })],
    ]);
    renderCheckout();
    await fillDetails();

    await userEvent.click(screen.getByRole('button', { name: 'Pay ₹580' }));
    const demo = await screen.findByRole('dialog', { name: 'Pay ₹580' });
    await userEvent.click(within(demo).getByRole('button', { name: 'Pay ₹580' }));

    expect(await screen.findByText('Booking page /bookings/SL-7K3PQ9XD CONFIRMED')).toBeInTheDocument();
    const checkout = fetchSpy.mock.calls.find(([url]) => String(url).endsWith('/api/bookings'));
    expect(JSON.parse(checkout[1].body)).toEqual({ showId: 41, seatIds: [11, 21], name: 'Devi Sri', email: 'devi@example.com', phone: '+91 98765 43210' });
  });

  it('retries after a network error with the same Idempotency-Key, so it can never book twice', async () => {
    let attempt = 0;
    const fetchSpy = mockApi([
      lockedShow, myLocks,
      ['POST', /^\/api\/bookings$/, () => {
        attempt += 1;
        if (attempt === 1) throw new TypeError('Failed to fetch');
        return { status: 201, body: pending };
      }],
    ]);
    renderCheckout();
    await fillDetails();

    await userEvent.click(screen.getByRole('button', { name: 'Pay ₹580' }));
    expect(await screen.findByText(/Retrying is safe/)).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Pay ₹580' }));

    expect(await screen.findByRole('dialog', { name: 'Pay ₹580' })).toBeInTheDocument();
    const keys = fetchSpy.mock.calls.filter(([url]) => String(url).endsWith('/api/bookings')).map(([, init]) => init.headers['Idempotency-Key']);
    expect(keys).toHaveLength(2);
    expect(keys[1]).toBe(keys[0]);
  });

  it('keeps the seats after a declined payment so the guest can try again', async () => {
    mockApi([
      lockedShow, myLocks,
      ['POST', /^\/api\/bookings$/, () => ({ status: 201, body: pending })],
      ['POST', /^\/api\/payments\/simulate$/, () => ({ body: { outcome: 'FAILED', message: 'The payment was declined. Your seats are still held, so you can try again.', booking: pending.booking } })],
    ]);
    renderCheckout();
    await fillDetails();

    await userEvent.click(screen.getByRole('button', { name: 'Pay ₹580' }));
    await userEvent.click(await screen.findByRole('button', { name: 'Simulate a declined card' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('The payment was declined');
    expect(screen.getByRole('button', { name: 'Pay ₹580' })).toBeEnabled();
  });

  it('says so when the seat lock has already ended', async () => {
    mockApi([lockedShow, ['GET', /^\/api\/shows\/41\/holds\/mine$/, () => ({ body: [] })]]);
    renderCheckout();

    expect(await screen.findByText('Your seat lock has ended')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: 'Choose seats' })).toHaveAttribute('href', '/shows/41');
  });
});
