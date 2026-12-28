#import "QuickviewEmbedView.h"

#import <React/RCTConversions.h>
#import <react/renderer/components/QuickviewSpec/ComponentDescriptors.h>
#import <react/renderer/components/QuickviewSpec/EventEmitters.h>
#import <react/renderer/components/QuickviewSpec/Props.h>

#import "QuickviewInterface.h"

using namespace facebook::react;

// Defined in ios/swift/QuickviewEmbedImpl.swift.
@interface QuickviewEmbedImpl : UIView <QuickviewEmbedInterface>
@end

// Fabric views are C++, so this can't be Swift. It only forwards.
@implementation QuickviewEmbedView {
  QuickviewEmbedImpl *_impl;
  std::string _uri;
}

+ (ComponentDescriptorProvider)componentDescriptorProvider
{
  return concreteComponentDescriptorProvider<QuickviewEmbedViewComponentDescriptor>();
}

- (instancetype)initWithFrame:(CGRect)frame
{
  if (self = [super initWithFrame:frame]) {
    static const auto defaultProps = std::make_shared<const QuickviewEmbedViewProps>();
    _props = defaultProps;
    _impl = [QuickviewEmbedImpl new];
    __weak __typeof(self) weakSelf = self;
    _impl.onLoad = ^{
      [weakSelf emitLoad];
    };
    _impl.onError = ^(NSString *code, NSString *message) {
      [weakSelf emitErrorWithCode:code message:message];
    };
    self.contentView = _impl;
  }
  return self;
}

/// The event emitter is only set after the props, so errors can't be sent
/// before this.
- (void)finalizeUpdates:(RNComponentViewUpdateMask)updateMask
{
  [super finalizeUpdates:updateMask];
  const auto &uri = std::static_pointer_cast<const QuickviewEmbedViewProps>(_props)->uri;
  if (uri != _uri) {
    _uri = uri;
    [_impl showWithUri:uri.empty() ? nil : RCTNSStringFromString(uri)];
  }
}

- (void)prepareForRecycle
{
  [super prepareForRecycle];
  _uri.clear();
  [_impl showWithUri:nil];
}

- (void)emitLoad
{
  if (_eventEmitter) {
    std::static_pointer_cast<const QuickviewEmbedViewEventEmitter>(_eventEmitter)->onFileLoad({});
  }
}

- (void)emitErrorWithCode:(NSString *)code message:(NSString *)message
{
  if (_eventEmitter) {
    std::static_pointer_cast<const QuickviewEmbedViewEventEmitter>(_eventEmitter)
        ->onFileError({.code = RCTStringFromNSString(code), .message = RCTStringFromNSString(message)});
  }
}

@end
