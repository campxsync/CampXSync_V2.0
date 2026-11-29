import type { Config } from 'tailwindcss';

const config: Config = {
  content: [
    './src/pages/**/*.{js,ts,jsx,tsx,mdx}',
    './src/components/**/*.{js,ts,jsx,tsx,mdx}',
    './src/app/**/*.{js,ts,jsx,tsx,mdx}',
  ],
  darkMode: 'class',
  theme: {
    extend: {
      colors: {
        navy: {
          950: 'var(--navy-950)',
          900: 'var(--navy-900)',
          700: 'var(--navy-700)',
        },
        blue: {
          600: 'var(--blue-600)',
          500: 'var(--blue-500)',
          100: 'var(--blue-100)',
        },
        ink: 'var(--ink)',
        muted: 'var(--muted)',
        line: 'var(--line)',
        surface: 'var(--surface)',
        bg: 'var(--bg)',
        success: 'var(--success)',
        warn: 'var(--warn)',
        danger: 'var(--danger)',
        info: 'var(--info)',
        cx: {
          primary: 'var(--cx-primary)',
          'primary-strong': 'var(--cx-primary-strong)',
          secondary: 'var(--cx-secondary)',
          tertiary: 'var(--cx-tertiary)',
          canvas: 'var(--cx-canvas)',
          surface: 'var(--cx-surface)',
          ink: 'var(--cx-ink)',
          muted: 'var(--cx-muted)',
          line: 'var(--cx-line)',
          rail: 'var(--cx-rail)',
          success: 'var(--cx-success)',
          warn: 'var(--cx-warn)',
          danger: 'var(--cx-danger)',
          info: 'var(--cx-info)',
          'demo-bg': 'var(--cx-demo-bg)',
          'demo-fg': 'var(--cx-demo-fg)',
          'withheld-bg': 'var(--cx-withheld-bg)',
          'withheld-fg': 'var(--cx-withheld-fg)',
          'brand-50': 'var(--cx-brand-50)',
          'brand-100': 'var(--cx-brand-100)',
          'brand-500': 'var(--cx-brand-500)',
          'brand-600': 'var(--cx-brand-600)',
          'brand-700': 'var(--cx-brand-700)',
          'brand-900': 'var(--cx-brand-900)',
        },
        brand: {
          50: 'var(--cx-brand-50)',
          100: 'var(--cx-brand-100)',
          500: 'var(--cx-brand-500)',
          600: 'var(--cx-brand-600)',
          700: 'var(--cx-brand-700)',
          900: 'var(--cx-brand-900)',
        },
      },
      fontFamily: {
        sans: ['var(--font-outfit)', 'Outfit', 'var(--font-plus-jakarta)', '"Plus Jakarta Sans"', 'system-ui', 'sans-serif'],
        display: ['var(--font-outfit)', 'Outfit', 'system-ui', 'sans-serif'],
        label: ['var(--font-plus-jakarta)', '"Plus Jakarta Sans"', 'system-ui', 'sans-serif'],
        mono: ['var(--font-jetbrains-mono)', '"JetBrains Mono"', 'ui-monospace', 'monospace'],
      },
      boxShadow: {
        'cx-sm': 'var(--cx-shadow-sm)',
        'cx-md': 'var(--cx-shadow-md)',
      },
      borderRadius: {
        input: '8px',
        card: '12px',
      },
    },
  },
  plugins: [],
};

export default config;
