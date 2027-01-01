#import "QuickviewGridView.h"

#import <React/RCTConversions.h>
#import <react/renderer/components/QuickviewSpec/ComponentDescriptors.h>
#import <react/renderer/components/QuickviewSpec/EventEmitters.h>
#import <react/renderer/components/QuickviewSpec/Props.h>

#import "QuickviewInterface.h"

using namespace facebook::react;

// Defined in ios/swift/QuickviewGridImpl.swift.
@interface QuickviewGridImpl : UIView <QuickviewGridInterface>
@end

// Fabric views are C++, so this can't be Swift. It only forwards.
@implementation QuickviewGridView {
  QuickviewGridImpl *_impl;
}

+ (ComponentDescriptorProvider)componentDescriptorProvider
{
  return concreteComponentDescriptorProvider<QuickviewGridViewComponentDescriptor>();
}

- (instancetype)initWithFrame:(CGRect)frame
{
  if (self = [super initWithFrame:frame]) {
    static const auto defaultProps = std::make_shared<const QuickviewGridViewProps>();
    _props = defaultProps;
    [self createImpl];
  }
  return self;
}

- (void)createImpl
{
  _impl = [QuickviewGridImpl new];
  __weak __typeof(self) weakSelf = self;
  _impl.onPress = ^(NSInteger index, CGRect rect) {
    if (auto emitter = [weakSelf emitter]) {
      emitter->onTilePress(
          {.index = (int)index,
           .x = rect.origin.x,
           .y = rect.origin.y,
           .width = rect.size.width,
           .height = rect.size.height});
    }
  };
  _impl.onFilter = ^(NSInteger index) {
    if (auto emitter = [weakSelf emitter]) {
      emitter->onFilterSelect({.index = (int)index});
    }
  };
  _impl.onEnd = ^{
    if (auto emitter = [weakSelf emitter]) {
      emitter->onGridEnd({});
    }
  };
  _impl.onMenu = ^(NSInteger index, NSString *item) {
    if (auto emitter = [weakSelf emitter]) {
      emitter->onMenuSelect({.index = (int)index, .item = RCTStringFromNSString(item)});
    }
  };
  self.contentView = _impl;
}

- (std::shared_ptr<const QuickviewGridViewEventEmitter>)emitter
{
  return std::static_pointer_cast<const QuickviewGridViewEventEmitter>(_eventEmitter);
}

- (void)updateProps:(const Props::Shared &)props oldProps:(const Props::Shared &)oldProps
{
  const auto &next = *std::static_pointer_cast<const QuickviewGridViewProps>(props);

  [_impl arrangeWithLayout:RCTNSStringFromString(next.arrangement)
                   columns:next.columns
                   spacing:next.spacing
              cornerRadius:next.cornerRadius
                 tileColor:RCTUIColorFromSharedColor(next.tileColor)];

  NSMutableArray<NSString *> *filters = [NSMutableArray new];
  for (const auto &filter : next.filters) {
    [filters addObject:RCTNSStringFromString(filter)];
  }
  [_impl setFilters:filters selected:next.selectedFilter];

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
  [_impl setMenu:menu];

  NSMutableDictionary<NSString *, NSString *> *headers = [NSMutableDictionary new];
  for (const auto &header : next.headers) {
    headers[RCTNSStringFromString(header.name)] = RCTNSStringFromString(header.value);
  }
  NSMutableArray<NSDictionary<NSString *, id> *> *files = [NSMutableArray new];
  for (const auto &file : next.files) {
    [files addObject:@{
      @"uri" : RCTNSStringFromString(file.uri),
      @"fileName" : RCTNSStringFromString(file.fileName),
      @"image" : RCTNSStringFromString(file.image),
      @"name" : RCTNSStringFromString(file.name),
      @"detail" : RCTNSStringFromString(file.detail),
      @"label" : RCTNSStringFromString(file.label),
      @"video" : @(file.video),
    }];
  }
  NSMutableArray<NSDictionary<NSString *, id> *> *dates = [NSMutableArray new];
  for (const auto &date : next.dates) {
    [dates addObject:@{@"index" : @(date.index), @"title" : RCTNSStringFromString(date.title)}];
  }
  [_impl setDates:dates];
  _impl.showsScrollBar = next.showScrollBar;
  [_impl showWithFiles:files count:next.fileCount headers:headers];

  [super updateProps:props oldProps:oldProps];
}

/// A new one, so the next screen doesn't start with this one's scroll position.
- (void)prepareForRecycle
{
  [super prepareForRecycle];
  [self createImpl];
}

@end
