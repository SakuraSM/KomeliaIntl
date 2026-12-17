import { localizedString } from '../core/i18n/LocalizedResources';
import {
  CoverCaptionVariant, KomeliaColors, KomeliaCoverCaption
} from '../core/design/KomeliaDesign';
import { KomgaBook, KomgaSeries } from '../model/KomgaModels';
import { bookReadingSummary, isBookCompleted } from '../model/BookPresentation';
import { AuthenticatedImage } from './AuthenticatedImage';

@Component
export struct SeriesCard {
  @Prop series: KomgaSeries;
  @Prop listMode: boolean = false;
  @Prop compact: boolean = true;
  onOpen: (id: string) => void = () => {};

  @Builder
  private listRow() {
    Row({ space: 12 }) {
      AuthenticatedImage({ endpoint: `/api/v1/series/${this.series.id}/thumbnail` })
        .width(66).height(94).borderRadius(9).clip(true)
      Column({ space: 6 }) {
        Text(this.series.metadata?.title || this.series.name).fontWeight(FontWeight.Medium)
          .maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis })
        Text(this.series.booksUnreadCount + ' / ' + this.series.booksCount + ' ' + localizedString($r('app.string.unread')))
          .fontSize(13).fontColor($r('app.color.on_surface_variant'))
        Text(this.series.metadata?.summary || '').maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis })
          .fontSize(13).fontColor($r('app.color.on_surface_variant'))
      }.layoutWeight(1).alignItems(HorizontalAlign.Start)
    }.width('100%').padding(10).borderRadius(14).backgroundColor(KomeliaColors.surfaceHigh())
      .onClick(() => this.onOpen(this.series.id))
  }

  build() {
    if (this.listMode) {
      this.listRow()
    } else {
      Column() {
        Stack({ alignContent: Alignment.TopEnd }) {
          AuthenticatedImage({ endpoint: `/api/v1/series/${this.series.id}/thumbnail?v=${this.series.lastModified || ''}` })
          if (this.series.booksUnreadCount > 0) {
            Text(`${this.series.booksUnreadCount}`)
              .fontSize(12)
              .fontColor($r('app.color.on_surface'))
              .backgroundColor($r('app.color.primary_container'))
              .padding({ left: 8, right: 8, top: 4, bottom: 4 })
              .borderRadius(12)
              .margin(8)
          }
        }
        .width('100%')
        .aspectRatio(0.703)
        .clip(true)

        Column() {
          Text(this.series.metadata?.title || this.series.name)
            .fontSize(KomeliaCoverCaption.titleFontSize(this.compact))
            .lineHeight(KomeliaCoverCaption.titleLineHeight(this.compact))
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.on_surface'))
            .maxLines(2)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .width('100%')
        }
        .width('100%')
        .height(KomeliaCoverCaption.height(CoverCaptionVariant.TITLE_ONLY, this.compact))
        .padding({ left: 10, right: 10, top: 6, bottom: 6 })
        .justifyContent(FlexAlign.Center)
        .alignItems(HorizontalAlign.Start)
      }
      .width('100%')
      .backgroundColor(KomeliaColors.surfaceHigh())
      .border({ width: 1, color: $r('app.color.outline') })
      .borderRadius(16)
      .clip(true)
      .onClick(() => this.onOpen(this.series.id))
    }
  }
}

@Component
export struct BookCard {
  @Prop book: KomgaBook;
  @Prop listMode: boolean = false;
  @Prop supporting: boolean = false;
  @Prop compact: boolean = true;
  onOpen: (id: string) => void = () => {};

  @Builder
  private listRow() {
    Row({ space: 12 }) {
      AuthenticatedImage({ endpoint: `/api/v1/books/${this.book.id}/thumbnail` })
        .width(66).height(94).borderRadius(9).clip(true)
      Column({ space: 6 }) {
        Text(this.book.metadata?.title || this.book.name).fontWeight(FontWeight.Medium)
          .maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis })
        Text(this.book.seriesTitle).fontSize(13).maxLines(1).fontColor($r('app.color.on_surface_variant'))
        if (this.book.readProgress) {
          Progress({ value: isBookCompleted(this.book) ? 100 : bookReadingSummary(this.book)?.percentage ?? 0,
            total: 100 }).width('100%').color($r('app.color.primary'))
        }
      }.layoutWeight(1).alignItems(HorizontalAlign.Start)
    }.width('100%').padding(10).borderRadius(14).backgroundColor(KomeliaColors.surfaceHigh())
      .onClick(() => this.onOpen(this.book.id))
  }

  build() {
    if (this.listMode) {
      this.listRow()
    } else {
      Column() {
        Stack({ alignContent: Alignment.TopEnd }) {
          AuthenticatedImage({ endpoint: `/api/v1/books/${this.book.id}/thumbnail?v=${this.book.fileLastModified || ''}` })
          if (isBookCompleted(this.book)) {
            Text('✓')
              .fontSize(16)
              .fontColor($r('app.color.on_surface'))
              .backgroundColor($r('app.color.primary_container'))
              .width(26).height(26).textAlign(TextAlign.Center).borderRadius(13)
              .margin(8)
          }
        }
        .width('100%')
        .aspectRatio(0.703)
        .clip(true)

        Column() {
          Text(this.book.metadata?.title || this.book.name)
            .fontSize(KomeliaCoverCaption.titleFontSize(this.compact))
            .lineHeight(KomeliaCoverCaption.titleLineHeight(this.compact))
            .fontWeight(FontWeight.Medium)
            .fontColor($r('app.color.on_surface'))
            .maxLines(2)
            .textOverflow({ overflow: TextOverflow.Ellipsis })
            .width('100%')
          if (this.supporting) {
            Text(this.book.seriesTitle)
              .fontSize(12)
              .lineHeight(KomeliaCoverCaption.supportingLineHeight(this.compact))
              .fontColor($r('app.color.on_surface_variant'))
              .maxLines(1)
              .textOverflow({ overflow: TextOverflow.Ellipsis })
              .width('100%')
          }
        }
        .height(KomeliaCoverCaption.height(this.supporting ? CoverCaptionVariant.TITLE_WITH_SUPPORTING :
          CoverCaptionVariant.TITLE_ONLY, this.compact))
        .width('100%')
        .justifyContent(FlexAlign.Center)
        .padding({ left: 10, right: 10, top: 6, bottom: 6 })
      }
      .width('100%')
      .backgroundColor(KomeliaColors.surfaceHigh())
      .border({ width: 1, color: $r('app.color.outline') })
      .borderRadius(16)
      .clip(true)
      .onClick(() => this.onOpen(this.book.id))
    }
  }
}
