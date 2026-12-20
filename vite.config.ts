import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { resolve } from "node:path";

const here = import.meta.dirname;

export const alias = [
  { find: /^@burauza\/osdk$/, replacement: resolve(here, "osdk/sdk/index.ts") },
  { find: /^@awai\/ui\/react$/, replacement: resolve(here, "vendor/awai-ui/react/index.js") },
  { find: /^@awai\/ui\/style\.css$/, replacement: resolve(here, "vendor/awai-ui/awai-ui.css") },
];

export default defineConfig({
  root: resolve(here, "src"),
  base: "./",
  plugins: [react()],
  resolve: {
    alias,
    dedupe: ["react", "react-dom", "@osdk/client", "@osdk/api", "@osdk/react", "@osdk/react-components"],
  },
  build: {
    outDir: resolve(here, "dist"),
    emptyOutDir: true,
    sourcemap: false,
    assetsInlineLimit: 0,
    cssCodeSplit: false,
    chunkSizeWarningLimit: 2000,
    rolldownOptions: {
      input: resolve(here, "src/index.html"),
      output: {
        codeSplitting: false,
        entryFileNames: "app.js",
        assetFileNames: (info) => ((info.names?.[0] ?? "").endsWith(".css") ? "style.css" : "assets/[name]-[hash][extname]"),
      },
    },
  },
});
