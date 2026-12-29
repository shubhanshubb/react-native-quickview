import { beforeEach, describe, expect, it, jest } from '@jest/globals';
import Native from '../NativeQuickview';
import { actionOf, menuEntries, runAction } from '../menu';

jest.mock('../NativeQuickview');

const native = jest.mocked(Native);

beforeEach(() => {
  jest.clearAllMocks();
});

describe('menuEntries', () => {
  it('has share, save and copy by default, and then the options of the app', () => {
    const entries = menuEntries({
      menuItems: [{ id: 'delete', title: 'Delete', destructive: true }],
    });
    expect(entries.map(({ title }) => title)).toEqual([
      'Share',
      'Save',
      'Copy',
      'Delete',
    ]);
    expect(entries.map(({ group }) => group)).toEqual([0, 0, 0, 1]);
    expect(entries[3]).toMatchObject({ id: 'delete', destructive: true });
  });

  it('can leave out and translate the built-in options', () => {
    const entries = menuEntries({
      menuActions: ['save'],
      menuLabels: { save: 'Speichern' },
    });
    expect(entries.map(({ title }) => title)).toEqual(['Speichern']);
    expect(menuEntries({ menuActions: [] })).toEqual([]);
  });

  it("does not mix up the app's ids with the built-in ones", () => {
    const [builtIn, own] = menuEntries({
      menuActions: ['share'],
      menuItems: [{ id: 'share', title: 'Share in chat' }],
    });
    expect(actionOf(builtIn!.id)).toBe('share');
    expect(actionOf(own!.id)).toBeNull();
  });
});

describe('runAction', () => {
  it('downloads a remote file first', async () => {
    native.download.mockResolvedValue('file:///cache/a.pdf');
    native.save.mockResolvedValue(true);
    const file = { uri: 'https://example.com/a', fileName: 'a.pdf' };
    await expect(runAction('save', file)).resolves.toBe(true);
    expect(native.download).toHaveBeenCalledWith(
      expect.objectContaining({ url: file.uri, fileName: 'a.pdf' })
    );
    expect(native.save).toHaveBeenCalledWith('file:///cache/a.pdf');
  });

  it('uses a local file as it is, and tells if the user cancelled', async () => {
    native.share.mockResolvedValue(false);
    await expect(runAction('share', { uri: 'file:///a.pdf' })).resolves.toBe(
      false
    );
    expect(native.download).not.toHaveBeenCalled();
  });

  it('copies', async () => {
    native.copy.mockResolvedValue(undefined);
    await expect(runAction('copy', { uri: 'file:///a.png' })).resolves.toBe(
      true
    );
    expect(native.copy).toHaveBeenCalledWith('file:///a.png');
  });

  it('keeps the error code', async () => {
    native.save.mockRejectedValue({ code: 'E_PERMISSION', message: 'No' });
    await expect(
      runAction('save', { uri: 'file:///a.png' })
    ).rejects.toMatchObject({ code: 'E_PERMISSION' });
  });
});
