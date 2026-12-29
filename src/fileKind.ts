export type FileKind = 'image' | 'video' | 'audio' | 'link' | 'document';

const EXTENSIONS: [FileKind, RegExp][] = [
  ['image', /^(jpe?g|png|gif|webp|bmp|heic|heif|svg|tiff?|avif|dng)$/],
  ['video', /^(mp4|m4v|mov|3gp|webm|avi|mkv)$/],
  ['audio', /^(mp3|m4a|aac|wav|ogg|flac|aiff?|caf)$/],
];

/** The last part of a path or URL, without its query. */
export function baseName(uri: string): string {
  const path = uri.split(/[?#]/)[0] ?? uri;
  const name = path.split('/').pop() ?? path;
  try {
    return decodeURIComponent(name);
  } catch {
    return name;
  }
}

/** A web address that doesn't end in the name of a file. */
export function isLink(uri: string): boolean {
  const [, path = ''] = /^https?:\/\/[^/?#]+([^?#]*)/i.exec(uri) ?? [];
  return (
    /^https?:/i.test(uri) && /^(|html?|php|aspx?)$/.test(extensionOf(path))
  );
}

/** Lowercase and without the dot. Empty if there is none. */
export function extensionOf(name: string): string {
  return /\.([a-z0-9]+)$/i.exec(name)?.[1]?.toLowerCase() ?? '';
}

export function kindOf(name: string): FileKind {
  const extension = extensionOf(name);
  return (
    EXTENSIONS.find(([, pattern]) => pattern.test(extension))?.[0] ?? 'document'
  );
}
