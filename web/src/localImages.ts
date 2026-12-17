import { post } from "./bridge";

/**
 * Local Markdown images cannot be resolved by the webview: `JBCefBrowser.loadHTML()` gives the
 * page no base URL, so the host reads the file and answers with a `data:` URI.
 */

const dataUrls = new Map<string, string>();
const failed = new Set<string>();
const pending = new Set<string>();
const listeners = new Set<() => void>();

/** True when `src` points at a local file instead of a web/data URL. */
export function isLocalImageSource(src: string): boolean {
  const trimmed = src.trim();
  if (!trimmed) return false;
  return !/^(?:https?:|data:|blob:|\/\/)/i.test(trimmed);
}

/** Decodes markdown-it's percent-encoded link target into the path sent to the host. */
export function localImagePath(src: string): string {
  const trimmed = src.trim();
  try {
    return decodeURIComponent(trimmed);
  } catch {
    return trimmed;
  }
}

export function localImageDataUrl(path: string): string | null {
  return dataUrls.get(path) ?? null;
}

/** Requests a local image once; failed paths are not retried for the lifetime of the page. */
export function requestLocalImage(path: string): void {
  if (!path || dataUrls.has(path) || failed.has(path) || pending.has(path)) return;
  pending.add(path);
  post({ type: "load_image", path });
}

/** Applies a host `image` reply and notifies the mounted Markdown views. */
export function receiveLocalImage(path: string, src: string | null, error: string | null): void {
  pending.delete(path);
  if (src && !error) {
    failed.delete(path);
    if (dataUrls.get(path) === src) return;
    dataUrls.set(path, src);
  } else {
    if (failed.has(path)) return;
    failed.add(path);
  }
  for (const listener of listeners) listener();
}

export function subscribeLocalImages(listener: () => void): () => void {
  listeners.add(listener);
  return () => {
    listeners.delete(listener);
  };
}

/** Test helper: clears cached images and pending state between test cases. */
export function resetLocalImages(): void {
  dataUrls.clear();
  failed.clear();
  pending.clear();
}
