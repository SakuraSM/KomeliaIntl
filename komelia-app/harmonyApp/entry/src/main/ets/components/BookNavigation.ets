import { AuthenticatedImage } from './AuthenticatedImage';
import { localizedString } from '../core/i18n/LocalizedResources';
import { router } from '@kit.ArkUI';
import { KomeliaColors } from '../core/design/KomeliaDesign';
import { bookDetailPage } from '../core/navigation/CatalogNavigation';
import { AdjacentBooks } from '../model/BrowsePresentation';
import { bookReadingSummary, isBookCompleted } from '../model/BookPresentation';
import { KomgaBook } from '../model/KomgaModels';

@Component
export struct BookNavigation {
  @Prop book: KomgaBook;
  @Prop neighborsOnly: boolean = false;
  @Prop hideNeighbors: boolean = false;
  @Prop adjacent: AdjacentBooks;
  read: () => void = () => {};
  incognito?: () => void;

  @Builder
  private neighbor(label: Resource, target: KomgaBook) {
    Row({ space: 6 }) {
      AuthenticatedImage({ endpoint: `/api/v1/books/${target.id}/thumbnail` }).width(44).height(62).borderRadius(4).clip(true)
      Column({ space: 4 }) {
        Text(label).fontSize(12).fontColor($r('app.color.on_surface_variant'))
        Text(target.metadata.title || target.name).maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis })
          .fontColor($r('app.color.on_surface')).fontWeight(FontWeight.Bold)
      }.alignItems(HorizontalAlign.Start).layoutWeight(1)
    }.layoutWeight(1).constraintSize({ minHeight: 68 }).padding(8).borderRadius(12)
      .onClick(() => router.replaceUrl({ url: bookDetailPage(target.oneshot, target.id), params: { bookId: target.id } }))
  }

  build() {
    Column({ space: 16 }) {
      if (!this.hideNeighbors && (this.adjacent.previous || this.adjacent.next)) {
        Row({ space: 10 }) {
          if (!this.adjacent.previous) {
            Column({ space: 5 }) {
              Text($r('app.string.browse_previous')).fontSize(12).fontColor($r('app.color.on_surface_variant'))
              Text($r('app.string.no_previous_book')).fontSize(14).fontColor($r('app.color.on_surface_variant'))
            }.layoutWeight(1).alignItems(HorizontalAlign.Start)
          }
          if (this.adjacent.previous) this.neighbor($r('app.string.browse_previous'), this.adjacent.previous)
          Divider().vertical(true).height(68).color($r('app.color.outline'))
          if (!this.adjacent.next) {
            Column({ space: 5 }) {
              Text($r('app.string.browse_next')).fontSize(12).fontColor($r('app.color.on_surface_variant'))
              Text($r('app.string.no_next_book')).fontSize(14).fontColor($r('app.color.on_surface_variant'))
            }.layoutWeight(1).alignItems(HorizontalAlign.Start)
          }
          if (this.adjacent.next) this.neighbor($r('app.string.browse_next'), this.adjacent.next)
        }.width('100%')
      }
      if (!this.neighborsOnly) {
        Text(this.book.readProgress ?
          (isBookCompleted(this.book) ? '100%' : String(bookReadingSummary(this.book)?.percentage ?? 0) + '%') :
          localizedString($r('app.string.unread')))
          .fontSize(13).fontColor($r('app.color.on_surface_variant')).width('100%')
        Row({ space: 0 }) {
        Button(this.book.readProgress && !isBookCompleted(this.book) ?
          $r('app.string.browse_resume') : $r('app.string.browse_start'))
          .layoutWeight(1).height(44).fontSize(15).borderRadius(0).backgroundColor($r('app.color.primary'))
          .fontColor(KomeliaColors.surface()).id(this.incognito ? 'book_detail_read' : 'local_book_read')
          .enabled(!this.book.deleted && !this.book.remoteFileUnavailable).onClick(this.read)
          .responseRegion({ x: 0, y: -2, width: '100%', height: 48 })
        if (this.incognito) {
          Button({ type: ButtonType.Normal }) {
            Image($r('app.media.library_expand_more')).width(20).height(20).fillColor(KomeliaColors.surface())
          }.width(46).height(44).responseRegion({ x: -1, y: -2, width: 48, height: 48 }).id('book_detail_read_menu').backgroundColor($r('app.color.primary'))
            .accessibilityText($r('app.string.read_options')).enabled(!this.book.deleted && !this.book.remoteFileUnavailable)
            .bindMenu([{ value: localizedString($r('app.string.read_incognito')),
              action: () => { if (this.incognito) this.incognito(); } }])
        }
        }.width('100%').borderRadius(10).clip(true)
      }
    }.padding({ left: this.neighborsOnly ? 0 : 22, right: this.neighborsOnly ? 0 : 22,
      top: this.neighborsOnly ? 0 : 18, bottom: this.neighborsOnly ? 0 : 8 }).width('100%')
      .backgroundColor(KomeliaColors.surface())
  }
}
