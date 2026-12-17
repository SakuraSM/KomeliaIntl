import { common } from '@kit.AbilityKit';
import { fileIo as fs, fileUri } from '@kit.CoreFileKit';
import { image } from '@kit.ImageKit';
import { systemShare } from '@kit.ShareKit';
import { readerEngine } from './ReaderEngine';
import { ReaderRequestToken } from './ReaderRequestToken';

export async function shareReaderPage(context: common.UIAbilityContext, namespace: string, bookId: string,
  page: number, token: ReaderRequestToken): Promise<void> {
  const folder = context.cacheDir + '/shared-pages';
  if (!fs.accessSync(folder)) fs.mkdirSync(folder);
  // Keep files available after the chooser closes while the receiving app reads them.
  for (const name of fs.listFileSync(folder)) {
    const match = /^page-(\d+)\.jpg$/.exec(name);
    if (match && Date.now() - Number(match[1]) > 86400000) fs.unlinkSync(folder + '/' + name);
  }
  const path = folder + '/page-' + Date.now() + '.jpg';
  const pixels = await readerEngine.pageSource(namespace, bookId, page, token);
  const packer = image.createImagePacker();
  try {
    const file = await fs.open(path, fs.OpenMode.CREATE | fs.OpenMode.WRITE_ONLY | fs.OpenMode.TRUNC);
    try {
      await packer.packToFile(pixels, file.fd, { format: 'image/jpeg', quality: 96 });
    } finally { await fs.close(file); }
  } finally {
    await packer.release();
    await pixels.release();
  }
  token.throwIfCancelled();
  const data = new systemShare.SharedData({ utd: 'general.image', uri: fileUri.getUriFromPath(path) });
  await new systemShare.ShareController(data).show(context, {});
}
