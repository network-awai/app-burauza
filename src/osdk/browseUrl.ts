export type BrowseVerdict =
  | { readonly allowed: true; readonly url: string; readonly https: boolean }
  | { readonly allowed: false };

const MAX_LENGTH = 8192;
const LABEL = /^[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?$/;

function isIpLiteral(host: string): boolean {
  if ((host.startsWith("[") && host.endsWith("]")) || host.includes(":")) return true;
  const parts = host.split(".");
  if (parts.length !== 4) return false;
  return parts.every((part) => part.length > 0 && part.length <= 3 && /^\d+$/.test(part) && Number(part) >= 0 && Number(part) <= 255);
}

function isValidHost(host: string): boolean {
  if (host.length === 0 || host.length > 253) return false;
  if (host.startsWith(".") || host.endsWith(".") || host.includes("..") ) return false;
  return host.split(".").every((label) => LABEL.test(label));
}

/**
 * TypeScript mirror of the native BrowseUrl validator (AWAI-4683 blocker b).
 * The Android side is authoritative; this mirror exists so routing decisions
 * are testable in vitest with the same cases. Keep the two in sync.
 */
export function validateBrowseUrl(raw: string | null | undefined): BrowseVerdict {
  if (raw == null || raw.trim() === "" || raw.length > MAX_LENGTH) return { allowed: false };
  if (/[\u0000-\u001f\u007f]/.test(raw)) return { allowed: false };
  if (raw.trim() !== raw) return { allowed: false };
  const schemeEnd = raw.indexOf("://");
  if (schemeEnd <= 0) return { allowed: false };
  const scheme = raw.slice(0, schemeEnd).toLowerCase();
  if (scheme !== "https" && scheme !== "http") return { allowed: false };
  const rest = raw.slice(schemeEnd + 3);
  if (!rest) return { allowed: false };
  const end = rest.search(/[/?#]/);
  const authority = end < 0 ? rest : rest.slice(0, end);
  if (!authority || authority.includes("@")) return { allowed: false };
  let host = authority;
  let portText: string | undefined;
  if (authority.startsWith("[")) {
    const close = authority.indexOf("]");
    if (close < 0) return { allowed: false };
    host = authority.slice(0, close + 1);
  } else {
    const colon = authority.indexOf(":");
    if (colon >= 0) { host = authority.slice(0, colon); portText = authority.slice(colon + 1); }
  }
  if (portText !== undefined) {
    const port = Number(portText);
    if (!/^\d+$/.test(portText) || !Number.isInteger(port) || port < 1 || port > 65535) return { allowed: false };
  }
  const normalized = host.toLowerCase().replace(/\.+$/, "");
  if (!normalized || isIpLiteral(normalized) || !isValidHost(normalized)) return { allowed: false };
  return { allowed: true, url: raw, https: scheme === "https" };
}

export function isAwaiSchemeUrl(raw: string | null | undefined): boolean {
  return typeof raw === "string" && raw.toLowerCase().startsWith("awai://burauza/");
}
