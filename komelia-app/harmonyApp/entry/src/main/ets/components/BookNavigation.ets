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
  @Prop adjacent: AdjacentBooks;
  read: () => void = () => {};
  incognito?: () => void;

  @Builder
  private neighbor(label: Resource, target: KomgaBook) {
    Column({ space: 4 }) {
      Text(label).fontSize(12).fontColor($r('app.color.on_surface_variant'))
      Text(target.metadata.title || target.name).maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis })
    }.alignItems(HorizontalAlign.Start).layoutWeight(1).constraintSize({ minHeight: 48 })
      .padding(8).borderRadius(12).backgroundColor(KomeliaColors.surface())
      .onClick(() => router.replaceUrl({ url: bookDetailPage(target.oneshot, target.id), params: { bookId: target.id } }))
  }

  build() {
    Column({ space: 8 }) {
      if (this.adjacent.previous || this.adjacent.next) {
        Row({ space: 10 }) {
          if (this.adjacent.previous) this.neighbor($r('app.string.browse_previous'), this.adjacent.previous)
          if (this.adjacent.next) this.neighbor($r('app.string.browse_next'), this.adjacent.next)
        }.width('100%')
      }
      Row({ space: 12 }) {
        if (this.book.readProgress) {
          Text((isBookCompleted(this.book) ? 100 : bookReadingSummary(this.book)?.percentage ?? 0) + '%')
            .fontSize(14).fontWeight(FontWeight.Medium)
        }
        Button(this.book.readProgress && !isBookCompleted(this.book) ?
          $r('app.string.browse_resume') : $r('app.string.read'))
          .layoutWeight(1).height(48).id(this.incognito ? 'book_detail_read' : 'local_book_read')
          .enabled(!this.book.deleted && !this.book.remoteFileUnavailable).onClick(this.read)
        if (this.incognito) {
          Button({ type: ButtonType.Circle }) {
            Image($r('app.media.library_expand_more')).width(24).height(24).fillColor($r('app.color.on_surface'))
          }.width(48).height(48).id('book_detail_read_menu').backgroundColor(KomeliaColors.surface())
            .accessibilityText($r('app.string.read_options')).enabled(!this.book.deleted && !this.book.remoteFileUnavailable)
            .bindMenu([{ value: localizedString($r('app.string.read_incognito')),
              action: () => { if (this.incognito) this.incognito(); } }])
        }
      }.width('100%')
    }.padding({ left: 12, right: 12, top: 8, bottom: 8 }).width('100%')
      .backgroundColor(KomeliaColors.surfaceHigh())
  }
}
