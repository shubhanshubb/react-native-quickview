import {
  canPreview,
  clearCache,
  copy,
  download,
  getCacheSize,
  getThumbnail,
  hasClipboardContent,
  open,
  openClipboard,
  openGallery,
  pick,
  readClipboard,
  save,
  share,
} from './api';

const QuickView = {
  open,
  openGallery,
  canPreview,
  download,
  share,
  save,
  copy,
  pick,
  getThumbnail,
  hasClipboardContent,
  readClipboard,
  openClipboard,
  getCacheSize,
  clearCache,
};

export default QuickView;
export {
  QuickViewThumbnail,
  type QuickViewThumbnailProps,
} from './QuickViewThumbnail';
export { QuickViewEmbed, type QuickViewEmbedProps } from './QuickViewEmbed';
export {
  QuickViewGrid,
  type GridFile,
  type GridFilter,
  type QuickViewGridProps,
} from './QuickViewGrid';
export { QuickViewMenu, type QuickViewMenuProps } from './QuickViewMenu';
export type { MenuAction, MenuFile, MenuItem } from './menu';
export { QuickViewError, type QuickViewErrorCode } from './errors';
export type {
  CanPreviewOptions,
  CopyOptions,
  DownloadOptions,
  DownloadProgress,
  GalleryFile,
  OpenClipboardOptions,
  OpenGalleryOptions,
  OpenOptions,
  PickedFile,
  PickOptions,
  SaveOptions,
  ShareOptions,
  SourceRect,
  ThumbnailOptions,
} from './types';
