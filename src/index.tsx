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
  unzip,
} from './api';

const QuickView = {
  open,
  openGallery,
  canPreview,
  download,
  share,
  save,
  copy,
  unzip,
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
export {
  QuickViewCollage,
  type QuickViewCollageProps,
} from './QuickViewCollage';
export { QuickViewMenu, type QuickViewMenuProps } from './QuickViewMenu';
export { QuickViewPaste, type QuickViewPasteProps } from './QuickViewPaste';
export { QuickViewLink, type QuickViewLinkProps } from './QuickViewLink';
export { findLink } from './linkPreview';
export type { MenuAction, MenuFile, MenuItem } from './menu';
export { QuickViewError, type QuickViewErrorCode } from './errors';
export type {
  CanPreviewOptions,
  ClipboardContentOptions,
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
  UnzipOptions,
  ZipEntry,
} from './types';
