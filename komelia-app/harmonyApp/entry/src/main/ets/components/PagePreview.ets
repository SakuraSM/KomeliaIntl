import { readerEngine } from '../domain/service/ReaderEngine';
import { ReaderRequestToken, SerialTaskGate } from '../domain/service/ReaderRequestToken';

const previewGate = new SerialTaskGate();

@Component
export struct PagePreview {
  namespace: string = '';
  bookId: string = '';
  @Prop @Watch('schedule') page: number;
  @Prop label: number;
  @State pixels: PixelMap | undefined = undefined;
  private token = new ReaderRequestToken();
  private timer: number = -1;

  aboutToAppear(): void { this.schedule(); }

  aboutToDisappear(): void {
    this.token.cancel();
    clearTimeout(this.timer);
    this.pixels?.release();
  }

  private schedule(): void {
    clearTimeout(this.timer);
    this.token.cancel();
    const old = this.pixels;
    this.pixels = undefined;
    old?.release();
    const request = new ReaderRequestToken();
    this.token = request;
    this.timer = setTimeout(() => this.load(request, this.page), 110);
  }

  private async load(request: ReaderRequestToken, page: number): Promise<void> {
    await previewGate.enter();
    try {
      if (request.isCancelled()) return;
      const map = await readerEngine.pageSource(this.namespace, this.bookId, page, request, false, 320);
      if (request.isCancelled()) map.release();
      else this.pixels = map;
    } catch (_) {
      // A failed preview leaves the page number visible and never affects reading progress.
    } finally { previewGate.leave(); }
  }

  build() {
    Column({ space: 4 }) {
      if (this.pixels) {
        Image(this.pixels).objectFit(ImageFit.Contain).width(100).height(130).borderRadius(8)
      }
      Text(String(this.label)).fontSize(14).fontColor(Color.White)
    }.padding(6).backgroundColor('#DA102334').borderRadius(12).hitTestBehavior(HitTestMode.None)
  }
}
