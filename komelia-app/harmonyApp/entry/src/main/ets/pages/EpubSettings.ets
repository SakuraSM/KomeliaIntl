import { ReaderDisplay, ReaderDisplayOptions } from '../components/ReaderDisplay';
import { KomeliaColors } from '../core/design/KomeliaDesign';
import { AppNavigationFrame } from '../components/AppNavigationFrame';
import { router } from '@kit.ArkUI';
import { localizedString } from '../core/i18n/LocalizedResources';
import { AppPreferences } from '../persistence/AppPreferences';
import { normalizedEpubTopSpacing } from '../domain/service/EpubReaderLayout';

@Entry
@Component
struct EpubSettings {
  @State displayState: ReaderDisplay = new ReaderDisplay('epub');
  @State advanced: boolean = false;
  @State fontSize: number = 18;
  @State lineHeight: number = 1.8;
  @State pageMargin: number = 16;
  @State paginated: boolean = true;
  @State nightMode: boolean = false;
  @State immersiveMode: boolean = false;
  @State topSpacing: number = 8;
  aboutToAppear(): void {
    this.displayState.load().catch(() => {});
    this.restore();
  }
  private async restore(): Promise<void> {
    this.fontSize = Number(await AppPreferences.getString('epub.fontSize', '18'));
    this.lineHeight = Number(await AppPreferences.getString('epub.lineHeight', '1.8'));
    this.pageMargin = Number(await AppPreferences.getString('epub.margin', '16'));
    this.paginated = await AppPreferences.getBoolean('epub.paginated', true);
    this.nightMode = await AppPreferences.getBoolean('epub.nightMode');
    this.immersiveMode = await AppPreferences.getBoolean('epub.immersiveMode');
    this.topSpacing = normalizedEpubTopSpacing(await AppPreferences.getNumber('epub.topSpacing', 8));
  }
  private async save(): Promise<void> {
    await Promise.all([
      AppPreferences.putString('epub.fontSize', `${this.fontSize}`),
      AppPreferences.putString('epub.lineHeight', `${this.lineHeight}`),
      AppPreferences.putString('epub.margin', `${this.pageMargin}`),
      AppPreferences.putBoolean('epub.paginated', this.paginated),
      AppPreferences.putBoolean('epub.nightMode', this.nightMode),
      AppPreferences.putBoolean('epub.immersiveMode', this.immersiveMode),
      AppPreferences.putNumber('epub.topSpacing', this.topSpacing)
    ]);
  }
  @Builder
  private pageContent() {
    Scroll() {
      Column({ space: 2 }) {
        Row({ space: 8 }) {
          Button({ type: ButtonType.Circle }) { Image($r('app.media.navigation_back')).width(24).height(24).fillColor($r('app.color.on_surface')) }.width(48).height(48).fontColor($r('app.color.on_surface'))
            .backgroundColor(Color.Transparent).onClick(() => router.back()).accessibilityText($r('app.string.back'))
          Text($r('app.string.prefs_epub_title')).fontSize(20).fontWeight(FontWeight.Bold).layoutWeight(1)
        }.height(80).width('100%')
        Column({ space: 4 }) {
          Text($r('app.string.prefs_epub_intro')).fontSize(16).lineHeight(23).fontColor($r('app.color.on_surface'))
          Row({ space: 8 }) {
            Column({ space: 4 }) {
              Text($r('app.string.epub_immersive')).fontSize(16)
              Text($r('app.string.epub_safe_area_description')).fontSize(13).lineHeight(19).fontColor($r('app.color.on_surface_variant'))
            }.layoutWeight(1).alignItems(HorizontalAlign.Start)
            Toggle({ type: ToggleType.Switch, isOn: this.immersiveMode })
              .switchPointColor(this.immersiveMode ? KomeliaColors.surfaceHigh() : $r('app.color.on_surface_variant'))
              .switchStyle({ pointRadius: this.immersiveMode ? 8 : 6, unselectedColor: KomeliaColors.surfaceContainerHigh() })
              .border({ width: this.immersiveMode ? 0 : 0.7, color: $r('app.color.on_surface_variant') }).borderRadius(14)
              .scale({ x: 1.4, y: 1.55 }).margin({ right: 8 }).selectedColor($r('app.color.primary'))
              .onChange((value: boolean) => { this.immersiveMode = value; this.save(); })
          }.width('100%').constraintSize({ minHeight: 64 })
        }.padding({ left: 14, right: 14, top: 14, bottom: 8 }).width('100%').borderRadius(16).border({ width: 1, color: $r('app.color.outline') })
        ReaderDisplayOptions({ displayState: this.displayState })
        Button($r('app.string.prefs_more')).fontSize(15).height(48).fontColor($r('app.color.primary'))
          .backgroundColor(Color.Transparent).onClick(() => { this.advanced = !this.advanced; })
        if (this.advanced) {
        Row() {
          Text($r('app.string.horizontal_page_turning')).fontSize(16).fontColor($r('app.color.on_surface')).layoutWeight(1)
          Toggle({ type: ToggleType.Switch, isOn: this.paginated }).selectedColor($r('app.color.primary'))
            .scale({ x: 1.4, y: 1.55 }).margin({ right: 8 })
            .onChange((value: boolean) => { this.paginated = value; this.save(); })
        }.width('100%').padding({ left: 14, right: 14 }).height(48)
        Text(localizedString($r('app.string.epub_font_size'), this.fontSize)).width('100%')
        Slider({ value: this.fontSize, min: 14, max: 30, step: 1 })
          .onChange((value: number) => { this.fontSize = value; this.save(); })
        Text(localizedString($r('app.string.epub_line_height'), this.lineHeight.toFixed(1))).width('100%')
        Slider({ value: this.lineHeight, min: 1.2, max: 2.4, step: 0.1 })
          .onChange((value: number) => { this.lineHeight = value; this.save(); })
        Text(localizedString($r('app.string.epub_page_margin'), this.pageMargin)).width('100%')
        Slider({ value: this.pageMargin, min: 0, max: 48, step: 4 })
          .onChange((value: number) => { this.pageMargin = value; this.save(); })
        Select([0, 8, 16, 24, 32, 48].map((value: number): SelectOption =>
          ({ value: localizedString($r('app.string.epub_top_spacing'), value) })))
          .selected([0, 8, 16, 24, 32, 48].indexOf(this.topSpacing)).width('100%')
          .value(localizedString($r('app.string.epub_top_spacing'), this.topSpacing))
          .onSelect((index: number) => { this.topSpacing = [0, 8, 16, 24, 32, 48][index]; this.save(); })
        Row() {
          Text($r('app.string.dark_reading_background')).fontSize(16).layoutWeight(1)
          Toggle({ type: ToggleType.Switch, isOn: this.nightMode })
            .onChange((value: boolean) => { this.nightMode = value; this.save(); })
        }.padding(16).width('100%').backgroundColor(KomeliaColors.surfaceHigh()).borderRadius(16)
        }
      }.padding({ left: 20, right: 20, bottom: 32 }).width('100%')
        .alignItems(HorizontalAlign.Start).justifyContent(FlexAlign.Start)
    }.width('100%').height('100%').align(Alignment.Top)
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
