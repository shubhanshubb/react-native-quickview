#import "QuickviewModule.h"

#import "QuickviewInterface.h"

// Defined in ios/swift/QuickviewImpl.swift.
@interface QuickviewImpl : NSObject <QuickviewInterface>
@end

// React Native's generated module interface is C++, so this file can't be
// Swift. Keep it to forwarding calls; the logic lives in ios/swift.
@implementation QuickviewModule {
  QuickviewImpl *_impl;
}

+ (NSString *)moduleName
{
  return @"Quickview";
}

- (instancetype)init
{
  if (self = [super init]) {
    _impl = [QuickviewImpl new];
  }
  return self;
}

- (void)invalidate
{
  [_impl invalidate];
}

- (std::shared_ptr<facebook::react::TurboModule>)getTurboModule:
    (const facebook::react::ObjCTurboModule::InitParams &)params
{
  return std::make_shared<facebook::react::NativeQuickviewSpecJSI>(params);
}

static void (^rejecter(RCTPromiseRejectBlock reject))(NSString *, NSString *)
{
  return ^(NSString *code, NSString *message) {
    reject(code, message, nil);
  };
}

static CGRect rectFrom(id<NSObject> value)
{
  if (![value isKindOfClass:[NSDictionary class]]) {
    return CGRectNull;
  }
  NSDictionary *rect = (NSDictionary *)value;
  return CGRectMake(
      [rect[@"x"] doubleValue], [rect[@"y"] doubleValue], [rect[@"width"] doubleValue], [rect[@"height"] doubleValue]);
}

- (void)preview:(JS::NativeQuickview::NativePreviewOptions &)options
        resolve:(RCTPromiseResolveBlock)resolve
         reject:(RCTPromiseRejectBlock)reject
{
  NSString *identifier = options.id_();
  __weak __typeof(self) weakSelf = self;
  [_impl previewWithUri:options.uri()
                  title:options.title()
             sourceRect:rectFrom(options.sourceRect())
             viewerMenu:(NSDictionary *)options.viewerMenu()
           onMenuSelect:^(NSString *item, NSInteger current, NSString *uri) {
                  [weakSelf emitOnViewerMenuSelect:@{@"id" : identifier, @"index" : @(current), @"item" : item, @"uri" : uri}];
                }
                onClose:^{
                  [weakSelf emitOnClose:@{@"id" : identifier}];
                }
                resolve:resolve
                 reject:rejecter(reject)];
}

- (void)openGallery:(NSString *)identifier
              files:(NSArray *)files
              index:(double)index
         sourceRect:(NSDictionary *)sourceRect
         thumbnails:(BOOL)thumbnails
         viewerMenu:(NSDictionary *)viewerMenu
            resolve:(RCTPromiseResolveBlock)resolve
             reject:(RCTPromiseRejectBlock)reject
{
  __weak __typeof(self) weakSelf = self;
  [_impl openGalleryWithId:identifier
      files:files
      index:(NSInteger)index
      sourceRect:rectFrom(sourceRect)
      thumbnails:thumbnails
      viewerMenu:viewerMenu
      onMenuSelect:^(NSString *item, NSInteger current, NSString *uri) {
        [weakSelf emitOnViewerMenuSelect:@{@"id" : identifier, @"index" : @(current), @"item" : item, @"uri" : uri}];
      }
      onIndexChange:^(NSInteger current) {
        [weakSelf emitOnIndexChange:@{@"id" : identifier, @"index" : @(current)}];
      }
      onClose:^{
        [weakSelf emitOnClose:@{@"id" : identifier}];
      }
      resolve:resolve
      reject:rejecter(reject)];
}

- (void)addGalleryFiles:(NSString *)identifier files:(NSArray *)files
{
  [_impl addGalleryFilesWithId:identifier files:files];
}

- (void)setGalleryFile:(NSString *)identifier index:(double)index uri:(NSString *)uri
{
  [_impl setGalleryFileWithId:identifier index:(NSInteger)index uri:uri];
}

- (void)openWebPage:(JS::NativeQuickview::NativeWebPageOptions &)options
            resolve:(RCTPromiseResolveBlock)resolve
             reject:(RCTPromiseRejectBlock)reject
{
  NSString *identifier = options.id_();
  __weak __typeof(self) weakSelf = self;
  [_impl openWebPageWithUrl:options.url()
                    onClose:^{
                      [weakSelf emitOnClose:@{@"id" : identifier}];
                    }
                    resolve:resolve
                     reject:rejecter(reject)];
}

- (void)canPreview:(NSString *)uri
          mimeType:(NSString *)mimeType
           resolve:(RCTPromiseResolveBlock)resolve
            reject:(RCTPromiseRejectBlock)reject
{
  [_impl canPreviewWithUri:uri mimeType:mimeType resolve:resolve reject:rejecter(reject)];
}

- (void)download:(JS::NativeQuickview::NativeDownloadOptions &)options
         resolve:(RCTPromiseResolveBlock)resolve
          reject:(RCTPromiseRejectBlock)reject
{
  NSString *identifier = options.id_();
  __weak __typeof(self) weakSelf = self;
  [_impl downloadWithId:identifier
                    url:options.url()
               fileName:options.fileName()
                headers:(NSDictionary *)options.headers()
                timeout:options.timeout().value_or(0)
                maxSize:options.maxSize().value_or(0)
               useCache:options.useCache()
           skipWebPages:options.skipWebPages()
             onProgress:^(int64_t bytesWritten, int64_t totalBytes) {
               [weakSelf emitOnDownloadProgress:@{
                 @"id" : identifier,
                 @"bytesWritten" : @(bytesWritten),
                 @"totalBytes" : @(totalBytes),
               }];
             }
                resolve:resolve
                 reject:rejecter(reject)];
}

- (void)cancelDownload:(NSString *)identifier
{
  [_impl cancelDownloadWithId:identifier];
}

- (void)share:(NSString *)uri resolve:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject
{
  [_impl shareWithUri:uri resolve:resolve reject:rejecter(reject)];
}

- (void)save:(NSString *)uri resolve:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject
{
  [_impl saveWithUri:uri resolve:resolve reject:rejecter(reject)];
}

- (void)copy:(NSString *)uri resolve:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject
{
  [_impl copyWithUri:uri resolve:resolve reject:rejecter(reject)];
}

- (void)unzip:(NSString *)uri
     password:(NSString *)password
      resolve:(RCTPromiseResolveBlock)resolve
       reject:(RCTPromiseRejectBlock)reject
{
  [_impl unzipWithUri:uri password:password resolve:resolve reject:rejecter(reject)];
}

- (void)askPassword:(NSString *)title
            message:(NSString *)message
            confirm:(NSString *)confirm
             cancel:(NSString *)cancel
            resolve:(RCTPromiseResolveBlock)resolve
             reject:(RCTPromiseRejectBlock)reject
{
  [_impl askPasswordWithTitle:title
                      message:message
                      confirm:confirm
                       cancel:cancel
                      resolve:resolve
                       reject:rejecter(reject)];
}

- (void)showToast:(NSString *)message
{
  [_impl showToast:message];
}

- (void)hasClipboardContent:(BOOL)onlyNew
                    resolve:(RCTPromiseResolveBlock)resolve
                     reject:(RCTPromiseRejectBlock)reject
{
  [_impl hasClipboardContentOnlyNew:onlyNew resolve:resolve reject:rejecter(reject)];
}

- (void)readClipboard:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject
{
  [_impl readClipboardWithResolve:resolve reject:rejecter(reject)];
}

- (void)pick:(BOOL)media
     multiple:(BOOL)multiple
    mimeTypes:(NSArray *)mimeTypes
      resolve:(RCTPromiseResolveBlock)resolve
       reject:(RCTPromiseRejectBlock)reject
{
  [_impl pickMedia:media multiple:multiple mimeTypes:mimeTypes resolve:resolve reject:rejecter(reject)];
}

- (void)getThumbnail:(NSString *)uri
               width:(double)width
              height:(double)height
             resolve:(RCTPromiseResolveBlock)resolve
              reject:(RCTPromiseRejectBlock)reject
{
  [_impl thumbnailWithUri:uri size:CGSizeMake(width, height) resolve:resolve reject:rejecter(reject)];
}

- (void)getCacheSize:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject
{
  [_impl cacheSizeWithResolve:resolve reject:rejecter(reject)];
}

- (void)clearCache:(RCTPromiseResolveBlock)resolve reject:(RCTPromiseRejectBlock)reject
{
  [_impl clearCacheWithResolve:resolve reject:rejecter(reject)];
}

@end
