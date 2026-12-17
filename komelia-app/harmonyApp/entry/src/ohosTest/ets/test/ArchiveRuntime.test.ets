import { describe, expect, it } from '@ohos/hypium';
import { abilityDelegatorRegistry } from '@kit.TestKit';
import { fileIo as fs } from '@kit.CoreFileKit';
import { localArchiveReader } from '../../../main/ets/domain/service/LocalArchiveReader';

// ZIP fixtures contain one entry with the nine ASCII bytes 123456789.
const DEFLATE: number[] = [
  80, 75, 3, 4, 20, 0, 0, 0, 8, 0, 0, 0, 33, 0, 38, 57, 244, 203, 11, 0, 0, 0,
  9, 0, 0, 0, 5, 0, 0, 0, 49, 46, 106, 112, 103, 51, 52, 50, 54, 49, 53, 51, 183, 176,
  4, 0, 80, 75, 1, 2, 20, 3, 20, 0, 0, 0, 8, 0, 0, 0, 33, 0, 38, 57, 244, 203,
  11, 0, 0, 0, 9, 0, 0, 0, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 128, 1,
  0, 0, 0, 0, 49, 46, 106, 112, 103, 80, 75, 5, 6, 0, 0, 0, 0, 1, 0, 1, 0, 51,
  0, 0, 0, 46, 0, 0, 0, 0, 0
];
const STORE: number[] = [
  80, 75, 3, 4, 20, 0, 0, 0, 0, 0, 0, 0, 33, 0, 38, 57, 244, 203, 9, 0, 0, 0,
  9, 0, 0, 0, 5, 0, 0, 0, 49, 46, 106, 112, 103, 49, 50, 51, 52, 53, 54, 55, 56, 57,
  80, 75, 1, 2, 20, 3, 20, 0, 0, 0, 0, 0, 0, 0, 33, 0, 38, 57, 244, 203, 9, 0,
  0, 0, 9, 0, 0, 0, 5, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 0, 128, 1, 0, 0,
  0, 0, 49, 46, 106, 112, 103, 80, 75, 5, 6, 0, 0, 0, 0, 1, 0, 1, 0, 51, 0, 0,
  0, 44, 0, 0, 0, 0, 0
];

async function readFixture(data: number[]): Promise<string> {
  const context = abilityDelegatorRegistry.getAbilityDelegator().getAppContext();
  const path = context.cacheDir + '/reader-archive-test.cbz';
  const file = fs.openSync(path, fs.OpenMode.CREATE | fs.OpenMode.TRUNC | fs.OpenMode.WRITE_ONLY);
  try {
    fs.writeSync(file.fd, new Uint8Array(data).buffer as ArrayBuffer);
  } finally { fs.closeSync(file); }
  try {
    return new Uint8Array(await localArchiveReader.entry(path, '1.jpg')).join(',');
  } catch (error) {
    return (error as Error).message;
  } finally { fs.unlinkSync(path); }
}

export default function archiveRuntimeTest(): void {
  describe('ArchiveRuntime', () => {
    it('reads identical stored and raw deflate payloads using native zlib', 0, async () => {
      expect(await readFixture(STORE)).assertEqual('49,50,51,52,53,54,55,56,57');
      expect(await readFixture(DEFLATE)).assertEqual('49,50,51,52,53,54,55,56,57');
    });
    it('rejects incorrect CRC, empty output, length mismatch and overlapping directory', 0, async () => {
      const crc = DEFLATE.slice();
      const central = crc.length - 22 - 46 - 5;
      crc[central + 16] ^= 1;
      expect(await readFixture(crc)).assertEqual('LOCAL_INVALID_ZIP_CRC');
      const size = DEFLATE.slice();
      size[central + 24] = 10;
      expect(await readFixture(size)).assertEqual('LOCAL_INVALID_ZIP_DATA');
      size[central + 24] = 0;
      expect(await readFixture(size)).assertEqual('LOCAL_INVALID_ZIP_DATA');
      const overlap = STORE.slice();
      overlap[28] = 6;
      expect(await readFixture(overlap)).assertEqual('LOCAL_INVALID_ZIP_DATA');
      expect(await readFixture(DEFLATE.slice(0, 30))).assertEqual('LOCAL_INVALID_ZIP');
    });
  });
}
