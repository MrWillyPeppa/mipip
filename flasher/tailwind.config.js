/** @type {import('tailwindcss').Config} */
export default {
  content: [
    './components/**/*.{js,vue,ts}',
    './layouts/**/*.vue',
    './pages/**/*.vue',
    './plugins/**/*.{js,ts}',
    './app.vue',
    './error.vue',
    './node_modules/flowbite/**/*.{js,ts}',
    './node_modules/flowbite-vue/**/*.{js,jsx,ts,tsx,vue}',
  ],
  theme: {
    extend: {
      colors: {
        meshtastic: {
          // Mipip blue; the name stays so upstream classes keep working. Follows the theme.
          DEFAULT: 'rgb(var(--accent-ch) / <alpha-value>)',
          50: '#EAF0FB',
          100: '#D3E0F7',
          200: '#B3C9F2',
          300: '#8FB0EC',
          400: '#4F7DD8',
          500: '#1F57C3',
          600: '#0039A6',
          700: '#002F8A',
          800: '#00246B',
          900: '#00194B',
        },
        neutral: {
          50: '#F5F6FA',
          100: '#ECEDF3',
          200: '#D5D6E0',
          300: '#B8BAC8',
          400: '#9496A6',
          500: '#6E7082',
          600: '#555668',
          700: '#3D3E50',
          800: '#2C2D3C',
          900: '#1A1B26',
          950: '#0F1017',
        },
        info: {
          DEFAULT: '#5C6BC0',
          light: '#E8EAF6',
          dark: '#3949AB',
        },
        warning: {
          DEFAULT: '#E8A33E',
          light: '#FFF3E0',
          dark: '#9A4E00',
        },
        error: {
          DEFAULT: '#E05252',
          light: '#FDEAEA',
          dark: '#C62828',
        },
      },
      animation: {
        'fade-in': 'fadeIn 0.5s ease-out',
        'fade-in-up': 'fadeInUp 0.6s ease-out',
        'fade-in-up-delayed': 'fadeInUp 0.6s ease-out 0.1s both',
        'fade-in-up-delayed-2': 'fadeInUp 0.6s ease-out 0.2s both',
        'glow': 'glow 2s ease-in-out infinite alternate',
        'float': 'float 3s ease-in-out infinite',
      },
      keyframes: {
        fadeIn: {
          '0%': { opacity: '0' },
          '100%': { opacity: '1' },
        },
        fadeInUp: {
          '0%': { opacity: '0', transform: 'translateY(20px)' },
          '100%': { opacity: '1', transform: 'translateY(0)' },
        },
        glow: {
          '0%': { boxShadow: '0 0 5px rgb(var(--accent-ch) / 0.2), 0 0 20px rgb(var(--accent-ch) / 0.1)' },
          '100%': { boxShadow: '0 0 10px rgb(var(--accent-ch) / 0.4), 0 0 40px rgb(var(--accent-ch) / 0.2)' },
        },
        float: {
          '0%, 100%': { transform: 'translateY(0)' },
          '50%': { transform: 'translateY(-10px)' },
        },
      },
      boxShadow: {
        'glow': '0 0 20px rgb(var(--accent-ch) / 0.3)',
        'glow-lg': '0 0 40px rgb(var(--accent-ch) / 0.4)',
        'card': '0 4px 6px -1px rgba(0, 0, 0, 0.3), 0 2px 4px -1px rgba(0, 0, 0, 0.2)',
        'card-hover': '0 20px 40px -15px rgba(0, 0, 0, 0.5)',
      },
      backdropBlur: {
        xs: '2px',
      },
    },
  },
  plugins: [
    require('flowbite/plugin'),
  ],
}
