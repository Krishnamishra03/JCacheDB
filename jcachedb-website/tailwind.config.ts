import type { Config } from 'tailwindcss';

const config: Config = {
  darkMode: 'class',
  content: ['./app/**/*.{ts,tsx}', './components/**/*.{ts,tsx}', './lib/**/*.{ts,tsx}'],
  theme: {
    extend: {
      colors: {
        jcBg: '#070A0F',
        jcBg2: '#0C111B',
        jcCard: '#111827',
        jcElevated: '#151D2A',
        jcPrimary: '#6366F1',
        jcBlue: '#3B82F6',
        jcCyan: '#22D3EE',
        jcSuccess: '#22C55E',
        jcWarn: '#F59E0B',
        jcDanger: '#EF4444',
        jcBorder: '#243041'
      },
      fontFamily: {
        sans: ['Inter', 'system-ui', '-apple-system', 'sans-serif'],
        mono: ['JetBrains Mono', 'ui-monospace', 'SFMono-Regular', 'monospace']
      }
    }
  },
  plugins: []
};

export default config;
