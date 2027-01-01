import type { MenuAction } from './menu';
import type { ViewerMenuOptions } from './viewerMenu';
import type { QuickViewError } from './errors';

export type DownloadProgress = {
  bytesWritten: number;
  /** null when the server does not report a size. */
  totalBytes: number | null;
  /** From 0 to 1, or null when the total size is unknown. */
  progress: number | null;
};

export type DownloadOptions = {
  /** An http(s) URL. */
  uri: string;
  /** Name to save the file under. Its extension decides how it is previewed. */
  fileName?: string;
  headers?: Record<string, string>;
  /** Milliseconds without receiving data before the request fails. */
  timeout?: number;
  /** Maximum size in bytes. */
  maxSize?: number;
  /** Reuse a previously downloaded copy. Default: true. */
  cacheFile?: boolean;
  signal?: AbortSignal;
  onProgress?: (progress: DownloadProgress) => void;
};

/** A position in the window, in dp/points. `measureInWindow` gives you this. */
export type SourceRect = {
  x: number;
  y: number;
  width: number;
  height: number;
  /** Corner radius of the thumbnail. Android only. */
  borderRadius?: number;
};

export type OpenOptions = ViewerMenuOptions & {
  /** One of `menuItems` was chosen while the file was open. */
  onMenuItemPress?: (id: string) => void;
  /** Share, Save or Copy has finished, and the user didn't cancel it. */
  onMenuActionComplete?: (action: MenuAction) => void;
  /**
   * Shows a short message if it can't be opened, such as for a damaged file.
   * The error is thrown either way. Default: true.
   */
  showErrors?: boolean;
  /**
   * A file:// URI, an absolute path, or an http(s) URL. A link to a web page
   * opens in the system's in-app browser, without your `headers`. Set
   * `fileName` to always treat the link as a file.
   */
  uri: string;
  /** For remote files, the name to save under. Also the title if none is set. */
  fileName?: string;
  /** Shown instead of the file name. */
  title?: string;
  /** Shown under the title, such as "Asha, 2:41 PM". Android only. */
  subtitle?: string;
  /** Shown below the file, such as the message it came with. Android only. */
  caption?: string;
  /** Where the tapped thumbnail is, so the preview can grow out of it. */
  sourceRect?: SourceRect;
  /**
   * What to do with files that can't be previewed in the app. Android only;
   * on iOS these always fail with E_UNSUPPORTED. Default: 'ask'.
   * - 'ask': ask the user before opening another app. Declining rejects with
   *   E_CANCELLED.
   * - 'open': open another app right away.
   * - 'never': reject with E_UNSUPPORTED.
   *
   * onClose is not called for files opened in another app.
   */
  externalApp?: 'ask' | 'open' | 'never';
  onClose?: () => void;
  /** Used only when `uri` is remote. */
  onDownloadProgress?: (progress: DownloadProgress) => void;
  downloadOptions?: Pick<
    DownloadOptions,
    'headers' | 'timeout' | 'maxSize' | 'cacheFile' | 'signal'
  >;
};

export type GalleryFile = Pick<
  OpenOptions,
  'uri' | 'fileName' | 'title' | 'subtitle' | 'caption'
> & {
  /** A small image, local or remote. Photos and local files don't need one. */
  thumbnail?: string;
};

export type OpenGalleryOptions = Pick<
  OpenOptions,
  'sourceRect' | 'onClose' | 'onDownloadProgress'
> &
  ViewerMenuOptions & {
    /** One of `menuItems` was chosen while this file was open. */
    onMenuItemPress?: (id: string, file: GalleryFile, index: number) => void;
    /** Share, Save or Copy has finished, and the user didn't cancel it. */
    onMenuActionComplete?: (
      action: MenuAction,
      file: GalleryFile,
      index: number
    ) => void;
    /**
     * Shows a short message if it can't be opened, such as for a damaged file.
     * The error is thrown either way. Default: true.
     */
    showErrors?: boolean;
    files: GalleryFile[];
    /** The file to open first. Default: 0. */
    index?: number;
    /** A row of small images to jump to any file. Default: true. */
    showThumbnails?: boolean;
    onIndexChange?: (index: number) => void;
    /**
     * Called a few files before the end. Return the next files, for example from
     * your API, and they are added. Return an empty array if there are no more.
     */
    onEndReached?: () => Promise<GalleryFile[]>;
    /**
     * Called when a remote file can't be downloaded while the gallery is open.
     * It is tried again when the user swipes back to it.
     */
    onError?: (error: QuickViewError, index: number) => void;
    /** Used for every remote file, so headers go to all of their servers. */
    downloadOptions?: Pick<
      DownloadOptions,
      'headers' | 'timeout' | 'maxSize' | 'cacheFile'
    >;
  };

export type OpenClipboardOptions = Omit<OpenOptions, 'uri' | 'fileName'>;

export type ClipboardContentOptions = {
  /**
   * `true` only once for everything that is copied, also after a restart. Use
   * it to offer a preview without asking again and again. Default: false.
   */
  onlyNew?: boolean;
};

export type PickOptions = {
  /**
   * - 'file': the file picker, for any type of file. The default.
   * - 'media': the photo picker, for photos and videos.
   */
  type?: 'file' | 'media';
  /** Let the user pick more than one. Default: false. */
  multiple?: boolean;
  /**
   * What can be picked, such as `['application/pdf']` or `['image/*']`. With
   * 'media' this can only limit it to photos or to videos.
   */
  mimeTypes?: string[];
};

export type PickedFile = {
  /** A copy in the cache. clearCache() deletes it. */
  uri: string;
  name: string;
  /** Bytes. */
  size: number;
  mimeType: string | null;
};

export type ThumbnailOptions = {
  /** A local file, or the URL of a video. Download other files first. */
  uri: string;
  /** Size to fit inside, in dp/points. */
  width: number;
  height: number;
};

export type CanPreviewOptions = {
  uri: string;
  mimeType?: string;
};

export type ShareOptions = {
  /** A local file. Download remote files first. */
  uri: string;
};

export type SaveOptions = {
  /** A local file. Download remote files first. */
  uri: string;
};

export type UnzipOptions = {
  /** A local file. Download remote files first. */
  uri: string;
  /** Rejects with E_PASSWORD if the ZIP needs one, or if this one is wrong. */
  password?: string;
};

export type ZipEntry = {
  /** A copy in the cache. clearCache() deletes it. */
  uri: string;
  /** Inside the ZIP, such as 'photos/beach.jpg'. */
  path: string;
  /** Bytes. */
  size: number;
};

export type CopyOptions = {
  /** A local file. Download remote files first. */
  uri: string;
};
