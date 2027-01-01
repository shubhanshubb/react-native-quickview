import { beforeEach, expect, it, jest } from '@jest/globals';
import { unzipAsking } from '../api';
import Native from '../NativeQuickview';

jest.mock('../NativeQuickview');

const native = jest.mocked(Native);
const ZIP = 'file:///cache/locked.zip';
const LOCKED = Object.assign(new Error('Locked'), { code: 'E_PASSWORD' });
const ENTRIES = [{ uri: 'file:///cache/a.txt', path: 'a.txt', size: 1 }];

beforeEach(() => {
  jest.resetAllMocks();
});

// iOS sends undefined when native resolves to nil.
it.each([null, undefined])(
  'asks only once if cancelled with %s',
  async (no) => {
    native.unzip.mockRejectedValue(LOCKED);
    native.askPassword.mockResolvedValueOnce(no as null);
    native.askPassword.mockRejectedValue(new Error('Asked again'));

    await expect(unzipAsking(ZIP, 'locked.zip')).resolves.toBeNull();
    expect(native.askPassword).toHaveBeenCalledTimes(1);
  }
);

it('asks again after a wrong password', async () => {
  native.unzip
    .mockRejectedValueOnce(LOCKED)
    .mockRejectedValueOnce(LOCKED)
    .mockResolvedValueOnce(ENTRIES);
  native.askPassword.mockResolvedValueOnce('wrong');
  native.askPassword.mockResolvedValueOnce('right');

  await expect(unzipAsking(ZIP, 'locked.zip')).resolves.toEqual(ENTRIES);
  expect(native.unzip).toHaveBeenLastCalledWith(ZIP, 'right');
});

it("doesn't ask for a damaged file", async () => {
  native.unzip.mockRejectedValue(
    Object.assign(new Error('Damaged'), { code: 'E_IO' })
  );

  await expect(unzipAsking(ZIP, 'a.zip')).rejects.toMatchObject({
    code: 'E_IO',
  });
  expect(native.askPassword).not.toHaveBeenCalled();
});
