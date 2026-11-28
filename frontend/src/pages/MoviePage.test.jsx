import { render, screen } from '@testing-library/react';
import userEvent from '@testing-library/user-event';
import { MemoryRouter, Route, Routes } from 'react-router-dom';
import { describe, expect, it } from 'vitest';
import MoviePage from './MoviePage.jsx';
import { mockApi, MOVIE_DETAIL } from '../test/mockApi.js';

function renderMovie(slug = 'orbit-nine') {
  return render(
    <MemoryRouter initialEntries={[`/movies/${slug}`]}>
      <Routes>
        <Route path="/movies/:slug" element={<MoviePage />} />
      </Routes>
    </MemoryRouter>,
  );
}

describe('MoviePage', () => {
  it('shows the film and its showtimes for the first day, linking to the seat map', async () => {
    mockApi([['GET', /^\/api\/movies\/orbit-nine$/, () => ({ body: MOVIE_DETAIL })]]);

    renderMovie();

    expect(await screen.findByRole('heading', { level: 1, name: 'Orbit Nine' })).toBeInTheDocument();
    expect(screen.getByText('Starlight Cinemas')).toBeInTheDocument();
    expect(screen.getByRole('link', { name: /10:30\s?am, Audi 1, from ₹180, 120 seats left/i })).toHaveAttribute('href', '/shows/41');
    expect(screen.getByRole('link', { name: /9:30\s?pm, Audi 2/i })).toHaveTextContent('Filling fast');
  });

  it('switches day with the date tabs; sold-out shows are not links', async () => {
    mockApi([['GET', /^\/api\/movies\/orbit-nine$/, () => ({ body: MOVIE_DETAIL })]]);
    renderMovie();

    await userEvent.click(await screen.findByRole('tab', { name: /Wed 2 Jan/i }));

    expect(screen.getByText('Aurora Screens')).toBeInTheDocument();
    expect(screen.queryByText('Starlight Cinemas')).not.toBeInTheDocument();
    expect(screen.getByLabelText(/sold out/)).not.toHaveAttribute('href');
  });

  it('says so when a film is coming soon', async () => {
    const comingSoon = { ...MOVIE_DETAIL, movie: { ...MOVIE_DETAIL.movie, status: 'COMING_SOON' }, days: [] };
    mockApi([['GET', /^\/api\/movies\/orbit-nine$/, () => ({ body: comingSoon })]]);

    renderMovie();

    expect(await screen.findByText(/Bookings open closer to the release date/)).toBeInTheDocument();
  });

  it('has a clear not-found state', async () => {
    mockApi([['GET', /^\/api\/movies\/nope$/, () => ({ status: 404, body: { detail: "Movie 'nope' not found" } })]]);

    renderMovie('nope');

    expect(await screen.findByText('Movie not found')).toBeInTheDocument();
  });
});
