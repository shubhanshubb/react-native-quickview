#import <CoreGraphics/CoreGraphics.h>
#import <Foundation/Foundation.h>
#import <UIKit/UIKit.h>

NS_ASSUME_NONNULL_BEGIN

typedef void (^QuickviewResolve)(id _Nullable value);
typedef void (^QuickviewReject)(NSString *code, NSString *message);

/// What QuickviewModule.mm calls and QuickviewImpl.swift implements. The bridge
/// can't import Swift's generated header under SwiftPM, because Xcode disables
/// modules for C++ files, so both sides are checked against this instead.
@protocol QuickviewInterface <NSObject>

/// `sourceRect` is in window coordinates, or CGRectNull.
- (void)previewWithUri:(NSString *)uri
                 title:(nullable NSString *)title
            sourceRect:(CGRect)sourceRect
            viewerMenu:(NSDictionary<NSString *, id> *)viewerMenu
          onMenuSelect:(void (^)(NSString *item, NSInteger index, NSString *uri))onMenuSelect
               onClose:(void (^)(void))onClose
               resolve:(QuickviewResolve)resolve
                reject:(QuickviewReject)reject
    NS_SWIFT_NAME(preview(uri:title:sourceRect:viewerMenu:onMenuSelect:onClose:resolve:reject:));

/// Each file is NativeGalleryFile from NativeQuickview.ts.
- (void)openGalleryWithId:(NSString *)identifier
                    files:(NSArray<NSDictionary<NSString *, id> *> *)files
                    index:(NSInteger)index
               sourceRect:(CGRect)sourceRect
               thumbnails:(BOOL)thumbnails
               viewerMenu:(NSDictionary<NSString *, id> *)viewerMenu
             onMenuSelect:(void (^)(NSString *item, NSInteger index, NSString *uri))onMenuSelect
            onIndexChange:(void (^)(NSInteger index))onIndexChange
                  onClose:(void (^)(void))onClose
                  resolve:(QuickviewResolve)resolve
                   reject:(QuickviewReject)reject
    NS_SWIFT_NAME(openGallery(id:files:index:sourceRect:thumbnails:viewerMenu:onMenuSelect:onIndexChange:onClose:resolve:reject:));

/// Adds to the end of the open gallery.
- (void)addGalleryFilesWithId:(NSString *)identifier
                        files:(NSArray<NSDictionary<NSString *, id> *> *)files NS_SWIFT_NAME(addGalleryFiles(id:files:));

/// A nil `uri` means the file can't be shown.
- (void)setGalleryFileWithId:(NSString *)identifier
                       index:(NSInteger)index
                         uri:(nullable NSString *)uri NS_SWIFT_NAME(setGalleryFile(id:index:uri:));

/// Shows an http(s) page in the system's in-app browser.
- (void)openWebPageWithUrl:(NSString *)url
                   onClose:(void (^)(void))onClose
                   resolve:(QuickviewResolve)resolve
                    reject:(QuickviewReject)reject NS_SWIFT_NAME(openWebPage(url:onClose:resolve:reject:));

- (void)canPreviewWithUri:(NSString *)uri
                 mimeType:(nullable NSString *)mimeType
                  resolve:(QuickviewResolve)resolve
                   reject:(QuickviewReject)reject NS_SWIFT_NAME(canPreview(uri:mimeType:resolve:reject:));

- (void)hasClipboardContentOnlyNew:(BOOL)onlyNew
                           resolve:(QuickviewResolve)resolve
                            reject:(QuickviewReject)reject NS_SWIFT_NAME(hasClipboardContent(onlyNew:resolve:reject:));

- (void)readClipboardWithResolve:(QuickviewResolve)resolve
                          reject:(QuickviewReject)reject NS_SWIFT_NAME(readClipboard(resolve:reject:));

/// Shows the photo picker if `media`, or else the file picker. Resolves to an
/// array of NativePickedFile from NativeQuickview.ts, empty if cancelled.
- (void)pickMedia:(BOOL)media
         multiple:(BOOL)multiple
        mimeTypes:(NSArray<NSString *> *)mimeTypes
          resolve:(QuickviewResolve)resolve
           reject:(QuickviewReject)reject NS_SWIFT_NAME(pick(media:multiple:mimeTypes:resolve:reject:));

- (void)thumbnailWithUri:(NSString *)uri
                    size:(CGSize)size
                 resolve:(QuickviewResolve)resolve
                  reject:(QuickviewReject)reject NS_SWIFT_NAME(thumbnail(uri:size:resolve:reject:));

/// `timeout` is in seconds and `maxSize` in bytes. Both are ignored when 0.
/// With `skipWebPages`, resolves to nil if the link is a web page.
- (void)downloadWithId:(NSString *)identifier
                   url:(NSString *)url
              fileName:(nullable NSString *)fileName
               headers:(nullable NSDictionary<NSString *, id> *)headers
               timeout:(double)timeout
               maxSize:(double)maxSize
              useCache:(BOOL)useCache
          skipWebPages:(BOOL)skipWebPages
            onProgress:(void (^)(int64_t bytesWritten, int64_t totalBytes))onProgress
               resolve:(QuickviewResolve)resolve
                reject:(QuickviewReject)reject
    NS_SWIFT_NAME(download(id:url:fileName:headers:timeout:maxSize:useCache:skipWebPages:onProgress:resolve:reject:));

- (void)cancelDownloadWithId:(NSString *)identifier NS_SWIFT_NAME(cancelDownload(id:));

- (void)shareWithUri:(NSString *)uri
             resolve:(QuickviewResolve)resolve
              reject:(QuickviewReject)reject NS_SWIFT_NAME(share(uri:resolve:reject:));

/// Resolves to false if the user cancels.
- (void)saveWithUri:(NSString *)uri
            resolve:(QuickviewResolve)resolve
             reject:(QuickviewReject)reject NS_SWIFT_NAME(save(uri:resolve:reject:));

- (void)copyWithUri:(NSString *)uri
            resolve:(QuickviewResolve)resolve
             reject:(QuickviewReject)reject NS_SWIFT_NAME(copy(uri:resolve:reject:));

/// Resolves to an array of NativeZipEntry from NativeQuickview.ts.
- (void)unzipWithUri:(NSString *)uri
            password:(nullable NSString *)password
             resolve:(QuickviewResolve)resolve
              reject:(QuickviewReject)reject NS_SWIFT_NAME(unzip(uri:password:resolve:reject:));

/// Resolves to nil if the user cancels.
- (void)askPasswordWithTitle:(NSString *)title
                     message:(NSString *)message
                     confirm:(NSString *)confirm
                      cancel:(NSString *)cancel
                     resolve:(QuickviewResolve)resolve
                      reject:(QuickviewReject)reject
    NS_SWIFT_NAME(askPassword(title:message:confirm:cancel:resolve:reject:));

- (void)showToast:(NSString *)message NS_SWIFT_NAME(showToast(_:));

- (void)clearCacheWithResolve:(QuickviewResolve)resolve
                       reject:(QuickviewReject)reject NS_SWIFT_NAME(clearCache(resolve:reject:));

- (void)cacheSizeWithResolve:(QuickviewResolve)resolve
                      reject:(QuickviewReject)reject NS_SWIFT_NAME(cacheSize(resolve:reject:));

- (void)invalidate;

@end

/// What QuickviewEmbedView.mm calls and QuickviewEmbedImpl.swift implements.
@protocol QuickviewEmbedInterface <NSObject>

@property (nonatomic, copy, nullable) void (^onLoad)(void);
@property (nonatomic, copy, nullable) void (^onError)(NSString *code, NSString *message);

/// Nil shows nothing.
- (void)showWithUri:(nullable NSString *)uri NS_SWIFT_NAME(show(uri:));

@end

/// What QuickviewGridView.mm calls and QuickviewGridImpl.swift implements.
@protocol QuickviewGridInterface <NSObject>

/// `rect` is in window coordinates.
@property (nonatomic, copy, nullable) void (^onPress)(NSInteger index, CGRect rect);
@property (nonatomic, copy, nullable) void (^onFilter)(NSInteger index);
@property (nonatomic, copy, nullable) void (^onEnd)(void);

/// Each file is GridFile from QuickviewGridViewNativeComponent.ts.
/// `count` includes the files that the filter hides.
- (void)showWithFiles:(NSArray<NSDictionary<NSString *, id> *> *)files
                count:(NSInteger)count
              headers:(NSDictionary<NSString *, NSString *> *)headers NS_SWIFT_NAME(show(files:count:headers:));
@property (nonatomic) BOOL showsScrollBar;
/// Each has the `index` of a file, and a `title`.
- (void)setDates:(NSArray<NSDictionary<NSString *, id> *> *)dates NS_SWIFT_NAME(setDates(_:));

/// `layout` is 'grid', 'mosaic' or 'list'.
- (void)arrangeWithLayout:(NSString *)layout
                  columns:(NSInteger)columns
                  spacing:(CGFloat)spacing
             cornerRadius:(CGFloat)cornerRadius
                tileColor:(nullable UIColor *)tileColor
    NS_SWIFT_NAME(arrange(layout:columns:spacing:cornerRadius:tileColor:));

/// No titles hides the bar.
- (void)setFilters:(NSArray<NSString *> *)titles selected:(NSInteger)selected NS_SWIFT_NAME(setFilters(_:selected:));

/// Each entry is a MenuEntry from QuickviewMenuViewNativeComponent.ts.
- (void)setMenu:(NSArray<NSDictionary<NSString *, id> *> *)entries NS_SWIFT_NAME(setMenu(_:));
@property (nonatomic, copy, nullable) void (^onMenu)(NSInteger index, NSString *item);

@end

@protocol QuickviewMenuInterface <NSObject>

@property (nonatomic, copy, nullable) void (^onSelect)(NSString *item);

- (void)attachToView:(UIView *)view NS_SWIFT_NAME(attach(to:));
/// Instead of a long press.
@property (nonatomic) BOOL opensOnPress;
- (void)setMenu:(NSArray<NSDictionary<NSString *, id> *> *)entries NS_SWIFT_NAME(setMenu(_:));

@end

@protocol QuickviewPasteInterface <NSObject>

@property (nonatomic, copy, nullable) void (^onPaste)(NSString *uri, NSString *name, double size, NSString *mimeType);
@property (nonatomic, copy, nullable) void (^onError)(NSString *code, NSString *message);

- (void)attachToView:(UIView *)view NS_SWIFT_NAME(attach(to:));

@end

NS_ASSUME_NONNULL_END
