/** @type {import('tailwindcss').Config} */
export default {
  content: ['./index.html', './src/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        ink: {
          950: '#090a0d',
          900: '#0f1115',
          850: '#13151b',
          800: '#191c24',
          700: '#252936',
          600: '#333847',
        },
        fg: { DEFAULT: '#e5e7ee', muted: '#8d93a6', faint: '#5f6579' },
        iris: { DEFAULT: '#7c7fff', strong: '#6568f2', soft: '#232550' },
        ok: '#3ecf8e',
        warn: '#f0b34a',
        bad: '#f0616d',
      },
      fontFamily: {
        sans: ['"IBM Plex Sans"', 'system-ui', 'sans-serif'],
        mono: ['"IBM Plex Mono"', 'ui-monospace', 'monospace'],
      },
      borderRadius: { card: '10px', field: '6px' },
    },
  },
  plugins: [],
};
