#import "QuickviewPasteView.h"

#import <React/RCTConversions.h>
#import <react/renderer/components/QuickviewSpec/ComponentDescriptors.h>
#import <react/renderer/components/QuickviewSpec/EventEmitters.h>
#import <react/renderer/components/QuickviewSpec/Props.h>

#import "QuickviewInterface.h"

using namespace facebook::react;

// Defined in ios/swift/PasteInput.swift.
@interface QuickviewPasteImpl : NSObject <QuickviewPasteInterface>
@end

// Fabric views are C++, so this can't be Swift. It only forwards.
@implementation QuickviewPasteView {
  QuickviewPasteImpl *_impl;
}

+ (ComponentDescriptorProvider)componentDescriptorProvider
{
  return concreteComponentDescriptorProvider<QuickviewPasteViewComponentDescriptor>();
}

- (instancetype)initWithFrame:(CGRect)frame
{
  if (self = [super initWithFrame:frame]) {
    static const auto defaultProps = std::make_shared<const QuickviewPasteViewProps>();
    _props = defaultProps;
    _impl = [QuickviewPasteImpl new];
    [_impl attachToView:self];
    __weak __typeof(self) weakSelf = self;
    _impl.onPaste = ^(NSString *uri, NSString *name, double size, NSString *mimeType) {
      if (auto emitter = [weakSelf emitter]) {
        emitter->onFilePaste({
            .uri = RCTStringFromNSString(uri),
            .name = RCTStringFromNSString(name),
            .size = size,
            .mimeType = RCTStringFromNSString(mimeType),
        });
      }
    };
    _impl.onError = ^(NSString *code, NSString *message) {
      if (auto emitter = [weakSelf emitter]) {
        emitter->onPasteError({.code = RCTStringFromNSString(code), .message = RCTStringFromNSString(message)});
      }
    };
  }
  return self;
}

- (std::shared_ptr<const QuickviewPasteViewEventEmitter>)emitter
{
  return std::static_pointer_cast<const QuickviewPasteViewEventEmitter>(_eventEmitter);
}

@end
