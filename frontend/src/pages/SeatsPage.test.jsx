import { act, render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import SeatsPage from './SeatsPage.jsx';
import { inFiveMinutes, mockApi, SHOW } from '../test/mockApi.js';

// Capture the live-update callback so tests can play "another visitor".
let liveUpdate = null;
vi.mock('../lib/live.js', () => ({
  useSeatUpdates: (showId, onUpdate) => {
    liveUpdate = onUpdate;
    return 'live';
  },
}));

function renderSeats() {
  return render(
    <MemoryRouter initialEntries={['/shows/41']}>
      <Routes>
        <Route path="/shows/:showId" element={<SeatsPage />} />
        <Route path="/shows/:showId/checkout" element={<p>Checkout page</p>} />
      </Routes>
    </MemoryRouter>,
  );
}

const showRoute = ['GET', /^\/api\/shows\/41$/, () => ({ body: SHOW })];

describe('SeatsPage', () => {
  it('shows every seat state for screen readers', async () => {
    mockApi([showRoute]);
    renderSeats();

    expect(await screen.findByRole('button', { name: 'Seat A1, Standard, ₹180, available' })).toBeEnabled();
    expect(screen.getByRole('button', { name: 'Seat A2, Standard, ₹180, locked by another customer' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Seat A3, Standard, ₹180, booked' })).toBeDisabled();
    expect(screen.getByRole('button', { name: 'Seat J1, Recliner, ₹400, available' })).toBeEnabled();
  });

  it('adds up the selection and locks exactly those seats on Continue', async () => {
    const fetchSpy = mockApi([
      showRoute,
      ['POST', /^\/api\/shows\/41\/locks$/, () => ({ body: { seatIds: [11, 21], expiresAt: inFiveMinutes() } })],
    ]);
    renderSeats();

    await userEvent.click(await screen.findByRole('button', { name: /Seat A1,/ }));
    await userEvent.click(screen.getByRole('button', { name: /Seat J1,/ }));
    expect(screen.getByText('₹580')).toBeInTheDocument();
    await userEvent.click(screen.getByRole('button', { name: 'Continue' }));

    expect(await screen.findByText('Checkout page')).toBeInTheDocument();
    const lock = fetchSpy.mock.calls.find(([, init]) => init?.method === 'POST');
    expect(JSON.parse(lock[1].body)).toEqual({ seatIds: [11, 21] });
    expect(lock[1].headers['X-Guest-Id']).toMatch(/^[0-9a-f-]{36}$/);
  });

  it('explains when someone else locked a seat first', async () => {
    mockApi([
      showRoute,
      ['POST', /^\/api\/shows\/41\/locks$/, () => ({ status: 409, body: { detail: 'Seat A1 was just taken by someone else' } })],
    ]);
    renderSeats();

    await userEvent.click(await screen.findByRole('button', { name: /Seat A1,/ }));
    await userEvent.click(screen.getByRole('button', { name: 'Continue' }));

    expect(await screen.findByRole('alert')).toHaveTextContent('Seat A1 was just taken by someone else. Please pick another seat.');
  });

  it('drops a selected seat that another visitor takes while you decide', async () => {
    mockApi([showRoute]);
    renderSeats();
    await userEvent.click(await screen.findByRole('button', { name: /Seat J2,/ }));

    act(() => liveUpdate({ seatId: 22, status: 'HELD' }));

    expect(await screen.findByRole('button', { name: 'Seat J2, Recliner, ₹400, locked by another customer' })).toBeDisabled();
    expect(screen.getByRole('alert')).toHaveTextContent('Seat J2 was just taken by someone else');
    expect(screen.getByRole('button', { name: 'Continue' })).toBeDisabled();
  });
});
