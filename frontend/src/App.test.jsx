import { render, screen, within } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter } from 'react-router-dom';
import { describe, expect, it, vi } from 'vitest';
import App from './App.jsx';
import { health, mockApi, MOVIES } from './test/mockApi.js';

vi.mock('./lib/live.js', () => ({ useSeatUpdates: () => 'live' }));

function renderAt(path) {
  return render(
    <MemoryRouter initialEntries={[path]}>
      <App />
    </MemoryRouter>,
  );
}

describe('Home page', () => {
  it('features the top-rated film and lists now showing and coming soon', async () => {
    mockApi([health, ['GET', /^\/api\/movies$/, () => ({ body: MOVIES })]]);

    renderAt('/');

    expect(await screen.findByRole('heading', { level: 1, name: 'Orbit Nine' })).toBeInTheDocument();
    const nowShowing = screen.getByRole('region', { name: 'Now showing' });
    expect(within(nowShowing).getByRole('link', { name: /Chai & Chaos/ })).toHaveAttribute('href', '/movies/chai-and-chaos');
    const comingSoon = screen.getByRole('region', { name: 'Coming soon' });
    expect(within(comingSoon).getByRole('link', { name: /Paper Kites/ })).toBeInTheDocument();
    expect(await screen.findByText('API online')).toBeInTheDocument();
  });

  it('filters by search and by language', async () => {
    mockApi([health, ['GET', /^\/api\/movies$/, () => ({ body: MOVIES })]]);
    renderAt('/');
    const nowShowing = await screen.findByRole('region', { name: 'Now showing' });

    await userEvent.type(screen.getByRole('searchbox', { name: 'Search movies' }), 'comedy');
    expect(within(nowShowing).queryByRole('link', { name: /Orbit Nine/ })).not.toBeInTheDocument();
    expect(within(nowShowing).getByRole('link', { name: /Chai & Chaos/ })).toBeInTheDocument();

    await userEvent.clear(screen.getByRole('searchbox', { name: 'Search movies' }));
    await userEvent.click(screen.getByRole('button', { name: 'English' }));
    expect(within(nowShowing).getByRole('link', { name: /Orbit Nine/ })).toBeInTheDocument();
    expect(within(nowShowing).queryByRole('link', { name: /Chai & Chaos/ })).not.toBeInTheDocument();
  });

  it('explains when the server cannot be reached', async () => {
    mockApi([
      ['GET', /^\/actuator\/health$/, () => ({ status: 503 })],
      ['GET', /^\/api\/movies$/, () => { throw new TypeError('Failed to fetch'); }],
    ]);

    renderAt('/');

    expect(await screen.findByText("Couldn't load movies")).toBeInTheDocument();
    expect(screen.getByRole('button', { name: /Try again/ })).toBeInTheDocument();
    expect(await screen.findByText('API offline')).toBeInTheDocument();
  });

  it('shows an error instead of loading forever when the answer is not data', async () => {
    // What a missing VITE_API_URL looks like: the site's own HTML page comes back with 200.
    mockApi([['GET', /^\/actuator\/health$/, () => ({ status: 200 })], ['GET', /^\/api\/movies$/, () => ({ status: 200, body: null })]]);

    renderAt('/');

    expect(await screen.findByText(/unexpected response/)).toBeInTheDocument();
  });
});

describe('Other pages', () => {
  it('shows an empty state when there are no bookings yet', async () => {
    mockApi([health, ['GET', /^\/api\/bookings\/mine$/, () => ({ body: [] })]]);

    renderAt('/bookings');

    expect(await screen.findByText('No bookings yet')).toBeInTheDocument();
  });

  it('has a not-found page', () => {
    mockApi([health]);

    renderAt('/nowhere');

    expect(screen.getByText('Page not found')).toBeInTheDocument();
  });
});
