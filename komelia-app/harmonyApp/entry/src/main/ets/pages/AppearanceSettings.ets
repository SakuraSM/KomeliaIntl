import { themeSystemBars } from '../core/window/AppWindowPolicy';
import { KomeliaColors, KomeliaGrid, KomeliaSettingsField } from '../core/design/KomeliaDesign';
import { ConfigurationConstant } from '@kit.AbilityKit';
import { i18n } from '@kit.LocalizationKit';
import { router } from '@kit.ArkUI';
import { AppContainer } from '../core/di/AppContainer';
import { AppLanguage, AppThemeMode } from '../core/design/KomeliaDesign';
import { preferredLanguageFor, preferredLanguageMatches } from '../core/i18n/AppLocale';
import { localizedString } from '../core/i18n/LocalizedResources';
import { AppPreferences } from '../persistence/AppPreferences';
import { AppNavigationFrame } from '../components/AppNavigationFrame';

@Entry
@Component
struct AppearanceSettings {
  @StorageLink('glassNavigation') glass: boolean = false;
  @StorageLink('reduceTransparency') opaque: boolean = false;
  @State widthVp: number = 400;
  @State themeIndex: number = 0;
  @State languageIndex: number = 0;
  @State cardWidth: number = KomeliaGrid.defaultCardWidth;

  aboutToAppear(): void { this.restore(); }
  private async restore(): Promise<void> {
    const theme = await AppPreferences.getString('appTheme', AppThemeMode.LIGHT);
    const language = await AppPreferences.getString('appLanguage', AppLanguage.SYSTEM);
    this.cardWidth = KomeliaGrid.normalizedCardWidth(
      await AppPreferences.getNumber('gridCardWidth', KomeliaGrid.defaultCardWidth));
    this.themeIndex = theme === AppThemeMode.DARK ? 1 : theme === AppThemeMode.DARKER ? 2 : 0;
    this.languageIndex = language === AppLanguage.EN ? 1 : language === AppLanguage.ZH_CN ? 2 : 0;
  }
  private async setCardWidth(value: number): Promise<void> {
    this.cardWidth = KomeliaGrid.normalizedCardWidth(value);
    AppStorage.setOrCreate('gridCardWidth', this.cardWidth);
    await AppPreferences.putNumber('gridCardWidth', this.cardWidth);
  }
  private async setTheme(index: number): Promise<void> {
    this.themeIndex = index;
    AppStorage.setOrCreate('settingsTheme', index);
    const value = index === 1 ? AppThemeMode.DARK : index === 2 ? AppThemeMode.DARKER : AppThemeMode.LIGHT;
    await AppPreferences.putString('appTheme', value);
    AppStorage.setOrCreate('oledMode', value === AppThemeMode.DARKER);
    const context = AppContainer.requireContext();
    context.getApplicationContext().setColorMode(index === 0
      ? ConfigurationConstant.ColorMode.COLOR_MODE_LIGHT : ConfigurationConstant.ColorMode.COLOR_MODE_DARK);
    const mainWindow = await context.windowStage.getMainWindow();
    await mainWindow.setWindowSystemBarProperties(themeSystemBars(index === 0));
  }
  private async setLanguage(index: number): Promise<void> {
    this.languageIndex = index;
    const value = index === 1 ? AppLanguage.EN : index === 2 ? AppLanguage.ZH_CN : AppLanguage.SYSTEM;
    await AppPreferences.putString('appLanguage', value);
    const desired = preferredLanguageFor(value);
    if (!preferredLanguageMatches(i18n.System.getAppPreferredLanguage(), desired)) {
      i18n.System.setAppPreferredLanguage(desired);
    }
  }

  private themeOptions(): SelectOption[] {
    return [
      { value: localizedString($r('app.string.light_theme')) },
      { value: localizedString($r('app.string.dark_theme')) },
      { value: 'OLED' }
    ];
  }
  private languageOptions(): SelectOption[] {
    return [
      { value: localizedString($r('app.string.follow_system')) },
      { value: localizedString($r('app.string.english_language')) },
      { value: localizedString($r('app.string.simplified_chinese')) }
    ];
  }
  private themeValue(): ResourceStr { return this.themeOptions()[this.themeIndex].value; }
  private languageValue(): ResourceStr { return this.languageOptions()[this.languageIndex].value; }

  @Builder
  private labeledSelect(label: Resource, options: SelectOption[], selected: () => number,
    value: () => ResourceStr, componentId: string, onSelect: (index: number) => void) {
    Row({ space: 8 }) {
      Text(label).fontSize(16).fontWeight(FontWeight.Medium).fontColor($r('app.color.on_surface')).layoutWeight(1)
      Select(options).selected(selected()).value(value())
        .height(KomeliaSettingsField.selectHeight).width(KomeliaSettingsField.width).backgroundColor(KomeliaColors.surfaceContainer())
        .font({ size: 14 }).fontColor($r('app.color.on_surface_variant')).borderRadius(12)
        .border({ width: 1, color: $r('app.color.outline') })
        .onSelect((index: number) => onSelect(index))
    }.width('100%').constraintSize({ minHeight: KomeliaSettingsField.height }).id(componentId)
  }

  private previewColumns(): number {
    return Math.max(1, Math.min(5, Math.round(this.widthVp / this.cardWidth)));
  }

  @Builder
  private pageContent() {
    Column() {
      Row({ space: 8 }) {
        Button({ type: ButtonType.Circle }) {
          Image($r('app.media.navigation_back')).width(24).height(24).fillColor($r('app.color.on_surface'))
        }.width(48).height(48).backgroundColor(Color.Transparent).onClick(() => router.back())
          .accessibilityText($r('app.string.back'))
        Text($r('app.string.appearance')).fontSize(20).fontWeight(FontWeight.Bold).layoutWeight(1)
      }.height(80).width('100%')
      Scroll() {
        Column({ space: 16 }) {
          Column({ space: 7 }) {
            this.labeledSelect($r('app.string.prefs_style'),
              [{ value: localizedString($r('app.string.prefs_classic')) }, { value: localizedString($r('app.string.prefs_glass')) }],
              () => this.glass ? 1 : 0, () => this.glass ? $r('app.string.prefs_glass') : $r('app.string.prefs_classic'),
              'appearance_material', (index: number) => {
                this.glass = index === 1;
                AppPreferences.putBoolean('glassNavigation', this.glass);
              })
            Text($r('app.string.prefs_style_desc')).fontSize(13).lineHeight(19).fontColor($r('app.color.on_surface_variant'))
            Row({ space: 8 }) {
              Column({ space: 2 }) {
                Text($r('app.string.less_transparency')).fontSize(16).fontWeight(FontWeight.Medium)
                Text($r('app.string.prefs_less_desc')).fontSize(12).fontColor($r('app.color.on_surface_variant'))
              }.layoutWeight(1).alignItems(HorizontalAlign.Start)
              Toggle({ type: ToggleType.Switch, isOn: this.opaque }).enabled(this.glass)
                .switchPointColor(this.opaque ? KomeliaColors.surfaceHigh() : $r('app.color.on_surface_variant'))
                .scale({ x: 1.25, y: 1.35 }).margin({ right: 6 }).selectedColor($r('app.color.primary'))
                .onChange((value: boolean) => {
                  this.opaque = value;
                  AppPreferences.putBoolean('reduceTransparency', value);
                })
            }.width('100%').constraintSize({ minHeight: 52 })
            Divider().color($r('app.color.outline'))
            this.labeledSelect($r('app.string.application_theme'), this.themeOptions(), () => this.themeIndex,
              () => this.themeValue(), 'appearance_theme_field', (index: number) => this.setTheme(index))
            Divider().color($r('app.color.outline'))
            this.labeledSelect($r('app.string.language'), this.languageOptions(), () => this.languageIndex,
              () => this.languageValue(), 'appearance_language_field', (index: number) => this.setLanguage(index))
          }.width('100%').padding(12).borderRadius(16).border({ width: 1, color: $r('app.color.outline') })
          Column({ space: 10 }) {
            Row() {
              Text($r('app.string.prefs_size')).fontSize(16).fontWeight(FontWeight.Medium).layoutWeight(1)
              Button($r('app.string.prefs_reset')).fontSize(12).height(48).backgroundColor(Color.Transparent)
                .fontColor($r('app.color.primary')).onClick(() => this.setCardWidth(KomeliaGrid.defaultCardWidth))
            }.width('100%')
            Slider({ value: this.cardWidth, min: KomeliaGrid.minimumCardWidth,
              max: KomeliaGrid.maximumCardWidth, step: 10 }).selectedColor($r('app.color.primary'))
              .blockColor($r('app.color.on_surface')).width('100%').onChange((value: number) => this.setCardWidth(value))
            Text($r('app.string.prefs_size_desc')).fontSize(13).width('100%').fontColor($r('app.color.on_surface_variant'))
            Grid() {
              ForEach([0,1,2,3,4,5], (i: number) => {
                GridItem() {
                  Column() {}.width('100%').aspectRatio(0.703).borderRadius(10).backgroundColor(KomeliaColors.surfaceHigh())
                    .border({ width: 1, color: $r('app.color.outline') })
                }
              })
            }.width('100%').columnsTemplate(KomeliaGrid.template(this.previewColumns())).columnsGap(8).rowsGap(8)
          }.width('100%').padding(14).borderRadius(16).border({ width: 1, color: $r('app.color.outline') })
        }.width('100%').padding({ left: 20, right: 20, bottom: 32 })
          .onAreaChange((_, area) => { this.widthVp = Number(area.width); })
      }.layoutWeight(1).width('100%').scrollBar(BarState.Off)
    }.width('100%').height('100%').id('appearance_settings_page')
      .align(Alignment.Top).alignItems(HorizontalAlign.Start)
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
