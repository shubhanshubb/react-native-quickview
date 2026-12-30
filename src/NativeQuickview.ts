import {
  TurboModuleRegistry,
  type CodegenTypes,
  type TurboModule,
} from 'react-native';

export type NativeDownloadOptions = {
  id: string;
  url: string;
  fileName?: string;
  headers?: CodegenTypes.UnsafeObject;
  /** Seconds without receiving data before the request fails. */
  timeout?: number;
  maxSize?: number;
  useCache: boolean;
  /** Resolve to null, without saving anything, if the link is a web page. */
  skipWebPages: boolean;
};

export type NativePreviewOptions = {
  id: string;
  uri: string;
  title?: string;
  subtitle?: string;
  caption?: string;
  externalApp: string;
  /** SourceRect from types.ts. */
  sourceRect?: CodegenTypes.UnsafeObject;
  /** ViewerMenu from viewerMenu.ts. */
  viewerMenu: CodegenTypes.UnsafeObject;
};

export type NativeGalleryFile = {
  /** Remote files are passed as they are, and set with setGalleryFile later. */
  uri: string;
  title?: string;
  subtitle?: string;
  caption?: string;
  /** For the row of thumbnails. Empty if there is none until it is downloaded. */
  image: string;
  /** Its extension, in capitals. */
  label: string;
};

export type NativePickedFile = {
  uri: string;
  name: string;
  size: number;
  mimeType?: string;
};

export type NativeZipEntry = {
  uri: string;
  /** Inside the ZIP, such as 'photos/beach.jpg'. */
  path: string;
  size: number;
};

export type NativeIndexEvent = {
  id: string;
  index: number;
};

export type NativeMenuEvent = {
  id: string;
  index: number;
  item: string;
  /** The local file that is showing. Empty if there is none yet. */
  uri: string;
};

export type NativeWebPageOptions = {
  id: string;
  url: string;
  externalApp: string;
};

export type NativeProgressEvent = {
  id: string;
  bytesWritten: number;
  /** -1 when the server does not report a size. */
  totalBytes: number;
};

export type NativeCloseEvent = {
  id: string;
};

export interface Spec extends TurboModule {
  preview(options: NativePreviewOptions): Promise<void>;
  /** The file at `index` must be local. */
  openGallery(
    id: string,
    files: Array<NativeGalleryFile>,
    index: number,
    sourceRect: CodegenTypes.UnsafeObject | null,
    thumbnails: boolean,
    viewerMenu: CodegenTypes.UnsafeObject
  ): Promise<void>;
  /** At the end of the open gallery. */
  addGalleryFiles(id: string, files: Array<NativeGalleryFile>): void;
  /** A downloaded file, or null if it can't be shown. */
  setGalleryFile(id: string, index: number, uri: string | null): void;
  canPreview(uri: string, mimeType: string | null): Promise<boolean>;
  openWebPage(options: NativeWebPageOptions): Promise<void>;
  download(options: NativeDownloadOptions): Promise<string | null>;
  cancelDownload(id: string): void;
  share(uri: string): Promise<boolean>;
  /** Resolves to false if the user cancels. */
  save(uri: string): Promise<boolean>;
  copy(uri: string): Promise<void>;
  /** Every file in a ZIP, unpacked into the cache. */
  unzip(uri: string, password: string | null): Promise<Array<NativeZipEntry>>;
  /** Null if the user cancels. */
  askPassword(
    title: string,
    message: string,
    confirm: string,
    cancel: string
  ): Promise<string | null>;
  showToast(message: string): void;
  clearCache(): Promise<void>;
  /** Bytes. */
  getCacheSize(): Promise<number>;
  hasClipboardContent(onlyNew: boolean): Promise<boolean>;
  /** A file:// URI, an http(s) link, or null when there is nothing to show. */
  readClipboard(): Promise<string | null>;
  /** Resolves to an empty array if the user cancels. */
  pick(
    media: boolean,
    multiple: boolean,
    mimeTypes: Array<string>
  ): Promise<Array<NativePickedFile>>;
  getThumbnail(uri: string, width: number, height: number): Promise<string>;

  readonly onDownloadProgress: CodegenTypes.EventEmitter<NativeProgressEvent>;
  readonly onIndexChange: CodegenTypes.EventEmitter<NativeIndexEvent>;
  readonly onViewerMenuSelect: CodegenTypes.EventEmitter<NativeMenuEvent>;
  readonly onClose: CodegenTypes.EventEmitter<NativeCloseEvent>;
}

export default TurboModuleRegistry.getEnforcing<Spec>('Quickview');
