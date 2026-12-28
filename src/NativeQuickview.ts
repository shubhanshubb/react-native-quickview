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
  canPreview(uri: string, mimeType: string | null): Promise<boolean>;
  openWebPage(options: NativeWebPageOptions): Promise<void>;
  download(options: NativeDownloadOptions): Promise<string | null>;
  cancelDownload(id: string): void;
  share(uri: string): Promise<boolean>;
  clearCache(): Promise<void>;
  /** Bytes. */
  getCacheSize(): Promise<number>;
  hasClipboardContent(): Promise<boolean>;
  /** A file:// URI, an http(s) link, or null when there is nothing to show. */
  readClipboard(): Promise<string | null>;
  getThumbnail(uri: string, width: number, height: number): Promise<string>;

  readonly onDownloadProgress: CodegenTypes.EventEmitter<NativeProgressEvent>;
  readonly onClose: CodegenTypes.EventEmitter<NativeCloseEvent>;
}

export default TurboModuleRegistry.getEnforcing<Spec>('Quickview');
