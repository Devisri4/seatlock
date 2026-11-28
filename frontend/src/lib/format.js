// Cinemas are in Hyderabad, so show times are always shown in India time, wherever the visitor is.
export const CINEMA_TIME_ZONE = 'Asia/Kolkata';

const inr = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', maximumFractionDigits: 0 });
const inrWithPaise = new Intl.NumberFormat('en-IN', { style: 'currency', currency: 'INR', minimumFractionDigits: 2 });

/** Paise -> "₹450" (or "₹450.50" when there are paise). */
export function money(paise) {
  return paise % 100 === 0 ? inr.format(paise / 100) : inrWithPaise.format(paise / 100);
}

/** "9:30 PM" in cinema time. */
export function time(iso) {
  return new Date(iso).toLocaleTimeString('en-IN', { hour: 'numeric', minute: '2-digit', hour12: true, timeZone: CINEMA_TIME_ZONE });
}

/** "Thu, 2 Jan · 9:30 PM" in cinema time. */
export function showTime(iso) {
  const date = new Date(iso);
  const day = date.toLocaleDateString('en-IN', { weekday: 'short', day: 'numeric', month: 'short', timeZone: CINEMA_TIME_ZONE });
  return `${day} · ${time(iso)}`;
}

/** A "2030-01-02" day from the API -> { weekday: "Thu", day: "2", month: "Jan" }. */
export function dayParts(isoDate) {
  const date = new Date(`${isoDate}T12:00:00+05:30`);
  const part = (options) => date.toLocaleDateString('en-IN', { ...options, timeZone: CINEMA_TIME_ZONE });
  return { weekday: part({ weekday: 'short' }), day: part({ day: 'numeric' }), month: part({ month: 'short' }) };
}

/** 142 -> "2h 22m". */
export function duration(minutes) {
  const h = Math.floor(minutes / 60);
  const m = minutes % 60;
  return h > 0 ? `${h}h ${String(m).padStart(2, '0')}m` : `${m}m`;
}

/** Milliseconds left -> "4:05". Never negative. */
export function countdown(ms) {
  const total = Math.max(0, Math.ceil(ms / 1000));
  const minutes = Math.floor(total / 60);
  const seconds = String(total % 60).padStart(2, '0');
  return `${minutes}:${seconds}`;
}
