#import <CoreGraphics/CoreGraphics.h>
#import <Foundation/Foundation.h>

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
               onClose:(void (^)(void))onClose
               resolve:(QuickviewResolve)resolve
                reject:(QuickviewReject)reject 
    NS_SWIFT_NAME(preview(uri:title:sourceRect:onClose:resolve:reject:));

/// Shows an http(s) page in the system's in-app browser.
- (void)openWebPageWithUrl:(NSString *)url
                   onClose:(void (^)(void))onClose
                   resolve:(QuickviewResolve)resolve
                    reject:(QuickviewReject)reject NS_SWIFT_NAME(openWebPage(url:onClose:resolve:reject:));

- (void)canPreviewWithUri:(NSString *)uri
                 mimeType:(nullable NSString *)mimeType
                  resolve:(QuickviewResolve)resolve
                   reject:(QuickviewReject)reject NS_SWIFT_NAME(canPreview(uri:mimeType:resolve:reject:));

- (void)hasClipboardContentWithResolve:(QuickviewResolve)resolve
                                reject:(QuickviewReject)reject NS_SWIFT_NAME(hasClipboardContent(resolve:reject:));

- (void)readClipboardWithResolve:(QuickviewResolve)resolve
                          reject:(QuickviewReject)reject NS_SWIFT_NAME(readClipboard(resolve:reject:));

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

- (void)clearCacheWithResolve:(QuickviewResolve)resolve
                       reject:(QuickviewReject)reject NS_SWIFT_NAME(clearCache(resolve:reject:));

- (void)cacheSizeWithResolve:(QuickviewResolve)resolve
                      reject:(QuickviewReject)reject NS_SWIFT_NAME(cacheSize(resolve:reject:));

- (void)invalidate;

@end

NS_ASSUME_NONNULL_END
