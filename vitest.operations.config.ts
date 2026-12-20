import { defineConfig } from "vitest/config";

export default defineConfig({
  test: {
    environment: "node",
    globals: true,
    include: ["test/unit/operations.test.ts"],
    testTimeout: 60_000,
  },
});
