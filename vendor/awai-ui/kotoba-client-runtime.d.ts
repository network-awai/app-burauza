export interface ClientOperationBroker {
  readonly operations: readonly unknown[];
  invoke(selector: { capability: string; service: string; operation: string }, payload: Record<string, unknown>, options?: { signal?: AbortSignal }): Promise<unknown>;
}
export function createClientConsentHost(options?: { document?: Document; locale?: "ja" | "en" }): unknown;
export function createClientOperationBroker(options: Record<string, unknown>): ClientOperationBroker;
export function clientRuntimeProblems(runtime: unknown, requestedCapabilities?: readonly string[], appOrigins?: string | readonly string[]): readonly unknown[];
