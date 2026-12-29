import { describe, expect, it, jest } from '@jest/globals';
import { isLink } from '../fileKind';
import { findLink, parsePage } from '../linkPreview';
import { topLevel } from '../zipFolder';

jest.mock('../NativeQuickview');

describe('findLink', () => {
  it.each([
    ['https://shubhanshubb.dev/', 'https://shubhanshubb.dev/'],
    ['see https://a.com/b?c=1, please', 'https://a.com/b?c=1'],
    ['look at www.example.org.', 'https://www.example.org'],
    ['reactnative.dev/docs is good', 'https://reactnative.dev/docs'],
  ])('finds the link in %s', (text, link) => {
    expect(findLink(text)).toBe(link);
  });

  it.each(['hello', 'open report.pdf', 'me@example.com', 'v1.2.3', ''])(
    'finds none in %p',
    (text) => {
      expect(findLink(text)).toBeNull();
    }
  );
});

describe('parsePage', () => {
  it('reads tags with and without quotes, in any order', () => {
    expect(
      parsePage(
        `<meta content="A &amp; B" property="og:title"/><meta property=og:image content=/a.png />`,
        'https://a.com/b/c'
      )
    ).toEqual({ title: 'A & B', image: 'https://a.com/a.png' });
  });

  it('falls back to the title tag, and survives broken pages', () => {
    expect(parsePage('<title>Hi&#33;</title>', 'https://a.com').title).toBe(
      'Hi!'
    );
    expect(parsePage('<meta <<< &#99999999;', 'https://a.com')).toEqual({});
  });
});

it('tells links from files', () => {
  expect(isLink('https://github.com')).toBe(true);
  expect(isLink('https://a.com/page.html?x=1')).toBe(true);
  expect(isLink('https://a.com/file.pdf?x=1')).toBe(false);
  expect(isLink('file:///a/b')).toBe(false);
});

it('groups the files of a ZIP into folders', () => {
  const entry = (path: string) => ({ uri: `file:///${path}`, path, size: 1 });
  const files = topLevel([
    entry('a.txt'),
    entry('b/c.txt'),
    entry('b/d/e.txt'),
  ]);
  expect(files.map((file) => file.fileName)).toEqual(['b', 'a.txt']);
  expect(topLevel(files[0]!.entries!).map((file) => file.fileName)).toEqual([
    'd',
    'c.txt',
  ]);
});
