import { defineConfig } from "vite";
import react from "@vitejs/plugin-react";
import { resolve } from "node:path";
export default defineConfig({
  root: resolve(import.meta.dirname, "src"), base: "./", plugins: [react()],
  resolve: { dedupe: ["react", "react-dom", "@osdk/client", "@osdk/api", "@osdk/react", "@osdk/react-components"], alias: { "@burauza/osdk": resolve(import.meta.dirname, "osdk/sdk/index.ts"), "@awai/ui/react": resolve(import.meta.dirname, "vendor/awai-ui/react/index.js") } },
  build: { outDir: resolve(import.meta.dirname, "dist"), emptyOutDir: true, sourcemap: false, assetsInlineLimit: 0, cssCodeSplit: false, chunkSizeWarningLimit: 2000, rolldownOptions: { input: resolve(import.meta.dirname, "src/index.html"), output: { codeSplitting: false, entryFileNames: "app.js", assetFileNames: (assetInfo) => ((assetInfo.names?.[0] ?? "").endsWith(".css") ? "style.css" : "assets/[name]-[hash][extname]") } } }
});
