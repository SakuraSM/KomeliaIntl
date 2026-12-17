import { common } from '@kit.AbilityKit';
import { UIContext } from '@kit.ArkUI';
import { photoAccessHelper } from '@kit.MediaLibraryKit';
import { fileIo as fs } from '@kit.CoreFileKit';
import { image } from '@kit.ImageKit';

// Call only from a successful system SaveButton authorization.
export async function saveQuoteCard(ui: UIContext): Promise<void> {
  const pixels = await ui.getComponentSnapshot().get('komelia_quote_card');
  const packer = image.createImagePacker();
  try {
    const bytes = await packer.packToData(pixels, { format: 'image/png', quality: 100 });
    const library = photoAccessHelper.getPhotoAccessHelper(ui.getHostContext() as common.UIAbilityContext);
    const uri = await library.createAsset(photoAccessHelper.PhotoType.IMAGE, 'png');
    const file = await fs.open(uri, fs.OpenMode.WRITE_ONLY);
    try {
      if (await fs.write(file.fd, bytes) !== bytes.byteLength) throw new Error('INCOMPLETE_QUOTE');
    } finally { await fs.close(file); }
  } finally {
    await packer.release();
    await pixels.release();
  }
}
