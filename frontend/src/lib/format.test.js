import { describe, expect, it } from 'vitest';
import { countdown, dayParts, duration, money, time } from './format.js';

describe('format', () => {
  it('shows paise as rupees', () => {
    expect(money(18000)).toBe('₹180');
    expect(money(58000)).toBe('₹580');
    expect(money(18050)).toBe('₹180.50');
  });

  it('shows times in cinema time (India), wherever the visitor is', () => {
    expect(time('2030-01-01T16:00:00Z')).toMatch(/^9:30\s?pm$/i);
    expect(dayParts('2030-01-02')).toEqual({ weekday: 'Wed', day: '2', month: 'Jan' });
  });

  it('shows durations as hours and minutes', () => {
    expect(duration(136)).toBe('2h 16m');
    expect(duration(45)).toBe('45m');
  });

  it('shows time left as m:ss and never goes negative', () => {
    expect(countdown(5 * 60 * 1000)).toBe('5:00');
    expect(countdown(65_000)).toBe('1:05');
    expect(countdown(-3000)).toBe('0:00');
  });
});
