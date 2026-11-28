import { guestId } from './guest.js';

// Where the Spring Boot API lives. Empty in development: Vite forwards /api, /actuator and /ws to localhost:8080.
// In production (Vercel) VITE_API_URL is the Render address, e.g. https://seatlock-api.onrender.com
export const API_BASE = (import.meta.env.VITE_API_URL ?? '').replace(/\/$/, '');

/** WebSocket address for live seat updates: same server as the API, ws:// or wss://. */
export function wsUrl() {
  const base = API_BASE || window.location.origin;
  return `${base.replace(/^http/, 'ws')}/ws`;
}

/** An error the API answered with (409 seat taken, 404 ...), or status 0 when the server couldn't be reached. */
export class ApiError extends Error {
  constructor(status, message) {
    super(message);
    this.status = status;
  }
}

async function request(path, { method = 'GET', body, headers = {}, guest = true } = {}) {
  let response;
  try {
    response = await fetch(`${API_BASE}${path}`, {
      method,
      headers: {
        ...(guest ? { 'X-Guest-Id': guestId() } : {}),
        ...(body ? { 'Content-Type': 'application/json' } : {}),
        ...headers,
      },
      body: body ? JSON.stringify(body) : undefined,
    });
  } catch {
    throw new ApiError(0, 'Could not reach the server. Check your connection and try again.');
  }
  if (response.status === 204) return null;
  const data = await response.json().catch(() => null);
  if (!response.ok) {
    throw new ApiError(response.status, data?.detail ?? `Something went wrong (${response.status})`);
  }
  if (data === null) {
    // A 200 that isn't JSON, e.g. an HTML page because VITE_API_URL points at the wrong server.
    // Returning null here would leave the page on its loading skeleton forever.
    throw new ApiError(0, 'The server sent an unexpected response.');
  }
  return data;
}

export const api = {
  movies: () => request('/api/movies'),
  movie: (slug) => request(`/api/movies/${encodeURIComponent(slug)}`),
  show: (showId) => request(`/api/shows/${showId}`),
  myHolds: (showId) => request(`/api/shows/${showId}/holds/mine`),
  /** Lock the whole selection for 5 minutes: all seats or none (409). */
  lock: (showId, seatIds) => request(`/api/shows/${showId}/locks`, { method: 'POST', body: { seatIds } }),
  releaseLocks: (showId) => request(`/api/shows/${showId}/locks`, { method: 'DELETE' }),
  /** Same idempotencyKey on a retry = the server returns the same booking instead of making a second one. */
  checkout: (details, idempotencyKey) =>
    request('/api/bookings', { method: 'POST', body: details, headers: { 'Idempotency-Key': idempotencyKey } }),
  booking: (reference, email) =>
    request(`/api/bookings/${encodeURIComponent(reference)}${email ? `?email=${encodeURIComponent(email)}` : ''}`),
  cancelBooking: (reference) => request(`/api/bookings/${encodeURIComponent(reference)}`, { method: 'DELETE' }),
  myBookings: () => request('/api/bookings/mine'),
  verifyPayment: (orderId, paymentId, signature) =>
    request('/api/payments/verify', { method: 'POST', body: { orderId, paymentId, signature }, guest: false }),
  simulatePayment: (bookingReference, outcome) =>
    request('/api/payments/simulate', { method: 'POST', body: { bookingReference, outcome } }),
  ticket: (ticketReference) => request(`/api/tickets/${encodeURIComponent(ticketReference)}`, { guest: false }),
};

/** The QR code image of a ticket (an SVG the API draws). */
export function ticketQrUrl(ticketReference) {
  return `${API_BASE}/api/tickets/${encodeURIComponent(ticketReference)}/qr.svg`;
}

/** True when the API answers its health check with status UP. Also wakes up the free server. */
export async function isApiUp() {
  try {
    const response = await fetch(`${API_BASE}/actuator/health`);
    if (!response.ok) return false;
    const body = await response.json();
    return body?.status === 'UP';
  } catch {
    return false;
  }
}
