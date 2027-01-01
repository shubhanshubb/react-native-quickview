import type { ZipEntry } from './types';

/** A folder inside a ZIP. Its uri isn't one that can be opened. */
export type ZipFile = {
  uri: string;
  fileName: string;
  subtitle?: string;
  entries?: ZipEntry[];
};

/** The files and folders at the top of these entries. Folders come first. */
export function topLevel(entries: ZipEntry[]): ZipFile[] {
  const folders = new Map<string, ZipEntry[]>();
  const files: ZipFile[] = [];
  for (const entry of entries) {
    const slash = entry.path.indexOf('/');
    if (slash < 0) {
      files.push({ uri: entry.uri, fileName: entry.path });
      continue;
    }
    const name = entry.path.slice(0, slash);
    const inside = folders.get(name) ?? [];
    inside.push({ ...entry, path: entry.path.slice(slash + 1) });
    folders.set(name, inside);
  }
  return [
    ...[...folders].map(([name, inside]) => ({
      uri: `folder:${name}`,
      fileName: name,
      subtitle: inside.length === 1 ? '1 file' : `${inside.length} files`,
      entries: inside,
    })),
    ...files,
  ];
}
