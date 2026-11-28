import { Link } from 'react-router-dom';
import { Star } from 'lucide-react';
import { duration } from '../lib/format.js';
import Poster from './Poster.jsx';

/** A film in a grid: poster with a gentle zoom on hover, then title and the facts people scan for. */
export default function MovieCard({ movie }) {
  const comingSoon = movie.status === 'COMING_SOON';
  return (
    <Link to={`/movies/${movie.slug}`} className="group block" aria-label={`${movie.title}, ${movie.genres.join(', ')}`}>
      <div className="overflow-hidden rounded-2xl ring-1 ring-ink-600 transition group-hover:ring-brand-400/60">
        <Poster
          style={movie.posterStyle}
          title={movie.title}
          certificate={movie.certificate}
          className="aspect-[2/3] transition-transform duration-700 ease-out group-hover:scale-[1.04]"
        />
      </div>
      <div className="mt-3 space-y-1">
        <h3 className="text-base font-semibold text-white group-hover:text-brand-200">{movie.title}</h3>
        <p className="text-xs text-gray-400">
          {movie.genres.join(' · ')} · {movie.language} · {duration(movie.durationMinutes)}
        </p>
        {comingSoon ? (
          <p className="text-xs font-medium text-accent-300">
            In cinemas {new Date(movie.releaseDate).toLocaleDateString('en-IN', { day: 'numeric', month: 'short' })}
          </p>
        ) : (
          movie.rating && (
            <p className="flex items-center gap-1 text-xs font-medium text-amber-300">
              <Star className="h-3.5 w-3.5 fill-current" aria-hidden="true" />
              {movie.rating}/10
            </p>
          )
        )}
      </div>
    </Link>
  );
}
