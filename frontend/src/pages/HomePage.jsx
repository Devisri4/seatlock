import { useMemo, useState } from 'react';
import { Link } from 'react-router-dom';
import { Clapperboard, Lock, RadioTower, RefreshCw, Search, ShieldCheck, Star } from 'lucide-react';
import { api } from '../lib/api.js';
import { duration } from '../lib/format.js';
import { useLoad } from '../lib/useLoad.js';
import MovieCard from '../components/MovieCard.jsx';
import Poster from '../components/Poster.jsx';
import { Badge, EmptyState, SectionHeader, Skeleton } from '../components/ui.jsx';

const WHY = [
  { icon: Lock, title: '5-minute seat lock', text: 'Your seats are yours while you pay. Nobody else can take them.' },
  { icon: RadioTower, title: 'Live seat map', text: 'Seats turn yellow for everyone the moment someone locks them.' },
  { icon: ShieldCheck, title: 'Never double booked', text: 'Even with 500 clicks on one seat at once, exactly one person gets it.' },
];

export default function HomePage() {
  const { data: movies, error, reload } = useLoad(() => api.movies(), []);
  const [query, setQuery] = useState('');
  const [language, setLanguage] = useState('All');

  const nowShowing = useMemo(() => (movies ?? []).filter((m) => m.status === 'NOW_SHOWING'), [movies]);
  const comingSoon = useMemo(() => (movies ?? []).filter((m) => m.status === 'COMING_SOON'), [movies]);
  const languages = useMemo(() => ['All', ...new Set(nowShowing.map((m) => m.language))], [nowShowing]);
  const featured = useMemo(() => [...nowShowing].sort((a, b) => Number(b.rating) - Number(a.rating))[0], [nowShowing]);
  const visible = nowShowing.filter(
    (m) =>
      (language === 'All' || m.language === language) &&
      (query.trim() === '' || `${m.title} ${m.genres.join(' ')}`.toLowerCase().includes(query.trim().toLowerCase())),
  );

  if (error) {
    return (
      <EmptyState
        icon={Clapperboard}
        title="Couldn't load movies"
        text={`${error.message} The free server can take up to a minute to wake up.`}
        action={
          <button type="button" onClick={reload} className="btn-secondary">
            <RefreshCw className="h-4 w-4" aria-hidden="true" /> Try again
          </button>
        }
      />
    );
  }

  return (
    <>
      {featured ? <Hero movie={featured} /> : <HeroSkeleton />}

      <section aria-labelledby="now-showing" className="mt-16 sm:mt-24">
        <SectionHeader id="now-showing" eyebrow="In cinemas now" title="Now showing" description="Pick a film, then a cinema and a time." />

        <div className="mb-8 flex flex-col gap-4 lg:flex-row lg:items-center lg:justify-between">
          <label className="relative block w-full max-w-sm">
            <span className="sr-only">Search movies</span>
            <Search className="pointer-events-none absolute left-4 top-1/2 h-4 w-4 -translate-y-1/2 text-gray-500" aria-hidden="true" />
            <input
              type="search"
              value={query}
              onChange={(e) => setQuery(e.target.value)}
              placeholder="Search movies or genres"
              className="input pl-11"
            />
          </label>
          <div className="flex flex-wrap gap-2" role="group" aria-label="Language">
            {languages.map((lang) => (
              <button
                key={lang}
                type="button"
                onClick={() => setLanguage(lang)}
                aria-pressed={language === lang}
                className={`rounded-full px-4 py-1.5 text-sm font-medium ring-1 transition ${
                  language === lang ? 'bg-white text-ink ring-white' : 'text-gray-300 ring-ink-500 hover:ring-gray-400'
                }`}
              >
                {lang}
              </button>
            ))}
          </div>
        </div>

        {movies === null ? (
          <div className="grid grid-cols-2 gap-5 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-6" role="status" aria-label="Loading movies">
            {Array.from({ length: 6 }, (_, i) => (
              <div key={i}>
                <Skeleton className="aspect-[2/3] rounded-2xl" />
                <Skeleton className="mt-3 h-4 w-3/4" />
              </div>
            ))}
          </div>
        ) : visible.length === 0 ? (
          <EmptyState icon={Search} title="No movies match" text="Try another search or language." />
        ) : (
          <div className="grid grid-cols-2 gap-x-5 gap-y-8 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-6">
            {visible.map((movie, i) => (
              <div key={movie.id} className="reveal" style={{ animationDelay: `${i * 60}ms` }}>
                <MovieCard movie={movie} />
              </div>
            ))}
          </div>
        )}
      </section>

      {comingSoon.length > 0 && (
        <section aria-labelledby="coming-soon" className="mt-20">
          <SectionHeader id="coming-soon" eyebrow="Mark your calendar" title="Coming soon" />
          <div className="grid grid-cols-2 gap-x-5 gap-y-8 sm:grid-cols-3 lg:grid-cols-4 xl:grid-cols-6">
            {comingSoon.map((movie) => (
              <MovieCard key={movie.id} movie={movie} />
            ))}
          </div>
        </section>
      )}

      <section aria-label="Why SeatLock" className="mt-20 grid gap-4 sm:grid-cols-3">
        {WHY.map(({ icon: Icon, title, text }) => (
          <div key={title} className="card p-6">
            <span className="flex h-10 w-10 items-center justify-center rounded-xl bg-brand-500/15 text-brand-300">
              <Icon className="h-5 w-5" aria-hidden="true" />
            </span>
            <h3 className="mt-4 text-base font-semibold text-white">{title}</h3>
            <p className="mt-1.5 text-sm text-gray-400">{text}</p>
          </div>
        ))}
      </section>
    </>
  );
}

function Hero({ movie }) {
  return (
    <section aria-labelledby="hero-title" className="relative grid items-center gap-10 lg:grid-cols-12">
      <div className="pointer-events-none absolute -left-40 -top-40 h-96 w-96 rounded-full bg-brand-600/25 blur-3xl" aria-hidden="true" />
      <div className="pointer-events-none absolute -right-20 top-10 h-80 w-80 rounded-full bg-accent-500/20 blur-3xl" aria-hidden="true" />

      <div className="relative lg:col-span-7">
        <p className="reveal eyebrow flex items-center gap-3">
          <span aria-hidden="true" className="h-px w-10 bg-accent-400/60" />
          Top rated this week · Hyderabad
        </p>
        <h1 id="hero-title" className="reveal mt-6 text-5xl font-bold leading-[0.95] text-white sm:text-7xl" style={{ animationDelay: '100ms' }}>
          {movie.title}
        </h1>
        <p className="reveal mt-5 max-w-xl text-lg text-gray-300" style={{ animationDelay: '180ms' }}>
          {movie.tagline}
        </p>
        <div className="reveal mt-6 flex flex-wrap items-center gap-2" style={{ animationDelay: '240ms' }}>
          <Badge tone="neutral">{movie.certificate}</Badge>
          {movie.genres.map((g) => (
            <Badge key={g} tone="brand">{g}</Badge>
          ))}
          <Badge tone="accent">{movie.language}</Badge>
          <span className="text-sm text-gray-400">{duration(movie.durationMinutes)}</span>
          {movie.rating && (
            <span className="flex items-center gap-1 text-sm font-semibold text-amber-300">
              <Star className="h-4 w-4 fill-current" aria-hidden="true" /> {movie.rating}
            </span>
          )}
        </div>
        <div className="reveal mt-10 flex flex-wrap gap-3" style={{ animationDelay: '320ms' }}>
          <Link to={`/movies/${movie.slug}`} className="btn-primary px-7">
            Book tickets
          </Link>
          <a href="#now-showing" className="btn-secondary">
            All movies
          </a>
        </div>
      </div>

      <div className="relative mx-auto w-56 sm:w-72 lg:col-span-5 lg:w-80">
        <div className="reveal rotate-2 overflow-hidden rounded-3xl shadow-glow ring-1 ring-white/10" style={{ animationDelay: '200ms' }}>
          <Poster style={movie.posterStyle} title={movie.title} certificate={movie.certificate} className="aspect-[2/3]" />
        </div>
      </div>
    </section>
  );
}

function HeroSkeleton() {
  return (
    <div className="grid gap-10 lg:grid-cols-12" role="status" aria-label="Loading">
      <div className="space-y-5 lg:col-span-7">
        <Skeleton className="h-4 w-48" />
        <Skeleton className="h-16 w-3/4" />
        <Skeleton className="h-5 w-1/2" />
      </div>
      <Skeleton className="mx-auto aspect-[2/3] w-56 rounded-3xl sm:w-72 lg:col-span-5 lg:w-80" />
    </div>
  );
}
