import { defineConfig } from "vitest/config";
import react from "@vitejs/plugin-react";
import { resolve } from "node:path";
export default defineConfig({ plugins: [react()], resolve: { alias: { "@burauza/osdk": resolve(import.meta.dirname, "osdk/sdk/index.ts"), "@awai/ui/react": resolve(import.meta.dirname, "vendor/awai-ui/react/index.js") } }, test: { environment: "happy-dom", globals: true, include: ["test/unit/BurauzaScreen.test.tsx"], setupFiles: ["test/unit/setup.ts"], testTimeout: 20000, server: { deps: { inline: ["@osdk/react-components", /^@blueprintjs\//] } } } });
