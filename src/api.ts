import { AppRegistry, Platform } from 'react-native';
import Native from './NativeQuickview';
import { QuickViewError, toQuickViewError } from './errors';
import { baseName, extensionOf, kindOf } from './fileKind';
import { showError } from './toast';
import { followViewerMenu, viewerMenu } from './viewerMenu';
import type {
  ClipboardContentOptions,
  CanPreviewOptions,
  CopyOptions,
  DownloadOptions,
  GalleryFile,
  OpenClipboardOptions,
  OpenGalleryOptions,
  OpenOptions,
  PickedFile,
  PickOptions,
  SaveOptions,
  ShareOptions,
  ThumbnailOptions,
  UnzipOptions,
  ZipEntry,
} from './types';

if (Platform.OS === 'android') {
  // Runs for as long as the viewer is visible. AppTimers.kt starts and ends it.
  AppRegistry.registerHeadlessTask(
    'QuickviewTimers',
    () => () => new Promise(() => {})
  );
}

let nextId = 0;
const createId = () => String(++nextId);

export const isRemote = (uri: string) => /^https?:\/\//i.test(uri);

/** Of remote files, only videos can be read without downloading them. */
export const canMakeThumbnail = (uri: string) =>
  !isRemote(uri) || kindOf(baseName(uri)) === 'video';

const cancelled = () =>
  new QuickViewError('E_CANCELLED', 'The download was cancelled.');

async function reporting(
  showErrors = true,
  work: () => Promise<void>
): Promise<void> {
  try {
    await work();
  } catch (error) {
    const known = toQuickViewError(error);
    if (showErrors) {
      showError(known);
    }
    throw known;
  }
}

/** Resolves to null if `skipWebPages` is set and the link is a web page. */
export async function fetchFile(
  options: DownloadOptions,
  skipWebPages: boolean
): Promise<string | null> {
  const { uri, signal, onProgress, timeout } = options;
  if (!isRemote(uri)) {
    throw new QuickViewError('E_INVALID_URI', `Not an http(s) URL: ${uri}`);
  }
  if (signal?.aborted) {
    throw cancelled();
  }

  const id = createId();
  const subscription = onProgress
    ? Native.onDownloadProgress((event) => {
        if (event.id !== id) {
          return;
        }
        const totalBytes = event.totalBytes > 0 ? event.totalBytes : null;
        onProgress({
          bytesWritten: event.bytesWritten,
          totalBytes,
          progress: totalBytes ? event.bytesWritten / totalBytes : null,
        });
      })
    : null;
  const abort = () => Native.cancelDownload(id);

  try {
    const result = Native.download({
      id,
      url: uri,
      fileName: options.fileName,
      headers: options.headers,
      timeout: timeout === undefined ? undefined : timeout / 1000,
      maxSize: options.maxSize,
      useCache: options.cacheFile ?? true,
      skipWebPages,
    });
    signal?.addEventListener('abort', abort);
    // iOS sends undefined when native resolves to nil.
    return (await result) ?? null;
  } catch (error) {
    throw toQuickViewError(error);
  } finally {
    signal?.removeEventListener('abort', abort);
    subscription?.remove();
  }
}

/** Downloads a remote file and returns the file:// URI of the local copy. */
export async function download(options: DownloadOptions): Promise<string> {
  // Only null when web pages are skipped.
  return (await fetchFile(options, false)) as string;
}

/**
 * Opens a preview. Resolves once it is on screen. Links to web pages open in
 * the system's in-app browser.
 */
export async function open(options: OpenOptions): Promise<void> {
  return reporting(options.showErrors, () => openOne(options));
}

/** Files opened in another app never report that they were closed. */
let stopLast: (() => void) | undefined;

async function openOne(options: OpenOptions): Promise<void> {
  const { uri, fileName, onClose, onDownloadProgress, downloadOptions } =
    options;
  const localUri = isRemote(uri)
    ? await fetchFile(
        {
          ...downloadOptions,
          uri,
          fileName,
          onProgress: onDownloadProgress,
        },
        true
      )
    : uri;

  // The abort may land after the download finished but before we present.
  if (downloadOptions?.signal?.aborted) {
    throw cancelled();
  }

  const id = createId();
  const menu = followViewerMenu(
    id,
    options,
    (item) => options.onMenuItemPress?.(item),
    (action) => options.onMenuActionComplete?.(action)
  );
  const subscription = Native.onClose((event) => {
    if (event.id === id) {
      stop();
      onClose?.();
      menu.closed();
    }
  });
  const stop = () => {
    menu.remove();
    subscription.remove();
  };

  const externalApp = options.externalApp ?? 'ask';
  try {
    if (localUri === null) {
      await Native.openWebPage({ id, url: uri, externalApp });
    } else {
      await Native.preview({
        id,
        uri: localUri,
        title: options.title ?? fileName,
        subtitle: options.subtitle,
        caption: options.caption,
        externalApp,
        sourceRect: options.sourceRect,
        viewerMenu: viewerMenu(options),
      });
    }
    // Only one can be open at a time.
    stopLast?.();
    stopLast = stop;
  } catch (error) {
    stop();
    throw toQuickViewError(error);
  }
}

function describe({ uri, fileName, thumbnail }: GalleryFile) {
  const name = fileName ?? baseName(uri);
  const isImage = !isRemote(uri) || kindOf(name) === 'image';
  return {
    image: thumbnail ?? (isImage ? uri : ''),
    label: extensionOf(name).toUpperCase(),
  };
}

/**
 * Opens several files, with swiping between them. Resolves once the first one
 * is on screen. The others are downloaded when the user gets near them.
 */
export async function openGallery(options: OpenGalleryOptions): Promise<void> {
  return reporting(options.showErrors, () => openMany(options));
}

const toNativeFile = (file: GalleryFile) => ({
  uri: file.uri,
  title: file.title ?? file.fileName,
  subtitle: file.subtitle,
  caption: file.caption,
  ...describe(file),
});

/** How many files before the end more of them are asked for. */
const NEAR_END = 4;

/** For QuickViewGrid, whose files come from the props of the app. */
export type GalleryLink = {
  onNearEnd: () => void;
  onStart: (gallery: {
    append: (files: GalleryFile[]) => void;
    checkEnd: () => void;
  }) => void;
};

export async function openMany(
  options: OpenGalleryOptions,
  link?: GalleryLink
): Promise<void> {
  const { index = 0, downloadOptions, onError, onEndReached } = options;
  const files = [...options.files];
  const first = files[index];
  if (!first) {
    throw new QuickViewError(
      'E_INVALID_URI',
      `There is no file at index ${index} of ${files.length}.`
    );
  }

  const controller = new AbortController();
  const fetchAt = async (
    position: number,
    onProgress?: DownloadOptions['onProgress']
  ) => {
    const { uri, fileName } = files[position]!;
    const localUri = await fetchFile(
      {
        ...downloadOptions,
        uri,
        fileName,
        onProgress,
        signal: controller.signal,
      },
      true
    );
    if (localUri === null) {
      throw new QuickViewError('E_UNSUPPORTED', `${uri} is a web page.`);
    }
    return localUri;
  };

  const id = createId();
  const started = new Set([index]);
  const load = async (position: number) => {
    const file = files[position];
    if (!file || !isRemote(file.uri) || started.has(position)) {
      return;
    }
    started.add(position);
    try {
      Native.setGalleryFile(id, position, await fetchAt(position));
    } catch (error) {
      if (!controller.signal.aborted) {
        started.delete(position);
        Native.setGalleryFile(id, position, null);
        onError?.(toQuickViewError(error), position);
      }
    }
  };
  const loadAround = (position: number) =>
    [position, position + 1, position - 1].forEach(load);

  let current = index;
  let isAsking = false;
  let hasMore = true;
  const append = (more: GalleryFile[]) => {
    if (more.length > 0 && !controller.signal.aborted) {
      files.push(...more);
      Native.addGalleryFiles(id, more.map(toNativeFile));
      loadAround(current);
    }
  };
  const checkEnd = async (): Promise<void> => {
    if (controller.signal.aborted || files.length - current > NEAR_END) {
      return;
    }
    if (link) {
      link.onNearEnd();
      return;
    }
    if (!onEndReached || isAsking || !hasMore) {
      return;
    }
    isAsking = true;
    let added = false;
    try {
      const more = await onEndReached();
      hasMore = more.length > 0;
      added = hasMore;
      append(more);
    } catch (error) {
      // Asks again when the user moves to another file.
      if (!controller.signal.aborted && (options.showErrors ?? true)) {
        showError(toQuickViewError(error));
      }
    } finally {
      isAsking = false;
    }
    if (added) {
      await checkEnd();
    }
  };

  const firstUri = isRemote(first.uri)
    ? await fetchAt(index, options.onDownloadProgress)
    : first.uri;

  const menu = followViewerMenu(
    id,
    options,
    (item, position) =>
      options.onMenuItemPress?.(item, files[position]!, position),
    (action, position) =>
      options.onMenuActionComplete?.(action, files[position]!, position)
  );
  const subscriptions = [
    menu,
    Native.onIndexChange((event) => {
      if (event.id === id) {
        current = event.index;
        loadAround(current);
        checkEnd();
        options.onIndexChange?.(event.index);
      }
    }),
    Native.onClose((event) => {
      if (event.id === id) {
        stop();
        options.onClose?.();
        menu.closed();
      }
    }),
  ];
  const stop = () => {
    controller.abort();
    subscriptions.forEach((subscription) => subscription.remove());
  };

  try {
    await Native.openGallery(
      id,
      files.map((file, position) => ({
        ...toNativeFile(file),
        ...(position === index && { uri: firstUri }),
      })),
      index,
      options.sourceRect ?? null,
      files.length > 1 && (options.showThumbnails ?? true),
      viewerMenu(options)
    );
  } catch (error) {
    stop();
    throw toQuickViewError(error);
  }
  loadAround(index);
  link?.onStart({ append, checkEnd });
  checkEnd();
}

/** Whether this file type can be previewed inside the app. */
export async function canPreview(options: CanPreviewOptions): Promise<boolean> {
  try {
    return await Native.canPreview(options.uri, options.mimeType ?? null);
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Opens the share sheet. Resolves to false if the user dismissed it. */
export async function share(options: ShareOptions): Promise<boolean> {
  if (isRemote(options.uri)) {
    throw new QuickViewError(
      'E_INVALID_URI',
      'share() needs a local file. Call download() first.'
    );
  }
  try {
    return await Native.share(options.uri);
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/**
 * Saves a file to the device. On iOS, photos and videos go to Photos, and the
 * user chooses a folder for other files. On Android, they go to Pictures,
 * Movies, Music or Downloads. Resolves to false if the user cancels.
 */
export async function save(options: SaveOptions): Promise<boolean> {
  if (isRemote(options.uri)) {
    throw new QuickViewError(
      'E_INVALID_URI',
      'save() needs a local file. Call download() first.'
    );
  }
  try {
    return await Native.save(options.uri);
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Copies a file, so that it can be pasted in another app. */
export async function copy(options: CopyOptions): Promise<void> {
  if (isRemote(options.uri)) {
    throw new QuickViewError(
      'E_INVALID_URI',
      'copy() needs a local file. Call download() first.'
    );
  }
  try {
    await Native.copy(options.uri);
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Unpacks a ZIP into the cache, and returns every file in it. */
export async function unzip(options: UnzipOptions): Promise<ZipEntry[]> {
  if (isRemote(options.uri)) {
    throw new QuickViewError(
      'E_INVALID_URI',
      'unzip() needs a local file. Call download() first.'
    );
  }
  try {
    return await Native.unzip(options.uri, options.password ?? null);
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Asks for the password as often as needed. Null if the user cancels. */
export async function unzipAsking(
  uri: string,
  name: string
): Promise<ZipEntry[] | null> {
  let password: string | undefined;
  for (;;) {
    try {
      return await unzip({ uri, password });
    } catch (error) {
      if (toQuickViewError(error).code !== 'E_PASSWORD') {
        throw error;
      }
    }
    const message =
      password === undefined
        ? `${name} is protected.`
        : "That password didn't work. Try again.";
    const answer = await Native.askPassword(
      'Password',
      message,
      'Open',
      'Cancel'
    );
    // Cancelled. An empty answer from iOS arrives as undefined, not null.
    if (answer == null) {
      return null;
    }
    password = answer;
  }
}

/**
 * Creates a small image of a file and returns its file:// URI. Rejects with
 * E_UNSUPPORTED for files that have none, so show an icon for those.
 */
export async function getThumbnail(options: ThumbnailOptions): Promise<string> {
  if (!canMakeThumbnail(options.uri)) {
    throw new QuickViewError(
      'E_INVALID_URI',
      'getThumbnail() needs a local file or the URL of a video. Call download() first.'
    );
  }
  try {
    return await Native.getThumbnail(
      options.uri,
      options.width,
      options.height
    );
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Whether something was copied. Doesn't read it, so no permission prompt. */
export async function hasClipboardContent({
  onlyNew = false,
}: ClipboardContentOptions = {}): Promise<boolean> {
  try {
    return await Native.hasClipboardContent(onlyNew);
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/**
 * Returns what was copied: an http(s) link as it is, or a file:// URI for a
 * file, image or text. Resolves to null if there is nothing usable.
 *
 * Call this only when the user asks for it. iOS may ask them for permission,
 * and Android tells them the clipboard was read.
 */
export async function readClipboard(): Promise<string | null> {
  try {
    // iOS sends undefined when native resolves to nil.
    return (await Native.readClipboard()) ?? null;
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Previews what was copied. Resolves to false if there is nothing to show. */
export async function openClipboard(
  options: OpenClipboardOptions = {}
): Promise<boolean> {
  const uri = await readClipboard();
  if (uri === null) {
    return false;
  }
  await open({ ...options, uri });
  return true;
}

/**
 * Lets the user pick files, or photos and videos, with the system's own picker.
 * Needs no permission. Resolves to an empty array if the user cancels.
 */
export async function pick(options: PickOptions = {}): Promise<PickedFile[]> {
  const { type = 'file', multiple = false, mimeTypes = [] } = options;
  try {
    const files = await Native.pick(type === 'media', multiple, mimeTypes);
    return files.map((file) => ({ ...file, mimeType: file.mimeType ?? null }));
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/** Bytes on the device that clearCache() would free. */
export async function getCacheSize(): Promise<number> {
  try {
    return await Native.getCacheSize();
  } catch (error) {
    throw toQuickViewError(error);
  }
}

/**
 * Deletes everything this library has downloaded, pasted or generated from the
 * device. Files that belong to your app or the user are never touched.
 */
export async function clearCache(): Promise<void> {
  try {
    await Native.clearCache();
  } catch (error) {
    throw toQuickViewError(error);
  }
}
