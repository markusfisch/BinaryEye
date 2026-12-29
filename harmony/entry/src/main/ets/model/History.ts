export const MAX_HISTORY_ENTRIES = 25;
// Stay below the Preferences value limit, even if it is checked as UTF-8 bytes.
export const MAX_HISTORY_BYTES = 7600;

export enum ScanOrigin {
  CAMERA,
  PHOTO
}

export interface ScanEntry {
  id: string;
  text: string;
  format: number;
  origin: ScanOrigin;
  timestamp: number;
}

export interface HistorySnapshot {
  version: number;
  enabled: boolean;
  entries: ScanEntry[];
}

export function emptyHistory(enabled: boolean = false): HistorySnapshot {
  return { version: 1, enabled: enabled, entries: [] };
}

function utf8Length(value: string): number {
  let length = 0;
  for (const char of value) {
    const code = char.codePointAt(0) ?? 0;
    length += code < 0x80 ? 1 : (code < 0x800 ? 2 : (code < 0x10000 ? 3 : 4));
  }
  return length;
}

function isValidEntry(entry: ScanEntry): boolean {
  return !!entry && typeof entry.id === 'string' && /^[a-z0-9-]{1,64}$/.test(entry.id) &&
    typeof entry.text === 'string' && entry.text.length > 0 && Number.isSafeInteger(entry.format) &&
    (entry.origin === ScanOrigin.CAMERA || entry.origin === ScanOrigin.PHOTO) &&
    Number.isSafeInteger(entry.timestamp) && entry.timestamp >= 0 && entry.timestamp <= 8640000000000000;
}

export function parseHistory(raw: string): HistorySnapshot | undefined {
  if (!raw) {
    return emptyHistory();
  }
  if (utf8Length(raw) > MAX_HISTORY_BYTES) {
    return undefined;
  }
  try {
    const snapshot = JSON.parse(raw) as HistorySnapshot;
    if (!snapshot || snapshot.version !== 1 || typeof snapshot.enabled !== 'boolean' ||
      !Array.isArray(snapshot.entries) || snapshot.entries.length > MAX_HISTORY_ENTRIES ||
      (!snapshot.enabled && snapshot.entries.length !== 0)) {
      return undefined;
    }
    const ids = new Set<string>();
    const clean = emptyHistory(snapshot.enabled);
    for (const entry of snapshot.entries) {
      if (!isValidEntry(entry) || ids.has(entry.id)) {
        return undefined;
      }
      ids.add(entry.id);
      clean.entries.push({ id: entry.id, text: entry.text, format: entry.format, origin: entry.origin,
        timestamp: entry.timestamp });
    }
    return clean;
  } catch (_) {
    return undefined;
  }
}

export function appendHistory(snapshot: HistorySnapshot, scanned: ScanEntry[]): HistorySnapshot {
  const next = emptyHistory(snapshot.enabled);
  if (!next.enabled) {
    return next;
  }
  // Preserve the detector's order for results in the same batch; newest batch first.
  for (const entry of scanned.concat(snapshot.entries)) {
    if (next.entries.length === MAX_HISTORY_ENTRIES) {
      break;
    }
    if (!isValidEntry(entry) || entry.text.length > MAX_HISTORY_BYTES ||
      next.entries.some((saved: ScanEntry) => saved.id === entry.id)) {
      continue;
    }
    next.entries.push(entry);
    if (utf8Length(JSON.stringify(next)) > MAX_HISTORY_BYTES) {
      next.entries.pop();
    }
  }
  return next;
}

export function deleteHistoryEntry(snapshot: HistorySnapshot, id: string): HistorySnapshot {
  const next = emptyHistory(snapshot.enabled);
  if (next.enabled) {
    next.entries = snapshot.entries.filter((entry: ScanEntry) => entry.id !== id);
  }
  return next;
}
