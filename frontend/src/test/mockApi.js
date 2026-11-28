import { vi } from 'vitest';

/**
 * Fakes the backend: routes is a list of [method, pathRegex, handler]. A handler returns { status, body } or throws
 * (to simulate the network failing). Returns the fetch spy, so tests can inspect what was sent.
 */
export function mockApi(routes) {
  return vi.spyOn(globalThis, 'fetch').mockImplementation(async (url, init = {}) => {
    const method = init.method ?? 'GET';
    const parsed = new URL(url, 'http://localhost');
    const route = routes.find(([m, pattern]) => m === method && pattern.test(parsed.pathname));
    if (!route) throw new Error(`No mock for ${method} ${parsed.pathname}`);
    const { status = 200, body = null } = await route[2]({ path: parsed.pathname, query: parsed.searchParams, init });
    return { ok: status >= 200 && status < 300, status, json: async () => body };
  });
}

export const health = ['GET', /^\/actuator\/health$/, () => ({ body: { status: 'UP' } })];

export const MOVIES = [
  {
    id: 1, slug: 'orbit-nine', title: 'Orbit Nine', tagline: 'Nine crew. Eight seats home.', genres: ['Sci-Fi', 'Adventure'],
    language: 'English', durationMinutes: 136, certificate: 'UA', rating: 8.7, releaseDate: '2029-12-27', status: 'NOW_SHOWING', posterStyle: 'orbit',
  },
  {
    id: 2, slug: 'chai-and-chaos', title: 'Chai & Chaos', tagline: 'Three generations. One tiny tea stall.', genres: ['Comedy', 'Family'],
    language: 'Hindi', durationMinutes: 118, certificate: 'U', rating: 7.6, releaseDate: '2029-12-06', status: 'NOW_SHOWING', posterStyle: 'chai',
  },
  {
    id: 3, slug: 'paper-kites', title: 'Paper Kites', tagline: 'Let your dreams take flight.', genres: ['Animation', 'Family'],
    language: 'English', durationMinutes: 104, certificate: 'U', rating: null, releaseDate: '2030-01-15', status: 'COMING_SOON', posterStyle: 'kites',
  },
];

export const MOVIE_DETAIL = {
  movie: MOVIES[0],
  description: 'A research station drifting past Saturn loses its lifeboat in a solar storm.',
  days: [
    {
      date: '2030-01-01',
      cinemas: [
        {
          cinemaId: 7, name: 'Starlight Cinemas', area: 'Hitech City', city: 'Hyderabad',
          showtimes: [
            { showId: 41, startsAt: '2030-01-01T05:00:00Z', screen: 'Audi 1', priceFromPaise: 18000, availableSeats: 120, totalSeats: 134 },
            { showId: 42, startsAt: '2030-01-01T16:00:00Z', screen: 'Audi 2', priceFromPaise: 18000, availableSeats: 10, totalSeats: 90 },
          ],
        },
      ],
    },
    {
      date: '2030-01-02',
      cinemas: [
        {
          cinemaId: 8, name: 'Aurora Screens', area: 'Gachibowli', city: 'Hyderabad',
          showtimes: [{ showId: 51, startsAt: '2030-01-02T08:30:00Z', screen: 'Audi 1', priceFromPaise: 18000, availableSeats: 0, totalSeats: 134 }],
        },
      ],
    },
  ],
};

const seat = (id, number, seatType, pricePaise, status = 'AVAILABLE', heldByYou = false) => ({ id, number, seatType, pricePaise, status, heldByYou });

export const SHOW = {
  id: 41,
  title: 'Orbit Nine',
  venue: 'Starlight Cinemas, Hitech City · Audi 1',
  startsAt: '2030-01-01T05:00:00Z',
  movie: { slug: 'orbit-nine', title: 'Orbit Nine', certificate: 'UA', language: 'English', durationMinutes: 136, posterStyle: 'orbit' },
  cinema: { name: 'Starlight Cinemas', area: 'Hitech City', city: 'Hyderabad', address: 'Skyline Mall' },
  screen: 'Audi 1',
  rows: [
    { label: 'A', seats: [seat(11, 1, 'STANDARD', 18000), seat(12, 2, 'STANDARD', 18000, 'HELD'), seat(13, 3, 'STANDARD', 18000, 'SOLD')] },
    { label: 'J', seats: [seat(21, 1, 'RECLINER', 40000), seat(22, 2, 'RECLINER', 40000)] },
  ],
};

export const inFiveMinutes = () => new Date(Date.now() + 5 * 60 * 1000).toISOString();

export function booking(overrides = {}) {
  return {
    reference: 'SL-7K3PQ9XD', status: 'CONFIRMED', showId: 41, showTitle: 'Orbit Nine', venue: SHOW.venue, startsAt: SHOW.startsAt,
    movieSlug: 'orbit-nine', posterStyle: 'orbit', seats: ['A1', 'J1'], totalPaise: 58000, currency: 'INR',
    createdAt: '2030-01-01T00:00:00Z', expiresAt: inFiveMinutes(), customerName: 'Devi Sri', customerEmail: 'devi@example.com',
    customerPhone: '+91 98765 43210', ticketReference: 'TKT-AAAA-BBBB-CCCC', ...overrides,
  };
}
