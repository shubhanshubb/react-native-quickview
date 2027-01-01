#import "QuickviewMenuView.h"

#import <React/RCTConversions.h>
#import <react/renderer/components/QuickviewSpec/ComponentDescriptors.h>
#import <react/renderer/components/QuickviewSpec/EventEmitters.h>
#import <react/renderer/components/QuickviewSpec/Props.h>

#import "QuickviewInterface.h"

using namespace facebook::react;

// Defined in ios/swift/FileMenu.swift.
@interface QuickviewMenuImpl : NSObject <QuickviewMenuInterface>
@end

// Fabric views are C++, so this can't be Swift. It only forwards.
@implementation QuickviewMenuView {
  QuickviewMenuImpl *_impl;
  /// UIKit takes the lifted view out of its superview, and puts it back at
  /// another index. React Native doesn't accept that for its own views.
  UIView *_content;
}

+ (ComponentDescriptorProvider)componentDescriptorProvider
{
  return concreteComponentDescriptorProvider<QuickviewMenuViewComponentDescriptor>();
}

- (instancetype)initWithFrame:(CGRect)frame
{
  if (self = [super initWithFrame:frame]) {
    static const auto defaultProps = std::make_shared<const QuickviewMenuViewProps>();
    _props = defaultProps;
    _impl = [QuickviewMenuImpl new];
    _content = [[UIView alloc] initWithFrame:self.bounds];
    _content.autoresizingMask = UIViewAutoresizingFlexibleWidth | UIViewAutoresizingFlexibleHeight;
    [self addSubview:_content];
    [_impl attachToView:_content];
    __weak __typeof(self) weakSelf = self;
    _impl.onSelect = ^(NSString *item) {
      if (auto emitter = [weakSelf emitter]) {
        emitter->onMenuSelect({.item = RCTStringFromNSString(item)});
      }
    };
  }
  return self;
}

- (std::shared_ptr<const QuickviewMenuViewEventEmitter>)emitter
{
  return std::static_pointer_cast<const QuickviewMenuViewEventEmitter>(_eventEmitter);
}

- (void)mountChildComponentView:(UIView<RCTComponentViewProtocol> *)childComponentView index:(NSInteger)index
{
  [_content insertSubview:childComponentView atIndex:index];
}

- (void)unmountChildComponentView:(UIView<RCTComponentViewProtocol> *)childComponentView index:(NSInteger)index
{
  [childComponentView removeFromSuperview];
}

- (void)updateProps:(const Props::Shared &)props oldProps:(const Props::Shared &)oldProps
{
  const auto &next = *std::static_pointer_cast<const QuickviewMenuViewProps>(props);
  NSMutableArray<NSDictionary<NSString *, id> *> *menu = [NSMutableArray new];
  for (const auto &entry : next.menu) {
    [menu addObject:@{
      @"id" : RCTNSStringFromString(entry.id),
      @"title" : RCTNSStringFromString(entry.title),
      @"icon" : RCTNSStringFromString(entry.icon),
      @"destructive" : @(entry.destructive),
      @"group" : @(entry.group),
    }];
  }
  _impl.opensOnPress = next.opensOnPress;
  [_impl setMenu:menu];
  [super updateProps:props oldProps:oldProps];
}

@end
