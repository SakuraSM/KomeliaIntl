import { AuthenticatedImage } from '../components/AuthenticatedImage';
import { KomeliaColors } from '../core/design/KomeliaDesign';
import { AppNavigationFrame } from '../components/AppNavigationFrame';
import { router } from '@kit.ArkUI';
import { GroupMenu, EmptyState, ErrorState, LoadingState } from '../components/CommonUi';
import { localizedString } from '../core/i18n/LocalizedResources';
import { bookDetailPage } from '../core/navigation/CatalogNavigation';
import { optionalRouteText, requiredRouteId } from '../core/navigation/RouteParams';
import { KomgaBook, KomgaReadList } from '../model/KomgaModels';
import { komgaClient } from '../network/KomgaClient';
import { AppState } from '../state/AppState';

interface ReadListParams { readListId: string; title: string; }

@Entry
@Component
struct ReadListDetail {
  @State books: KomgaBook[] = [];
  @State page: number = 0;
  @State totalPages: number = 1;
  @State loading: boolean = true;
  @State errorMessage: string = '';
  @State readList: KomgaReadList | undefined = undefined;
  @State title: string = '';
  private readListId: string = '';
  private hasShown: boolean = false;

  aboutToAppear(): void {
    const params = router.getParams() as ReadListParams | undefined;
    this.readListId = requiredRouteId(params?.readListId);
    this.title = optionalRouteText(params?.title);
    if (this.readListId.length > 0) this.load();
    else this.loading = false;
  }
  onPageShow(): void {
    if (!this.hasShown) { this.hasShown = true; return; }
    if (this.readListId.length > 0) this.load();
  }
  private async load(): Promise<void> {
    this.loading = true; this.errorMessage = '';
    try {
      const values = await Promise.all([
        komgaClient.getReadList(this.readListId), komgaClient.getReadListBooks(this.readListId, this.page, 100)
      ]);
      this.readList = values[0];
      this.title = values[0].name;
      this.totalPages = Math.max(1, values[1].totalPages);
      if (this.page >= this.totalPages) {
        this.page = this.totalPages - 1;
        await this.load();
        return;
      }
      this.books = values[1].content;
    }
    catch (error) { this.errorMessage = (error as Error).message || localizedString($r('app.string.read_list_load_failed')); }
    finally { this.loading = false; }
  }
  private confirmDelete(): void {
    this.getUIContext().showAlertDialog({
      title: $r('app.string.delete_read_list'),
      message: $r('app.string.delete_read_list_confirmation'),
      buttons: [
        { value: $r('app.string.cancel'), action: () => {} },
        { value: $r('app.string.delete'), style: DialogButtonStyle.HIGHLIGHT,
          fontColor: $r('app.color.error'), action: () => {
          komgaClient.deleteReadList(this.readListId).then(() => router.back())
            .catch((error: Error) => this.errorMessage = error.message);
        } }
      ]
    });
  }
  @Builder
  private pageContent() {
    Column() {
      Row({ space: 8 }) {
        Button({ type: ButtonType.Circle }) {
          Image($r('app.media.navigation_back')).width(24).height(24).fillColor($r('app.color.on_surface'))
        }.width(48).height(48).backgroundColor(Color.Transparent).onClick(() => router.back())
          .accessibilityText($r('app.string.back'))
        Text(this.title).fontSize(20).fontWeight(FontWeight.Bold).maxLines(1).layoutWeight(1)
        if (AppState.getInstance().canManageServer() && !this.loading && !this.errorMessage) {
          GroupMenu(() => router.pushUrl({ url: 'pages/ReadListEdit', params: { readListId: this.readListId } }),
            () => this.confirmDelete())
        }
      }.height(56).width('100%').padding({ left: 8, right: 12 })
      if (!this.loading && (this.readList?.summary || '').length > 0) {
        Text(this.readList?.summary || '').fontSize(14).lineHeight(21)
          .fontColor($r('app.color.on_surface_variant')).padding({ left: 8, right: 8, bottom: 8 }).width('100%')
      }
      if (this.loading) { LoadingState() }
      else if (this.errorMessage.length > 0) { ErrorState(this.errorMessage, () => this.load()) }
      else if (this.books.length === 0) { EmptyState($r('app.string.no_read_list_books')) }
      else {
        List({ space: 10 }) {
          ForEach(this.books, (item: KomgaBook, index: number) => {
            ListItem() {
              Row({ space: 12 }) {
                Text(String(this.page * 100 + index + 1)).fontSize(14).fontColor($r('app.color.on_surface_variant'))
                AuthenticatedImage({ endpoint: `/api/v1/books/${item.id}/thumbnail` })
                  .width(60).height(86).borderRadius(8).clip(true)
                Column({ space: 4 }) {
                  Text(item.metadata.title || item.name).maxLines(2).fontWeight(FontWeight.Medium)
                  Text(item.seriesTitle).maxLines(1).fontSize(13).fontColor($r('app.color.on_surface_variant'))
                }.layoutWeight(1).alignItems(HorizontalAlign.Start)
              }.padding(10).width('100%').backgroundColor(KomeliaColors.surfaceHigh()).borderRadius(14)
                .onClick(() => router.pushUrl({ url: bookDetailPage(item.oneshot, item.id), params: { bookId: item.id } }))
            }
          }, (item: KomgaBook, index: number) => index + ':' + item.id)
        }.layoutWeight(1).width('100%')
      }
      if (!this.loading && this.totalPages > 1) {
        Row({ space: 8 }) {
          Button($r('app.string.previous_page')).height(48).enabled(this.page > 0)
            .onClick(() => { this.page--; this.load(); })
          Text(localizedString($r('app.string.page_of'), this.page + 1, this.totalPages))
          Button($r('app.string.next_page')).height(48).enabled(this.page + 1 < this.totalPages)
            .onClick(() => { this.page++; this.load(); })
        }.width('100%').justifyContent(FlexAlign.Center)
      }
    }.padding({ left: 12, right: 12, bottom: 12 }).width('100%').height('100%').align(Alignment.Top)
    .justifyContent(FlexAlign.Start)
    .backgroundColor(KomeliaColors.surface())

  }

  build() {
    Stack({ alignContent: Alignment.TopStart }) {
      AppNavigationFrame({ content: () => { this.pageContent(); } })
    }
    .width('100%')
    .height('100%')
  }
}
