import { router, UIContext } from '@kit.ArkUI';
import { ReaderCapabilities } from '../../domain/service/ReaderCapabilities';

interface ReaderParams {
  bookId: string;
  bookTitle: string;
  seriesTitle: string;
  initialPage: number;
  trackProgress?: boolean;
}

// Guard before loading the EPUB page module. Its native imports can abort the process.
export function openReaderPage(ui: UIContext, epub: boolean, params: ReaderParams,
  offline: boolean = false): void {
  if (epub && !ReaderCapabilities.nativeEpubAvailable()) {
    ui.showAlertDialog({
      title: $r('app.string.emulator_epub_unavailable'),
      message: offline ? $r('app.string.offline_epub_message') : $r('app.string.emulator_epub_message'),
      buttons: [{ value: $r('app.string.got_it'), action: () => {} }]
    });
    return;
  }
  router.pushUrl({ url: epub ? 'pages/EpubReader' : 'pages/ImageReader', params: params });
}
