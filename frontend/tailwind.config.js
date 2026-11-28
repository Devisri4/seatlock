import colors from 'tailwindcss/colors';

/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{js,jsx}'],
  theme: {
    extend: {
      colors: {
        // Cool neutrals for text and lines on the dark background
        gray: colors.zinc,
        // The cinema at night: near-black page, charcoal surfaces
        ink: {
          DEFAULT: '#07070c',
          900: '#0b0b12',
          800: '#11111a',
          700: '#181824',
          600: '#22222f',
          500: '#2e2e3d',
        },
        // Purple is the brand; electric blue is the accent
        brand: colors.violet,
        accent: colors.sky,
        // Seat states (the seat map legend uses the same names)
        seat: {
          available: '#22c55e',
          selected: '#3b82f6',
          locked: '#facc15',
          booked: '#ef4444',
          unavailable: '#52525b',
        },
      },
      fontFamily: {
        sans: ['Inter', 'ui-sans-serif', 'system-ui', 'sans-serif'],
        display: ['"Space Grotesk"', 'Inter', 'ui-sans-serif', 'sans-serif'],
      },
      keyframes: {
        'fade-in': { from: { opacity: '0' }, to: { opacity: '1' } },
        rise: {
          from: { opacity: '0', transform: 'translateY(10px)' },
          to: { opacity: '1', transform: 'none' },
        },
      },
      animation: {
        'fade-in': 'fade-in 200ms ease-out',
        rise: 'rise 500ms cubic-bezier(0.2, 0.7, 0.2, 1) both',
      },
      boxShadow: {
        card: '0 1px 0 0 rgb(255 255 255 / 0.04) inset, 0 8px 24px -12px rgb(0 0 0 / 0.6)',
        glow: '0 0 0 1px rgb(139 92 246 / 0.35), 0 12px 40px -12px rgb(139 92 246 / 0.55)',
      },
    },
  },
  plugins: [],
};
