import { fetchFile } from './api';

export type LinkPreview = { title?: string; image?: string };

const TIMEOUT = 10_000;
const MAX_IMAGE = 10 * 1024 * 1024;
const ENTITIES: Record<string, string> = {
  amp: '&',
  lt: '<',
  gt: '>',
  quot: '"',
  apos: "'",
  nbsp: ' ',
};
const cache = new Map<string, Promise<LinkPreview>>();

// Without https:// only common endings count, so 'report.pdf' isn't a link.
const LINK =
  /https?:\/\/[^\s<>"']+|(?<![\w@.-])(?:www\.[\w-]+\.[a-z]{2,}|(?:[\w-]+\.)+(?:com|org|net|io|dev|app|in|co|me|ai))(?![\w.@-]*[\w@])(?:[/?#][^\s<>"']*)?/i;

/** The first link in a text, or null. Adds https:// if it was left out. */
export function findLink(text: string): string | null {
  const found = LINK.exec(text)?.[0].replace(/[.,;:!?)\]}]+$/, '');
  if (!found) {
    return null;
  }
  return /^https?:/i.test(found) ? found : `https://${found}`;
}

export const hostOf = (uri: string) =>
  /^https?:\/\/(?:www\.)?([^/?#:]+)/i.exec(uri)?.[1] ?? uri;

function decode(text: string): string {
  return text.replace(
    /&(?:#(\d+)|#x([\da-f]+)|(\w+));/gi,
    (all, dec, hex, name) => {
      if (name) {
        return ENTITIES[name.toLowerCase()] ?? all;
      }
      const code = dec ? parseInt(dec, 10) : parseInt(hex, 16);
      return code > 0 && code <= 0x10ffff ? String.fromCodePoint(code) : all;
    }
  );
}

/** What the page says about itself, for apps that show a link to it. */
export function parsePage(html: string, page: string): LinkPreview {
  const found: Record<string, string> = {};
  for (const [tag] of html.matchAll(/<meta\s[^>]*>/gi)) {
    const read = (name: string) =>
      new RegExp(
        `\\s${name}\\s*=\\s*(?:"([^"]*)"|'([^']*)'|([^\\s"'>]+))`,
        'i'
      ).exec(tag);
    const key = read('property') ?? read('name');
    const value = read('content');
    if (key && value) {
      found[(key[1] ?? key[2] ?? key[3] ?? '').toLowerCase()] ??= decode(
        value[1] ?? value[2] ?? value[3] ?? ''
      ).trim();
    }
  }
  const title =
    found['og:title'] ||
    found['twitter:title'] ||
    decode(/<title[^>]*>([^<]*)/i.exec(html)?.[1] ?? '').trim();
  const image = found['og:image'] || found['twitter:image'];
  const [origin = '', scheme = ''] = /^(https?:)\/\/[^/?#]+/i.exec(page) ?? [];
  const absolute = !image
    ? undefined
    : /^https?:/i.test(image)
      ? image
      : image.startsWith('//')
        ? scheme + image
        : image.startsWith('/')
          ? origin + image
          : undefined;
  return { title: title || undefined, image: absolute };
}

async function load(uri: string): Promise<LinkPreview> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), TIMEOUT);
  try {
    const response = await fetch(uri, {
      signal: controller.signal,
      headers: { Accept: 'text/html' },
      credentials: 'omit',
    });
    if (!/html/i.test(response.headers.get('content-type') ?? '')) {
      return {};
    }
    const preview = parsePage(await response.text(), uri);
    // Downloaded here, so the app's own headers aren't sent to this server.
    const image = preview.image
      ? await fetchFile({ uri: preview.image, maxSize: MAX_IMAGE }, true).catch(
          () => null
        )
      : null;
    return { title: preview.title, image: image ?? undefined };
  } catch {
    // The link still works without a preview.
    return {};
  } finally {
    clearTimeout(timer);
  }
}

/** Loads the page once, until the app is closed. */
export function getLinkPreview(uri: string): Promise<LinkPreview> {
  const known = cache.get(uri);
  if (known) {
    return known;
  }
  const preview = load(uri);
  cache.set(uri, preview);
  preview.then(({ title, image }) => {
    if (!title && !image) {
      cache.delete(uri);
    }
  });
  return preview;
}
