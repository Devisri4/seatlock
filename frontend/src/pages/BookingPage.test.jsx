import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import BookingPage from './BookingPage.jsx';
import FindBookingPage from './FindBookingPage.jsx';
import TicketPage from './TicketPage.jsx';
import { booking, mockApi } from '../test/mockApi.js';

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <Routes>
        <Route path="/bookings/:reference" element={<BookingPage />} />
        <Route path="/find" element={<FindBookingPage />} />
        <Route path="/tickets/:ticketReference" element={<TicketPage />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('Booking result pages', () => {
  it('a confirmed booking shows the ticket with its QR code', async () => {
    mockApi([['GET', /^\/api\/bookings\/SL-7K3PQ9XD$/, () => ({ body: booking() })]]);

    renderAt('/bookings/SL-7K3PQ9XD');

    expect(await screen.findByRole('heading', { name: "You're going!" })).toBeInTheDocument();
    expect(screen.getByRole('img', { name: 'QR code for ticket TKT-AAAA-BBBB-CCCC' })).toHaveAttribute(
      'src', '/api/tickets/TKT-AAAA-BBBB-CCCC/qr.svg');
    expect(screen.getByRole('link', { name: /Open ticket/ })).toHaveAttribute('href', '/tickets/TKT-AAAA-BBBB-CCCC');
  });

  it('an expired booking explains that nothing was charged', async () => {
    mockApi([['GET', /^\/api\/bookings\/SL-7K3PQ9XD$/, () => ({ body: booking({ status: 'EXPIRED', ticketReference: null }) })]]);

    renderAt('/bookings/SL-7K3PQ9XD');

    expect(await screen.findByRole('heading', { name: 'This booking expired' })).toBeInTheDocument();
    expect(screen.queryByRole('img', { name: /QR code/ })).not.toBeInTheDocument();
  });

  it('a late payment shows the refund', async () => {
    mockApi([['GET', /^\/api\/bookings\/SL-7K3PQ9XD$/, () => ({ body: booking({ status: 'REFUNDED', ticketReference: null }) })]]);

    renderAt('/bookings/SL-7K3PQ9XD');

    expect(await screen.findByRole('heading', { name: 'Payment refunded' })).toBeInTheDocument();
  });

  it('finds a booking by reference and email', async () => {
    const fetchSpy = mockApi([['GET', /^\/api\/bookings\/SL-7K3PQ9XD$/, ({ query }) =>
      query.get('email') === 'devi@example.com' ? { body: booking() } : { status: 404, body: { detail: 'Booking not found' } }]]);
    renderAt('/find');

    await userEvent.type(screen.getByLabelText('Booking reference'), 'SL-7K3PQ9XD');
    await userEvent.type(screen.getByLabelText('Email'), 'devi@example.com');
    await userEvent.click(screen.getByRole('button', { name: 'Find' }));

    expect(await screen.findByRole('article', { name: /Booking SL-7K3PQ9XD/ })).toBeInTheDocument();
    expect(String(fetchSpy.mock.calls.at(-1)[0])).toContain('email=devi%40example.com');
  });

  it('a wrong email gets a clear message', async () => {
    mockApi([['GET', /^\/api\/bookings\/SL-7K3PQ9XD$/, () => ({ status: 404, body: { detail: 'Booking not found' } })]]);
    renderAt('/find');

    await userEvent.type(screen.getByLabelText('Booking reference'), 'SL-7K3PQ9XD');
    await userEvent.type(screen.getByLabelText('Email'), 'x@example.com');
    await userEvent.click(screen.getByRole('button', { name: 'Find' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('No booking matches that reference and email.');
  });

  it('the public ticket page shows the door essentials', async () => {
    mockApi([['GET', /^\/api\/tickets\/TKT-AAAA-BBBB-CCCC$/, () => ({ body: {
      ticketReference: 'TKT-AAAA-BBBB-CCCC', bookingReference: 'SL-7K3PQ9XD', status: 'CONFIRMED', showTitle: 'Orbit Nine',
      venue: 'Starlight Cinemas · Audi 1', startsAt: '2030-01-01T05:00:00Z', posterStyle: 'orbit', seats: ['A1'], totalPaise: 18000, holderName: 'Devi',
    } })]]);

    renderAt('/tickets/TKT-AAAA-BBBB-CCCC');

    expect(await screen.findByRole('heading', { name: 'Orbit Nine' })).toBeInTheDocument();
    expect(screen.getByText(/Devi · Booking SL-7K3PQ9XD · ₹180/)).toBeInTheDocument();
    expect(screen.getByRole('img', { name: /QR code/ })).toBeInTheDocument();
  });
});
