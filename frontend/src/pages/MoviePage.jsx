import { useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { ArrowLeft, CalendarX2, Clock, Film, Languages, MapPin, Star } from 'lucide-react';
import { api } from '../lib/api.js';
import { dayParts, duration, money, time } from '../lib/format.js';
import { useLoad } from '../lib/useLoad.js';
import Poster from '../components/Poster.jsx';
import { Badge, EmptyState, Notice, Skeleton } from '../components/ui.jsx';

export default function MoviePage() {
  const { slug } = useParams();
  const { data, error } = useLoad(() => api.movie(slug), [slug]);
  const [dayIndex, setDayIndex] = useState(0);

  if (error) {
    return (
      <EmptyState
        icon={CalendarX2}
        title={error.status === 404 ? 'Movie not found' : "Couldn't load this movie"}
        text={error.message}
        action={<Link to="/" className="btn-secondary"><ArrowLeft className="h-4 w-4" aria-hidden="true" /> All movies</Link>}
      />
    );
  }
  if (!data) {
    return (
      <div className="grid gap-8 md:grid-cols-[240px_1fr]" role="status" aria-label="Loading movie">
        <Skeleton className="aspect-[2/3] rounded-2xl" />
        <div className="space-y-4">
          <Skeleton className="h-10 w-2/3" />
          <Skeleton className="h-5 w-1/2" />
          <Skeleton className="h-24 w-full" />
        </div>
      </div>
    );
  }

  const { movie, description, days } = data;
  const day = days[Math.min(dayIndex, Math.max(days.length - 1, 0))];

  return (
    <>
      <Link to="/" className="mb-6 inline-flex items-center gap-1.5 text-sm font-medium text-gray-400 hover:text-white">
        <ArrowLeft className="h-4 w-4" aria-hidden="true" /> All movies
      </Link>

      <section className="grid gap-8 md:grid-cols-[240px_1fr] lg:gap-12">
        <div className="mx-auto w-48 overflow-hidden rounded-2xl shadow-glow ring-1 ring-white/10 md:w-full">
          <Poster style={movie.posterStyle} title={movie.title} certificate={movie.certificate} className="aspect-[2/3]" />
        </div>
        <div>
          <p className="eyebrow">{movie.status === 'COMING_SOON' ? 'Coming soon' : 'Now showing'}</p>
          <h1 className="mt-3 text-4xl font-bold text-white sm:text-5xl">{movie.title}</h1>
          <p className="mt-3 text-lg text-gray-300">{movie.tagline}</p>
          <div className="mt-5 flex flex-wrap items-center gap-2">
            <Badge tone="neutral">{movie.certificate}</Badge>
            {movie.genres.map((g) => <Badge key={g} tone="brand">{g}</Badge>)}
          </div>
          <dl className="mt-6 grid max-w-lg grid-cols-2 gap-4 text-sm sm:grid-cols-4">
            <Fact icon={Clock} label="Duration" value={duration(movie.durationMinutes)} />
            <Fact icon={Languages} label="Language" value={movie.language} />
            <Fact icon={Film} label="Release" value={new Date(movie.releaseDate).toLocaleDateString('en-IN', { day: 'numeric', month: 'short', year: 'numeric' })} />
            <Fact icon={Star} label="Rating" value={movie.rating ? `${movie.rating}/10` : 'Not yet'} />
          </dl>
          <p className="mt-6 max-w-2xl leading-relaxed text-gray-300">{description}</p>
        </div>
      </section>

      <section aria-labelledby="showtimes" className="mt-14">
        <h2 id="showtimes" className="text-2xl font-bold text-white">Showtimes</h2>

        {days.length === 0 ? (
          <div className="mt-6">
            <Notice type="info">
              {movie.status === 'COMING_SOON'
                ? 'Bookings open closer to the release date.'
                : 'No more shows scheduled for now. New shows are added every night.'}
            </Notice>
          </div>
        ) : (
          <>
            <div className="mt-6 flex gap-2 overflow-x-auto pb-2" role="tablist" aria-label="Choose a day">
              {days.map((d, i) => {
                const { weekday, day: dayNumber, month } = dayParts(d.date);
                const active = d === day;
                return (
                  <button
                    key={d.date}
                    type="button"
                    role="tab"
                    aria-selected={active}
                    onClick={() => setDayIndex(i)}
                    className={`flex w-16 shrink-0 flex-col items-center rounded-xl py-2.5 ring-1 transition ${
                      active ? 'bg-gradient-to-b from-brand-600 to-accent-600 text-white ring-transparent' : 'bg-ink-800 text-gray-300 ring-ink-600 hover:ring-gray-500'
                    }`}
                  >
                    <span className="text-[11px] font-semibold uppercase">{i === 0 ? 'Today' : weekday}</span>
                    <span className="font-display text-xl font-bold">{dayNumber}</span>
                    <span className="text-[11px]">{month}</span>
                  </button>
                );
              })}
            </div>

            <div className="mt-6 space-y-4" role="tabpanel">
              {day.cinemas.map((cinema) => (
                <div key={cinema.cinemaId} className="card p-5 sm:p-6">
                  <div className="flex flex-col gap-1 sm:flex-row sm:items-baseline sm:justify-between">
                    <h3 className="text-base font-semibold text-white">{cinema.name}</h3>
                    <p className="flex items-center gap-1.5 text-sm text-gray-400">
                      <MapPin className="h-4 w-4" aria-hidden="true" /> {cinema.area}, {cinema.city}
                    </p>
                  </div>
                  <div className="mt-4 flex flex-wrap gap-3">
                    {cinema.showtimes.map((s) => <ShowtimeChip key={s.showId} showtime={s} />)}
                  </div>
                </div>
              ))}
            </div>
          </>
        )}
      </section>
    </>
  );
}

function ShowtimeChip({ showtime }) {
  const left = showtime.totalSeats === 0 ? 0 : showtime.availableSeats / showtime.totalSeats;
  const soldOut = showtime.availableSeats === 0;
  const filling = !soldOut && left < 0.3;
  const label = `${time(showtime.startsAt)}, ${showtime.screen}, from ${money(showtime.priceFromPaise)}, ${
    soldOut ? 'sold out' : `${showtime.availableSeats} seats left`
  }`;
  if (soldOut) {
    return (
      <span aria-label={label} className="rounded-xl border border-ink-600 px-4 py-2.5 text-center text-gray-500 line-through">
        {time(showtime.startsAt)}
      </span>
    );
  }
  return (
    <Link
      to={`/shows/${showtime.showId}`}
      aria-label={label}
      className={`group rounded-xl border px-4 py-2.5 text-center transition hover:-translate-y-0.5 ${
        filling ? 'border-amber-400/50 hover:border-amber-300' : 'border-emerald-400/40 hover:border-emerald-300'
      }`}
    >
      <span className={`block text-sm font-semibold ${filling ? 'text-amber-200' : 'text-emerald-200'}`}>{time(showtime.startsAt)}</span>
      <span className="block text-[11px] text-gray-500">
        {showtime.screen} · {filling ? 'Filling fast' : `from ${money(showtime.priceFromPaise)}`}
      </span>
    </Link>
  );
}

function Fact({ icon: Icon, label, value }) {
  return (
    <div>
      <dt className="flex items-center gap-1.5 text-xs text-gray-500">
        <Icon className="h-3.5 w-3.5" aria-hidden="true" /> {label}
      </dt>
      <dd className="mt-1 font-medium text-gray-200">{value}</dd>
    </div>
  );
}
