import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";
import { alias } from "./vite.config.ts";

export default defineConfig({
  plugins: [react()],
  resolve: {
    alias,
    dedupe: ["react", "react-dom", "@osdk/client", "@osdk/api", "@osdk/react", "@osdk/react-components"],
  },
  test: {
    environment: "happy-dom",
    globals: true,
    include: ["test/**/*.test.{ts,tsx}", "test/unit/**/*.test.{ts,tsx}"],
    setupFiles: ["test/setup.ts", "test/unit/setup.ts"],
    testTimeout: 30_000,
    server: { deps: { inline: ["@osdk/react-components", /^@blueprintjs\//] } },
  },
});
