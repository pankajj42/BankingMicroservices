import type { Config } from "tailwindcss";

export default {
  content: ["./index.html", "./src/**/*.{ts,tsx}"],
  theme: {
    extend: {
      colors: {
        brand: {
          50: "#eef4ff",
          500: "#3f6ad8",
          700: "#2348ad"
        }
      }
    },
  },
  plugins: [],
} satisfies Config;

