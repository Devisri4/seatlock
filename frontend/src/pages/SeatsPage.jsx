import { useCallback, useEffect, useMemo, useRef, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { ArrowLeft, CalendarDays, CalendarX2, Loader2, MapPin, Monitor } from 'lucide-react';
import { api } from '../lib/api.js';
import { money, showTime } from '../lib/format.js';
import { useSeatUpdates } from '../lib/live.js';
import { useLoad } from '../lib/useLoad.js';
import SeatMap, { priceList, SeatLegend } from '../components/SeatMap.jsx';
import Steps from '../components/Steps.jsx';
import { Badge, Card, EmptyState, Notice, Skeleton } from '../components/ui.jsx';

const MAX_SEATS = 10;

const LIVE = {
  live: { tone: 'green', dot: 'bg-emerald-400 animate-pulse', label: 'Live' },
  connecting: { tone: 'neutral', dot: 'bg-gray-400', label: 'Connecting…' },
  offline: { tone: 'amber', dot: 'bg-amber-400', label: 'Reconnecting…' },
};

function replaceSeat(show, seatId, changes) {
  return {
    ...show,
    rows: show.rows.map((row) => ({ ...row, seats: row.seats.map((s) => (s.id === seatId ? { ...s, ...changes } : s)) })),
  };
}

/** Step 1: pick seats. Nothing is locked until "Continue", which locks the whole selection at once. */
export default function SeatsPage() {
  const { showId } = useParams();
  const navigate = useNavigate();
  const { data: show, error, reload, setData } = useLoad(() => api.show(showId), [showId]);
  const [selected, setSelected] = useState(new Set());
  const [notice, setNotice] = useState(null);
  const [locking, setLocking] = useState(false);
  const selectedRef = useRef(selected);
  selectedRef.current = selected;
  const lockingRef = useRef(false);

  // Coming back from checkout: the seats this guest still has locked are the selection.
  useEffect(() => {
    if (!show) return;
    setSelected((current) => {
      if (current.size > 0) return current;
      return new Set(show.rows.flatMap((r) => r.seats).filter((s) => s.status === 'HELD' && s.heldByYou).map((s) => s.id));
    });
  }, [show]);

  const seatLabel = useCallback(
    (seatId) => {
      for (const row of show?.rows ?? []) {
        const seat = row.seats.find((s) => s.id === seatId);
        if (seat) return `${row.label}${seat.number}`;
      }
      return 'A seat';
    },
    [show],
  );

  // Another visitor locked, bought or released a seat.
  const onSeatUpdate = useCallback(
    ({ seatId, status }) => {
      if (lockingRef.current && selectedRef.current.has(seatId)) return; // our own lock arriving
      setData((current) => current && replaceSeat(current, seatId, { status, heldByYou: false }));
      if (status !== 'AVAILABLE' && selectedRef.current.has(seatId)) {
        setSelected((current) => {
          const next = new Set(current);
          next.delete(seatId);
          return next;
        });
        setNotice({ type: 'error', text: `Seat ${seatLabel(seatId)} was just taken by someone else, so it was removed from your selection.` });
      }
    },
    [setData, seatLabel],
  );
  const live = useSeatUpdates(showId, onSeatUpdate, reload);

  const seatsById = useMemo(() => new Map((show?.rows ?? []).flatMap((r) => r.seats.map((s) => [s.id, { ...s, row: r.label }]))), [show]);
  const chosen = [...selected].map((id) => seatsById.get(id)).filter(Boolean);
  const total = chosen.reduce((sum, s) => sum + s.pricePaise, 0);

  function toggle(seat) {
    setNotice(null);
    setSelected((current) => {
      const next = new Set(current);
      if (next.has(seat.id)) {
        next.delete(seat.id);
      } else if (next.size >= MAX_SEATS) {
        setNotice({ type: 'info', text: `You can book up to ${MAX_SEATS} seats at a time.` });
      } else {
        next.add(seat.id);
      }
      return next;
    });
  }

  async function lockAndContinue() {
    setLocking(true);
    lockingRef.current = true;
    setNotice(null);
    try {
      await api.lock(showId, [...selected]);
      navigate(`/shows/${showId}/checkout`);
    } catch (e) {
      setNotice({ type: 'error', text: e.status === 409 ? `${e.message}. Please pick another seat.` : e.message });
      if (e.status === 409) {
        setSelected(new Set());
        reload();
      }
    } finally {
      setLocking(false);
      lockingRef.current = false;
    }
  }

  if (error) {
    return (
      <EmptyState
        icon={CalendarX2}
        title={error.status === 404 ? 'Show not found' : "Couldn't load this show"}
        text={error.message}
        action={<Link to="/" className="btn-secondary"><ArrowLeft className="h-4 w-4" aria-hidden="true" /> All movies</Link>}
      />
    );
  }
  if (!show) {
    return (
      <div className="space-y-6" role="status" aria-label="Loading seats">
        <Skeleton className="h-9 w-2/3" />
        <Skeleton className="h-96 w-full rounded-2xl" />
      </div>
    );
  }

  const badge = LIVE[live];
  const backTo = show.movie ? `/movies/${show.movie.slug}` : '/';

  return (
    <>
      <Steps current="Seats" />
      <Link to={backTo} className="mb-4 inline-flex items-center gap-1.5 text-sm font-medium text-gray-400 hover:text-white">
        <ArrowLeft className="h-4 w-4" aria-hidden="true" /> {show.movie ? show.movie.title : 'All movies'}
      </Link>

      <div className="mb-8 flex flex-col gap-3 sm:flex-row sm:items-end sm:justify-between">
        <div>
          <h1 className="text-3xl font-bold text-white sm:text-4xl">{show.movie?.title ?? show.title}</h1>
          <div className="mt-3 flex flex-wrap gap-x-5 gap-y-1.5 text-sm text-gray-400">
            <span className="flex items-center gap-2"><CalendarDays className="h-4 w-4" aria-hidden="true" />{showTime(show.startsAt)}</span>
            <span className="flex items-center gap-2"><MapPin className="h-4 w-4" aria-hidden="true" />{show.cinema ? `${show.cinema.name}, ${show.cinema.area}` : show.venue}</span>
            {show.screen && <span className="flex items-center gap-2"><Monitor className="h-4 w-4" aria-hidden="true" />{show.screen}</span>}
          </div>
        </div>
        <Badge tone={badge.tone} title="Seat changes from other visitors appear instantly">
          <span className={`h-1.5 w-1.5 rounded-full ${badge.dot}`} aria-hidden="true" />
          {badge.label}
        </Badge>
      </div>

      <div className="grid items-start gap-6 lg:grid-cols-[minmax(0,1fr)_340px]">
        <Card className="p-4 sm:p-8">
          {show.rows.length === 0 ? (
            <p className="py-12 text-center text-sm text-gray-400">Seats for this show are not on sale yet.</p>
          ) : (
            <SeatMap rows={show.rows} selected={selected} onToggle={toggle} disabled={locking} />
          )}
          <div className="mt-8 flex flex-col gap-4 border-t border-ink-600 pt-6 sm:flex-row sm:items-center sm:justify-between">
            <SeatLegend />
            <p className="text-sm text-gray-400">
              {priceList(show.rows).map((p, i) => (
                <span key={p.type}>
                  {i > 0 && <span className="mx-1.5 text-ink-500">·</span>}
                  {p.type} <span className="font-semibold text-gray-200">{p.price}</span>
                </span>
              ))}
            </p>
          </div>
        </Card>

        <div className="space-y-4 lg:sticky lg:top-24">
          {notice && <Notice type={notice.type}>{notice.text}</Notice>}
          <Card className="p-5 sm:p-6">
            <h2 className="text-base font-semibold text-white">Your selection</h2>
            {chosen.length === 0 ? (
              <p className="mt-3 text-sm text-gray-400">Click a green seat to select it. You can pick up to {MAX_SEATS}.</p>
            ) : (
              <>
                <ul className="mt-4 flex flex-wrap gap-2" aria-label="Selected seats">
                  {chosen.map((s) => (
                    <li key={s.id} className="rounded-md bg-seat-selected/15 px-2.5 py-1 text-sm font-semibold text-blue-200 ring-1 ring-inset ring-seat-selected/30">
                      {s.row}{s.number}
                    </li>
                  ))}
                </ul>
                <div className="mt-5 flex items-baseline justify-between border-t border-ink-600 pt-4">
                  <span className="text-sm text-gray-400">
                    {chosen.length} {chosen.length === 1 ? 'seat' : 'seats'}
                  </span>
                  <span className="font-display text-2xl font-bold text-white">{money(total)}</span>
                </div>
              </>
            )}
            <button type="button" onClick={lockAndContinue} disabled={chosen.length === 0 || locking} className="btn-primary mt-5 w-full">
              {locking && <Loader2 className="h-4 w-4 animate-spin" aria-hidden="true" />}
              {locking ? 'Locking seats…' : 'Continue'}
            </button>
            <p className="mt-3 text-center text-xs text-gray-500">Your seats are locked for 5 minutes while you pay.</p>
          </Card>
        </div>
      </div>
    </>
  );
}
