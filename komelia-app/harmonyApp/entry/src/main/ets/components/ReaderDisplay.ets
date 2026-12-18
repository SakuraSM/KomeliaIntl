import { KomeliaColors } from '../core/design/KomeliaDesign';
import { readerPageByteCache, readerPageImageCache, panelDetectionCache } from '../domain/service/ReaderPageCache';
import { common } from '@kit.AbilityKit';
import { window } from '@kit.ArkUI';
import { batteryInfo } from '@kit.BasicServicesKit';
import { KeyCode } from '@kit.InputKit';
import { readerBrightness } from '../model/ReaderSession';
import { AppPreferences } from '../persistence/AppPreferences';
import { SerialTaskGate } from '../domain/service/ReaderRequestToken';

const displayGate = new SerialTaskGate();

@Observed
export class ReaderDisplay {
  brightness: number = -1;
  keepOn: boolean = false;
  status: boolean = true;
  volume: boolean = false;
  hints: boolean = true;
  previews: boolean = true;
  smooth: boolean = true;
  imageMode(): boolean { return this.prefix === 'image'; }
  private prefix: string;
  private active: boolean = false;
  private main?: window.Window;
  private original?: window.WindowProperties;

  constructor(prefix: string) {
    this.prefix = prefix;
  }

  async load(): Promise<void> {
    this.brightness = readerBrightness(await AppPreferences.getNumber(this.prefix + '.brightness', -1));
    this.keepOn = await AppPreferences.getBoolean(this.prefix + '.keepScreenOn');
    this.status = await AppPreferences.getBoolean(this.prefix + '.status', true);
    if (this.imageMode()) {
      this.hints = await AppPreferences.getBoolean('image.modeHints', true);
      this.previews = await AppPreferences.getBoolean('image.previews', true);
    }
    this.smooth = await AppPreferences.getBoolean(this.prefix + '.smooth', true);
    this.volume = await AppPreferences.getBoolean(this.prefix + '.volume');
  }

  async show(context: common.UIAbilityContext): Promise<void> {
    this.active = true;
    await displayGate.enter();
    try {
      if (!this.active || this.main) return;
      const win = await context.windowStage.getMainWindow();
      await this.load();
      if (!this.active) return;
      this.original = win.getWindowProperties();
      this.main = win;
      if (this.prefix === 'image') await win.setWindowSystemBarEnable([]).catch(() => {});
      await win.setWindowBrightness(this.brightness);
      await win.setWindowKeepScreenOn(this.keepOn);
    } finally {
      displayGate.leave();
    }
  }

  async hide(): Promise<void> {
    this.active = false;
    await displayGate.enter();
    try {
      if (this.main && this.original) {
        try {
          if (this.prefix === 'image') await this.main.setWindowSystemBarEnable(['status', 'navigation']).catch(() => {});
          await this.main.setWindowBrightness(this.original.brightness);
        }
        finally { await this.main.setWindowKeepScreenOn(this.original.isKeepScreenOn); }
      }
    } finally {
      this.main = undefined;
      this.original = undefined;
      displayGate.leave();
    }
  }

  async save(): Promise<void> {
    await displayGate.enter();
    try {
      if (this.main && this.active) {
        await this.main.setWindowBrightness(this.brightness);
        await this.main.setWindowKeepScreenOn(this.keepOn);
      }
      if (this.imageMode()) {
        await AppPreferences.putBoolean('image.modeHints', this.hints);
        await AppPreferences.putBoolean('image.previews', this.previews);
      }
      await AppPreferences.putBoolean(this.prefix + '.smooth', this.smooth);
      await AppPreferences.putNumber(this.prefix + '.brightness', this.brightness);
      await AppPreferences.putBoolean(this.prefix + '.keepScreenOn', this.keepOn);
      await AppPreferences.putBoolean(this.prefix + '.status', this.status);
      await AppPreferences.putBoolean(this.prefix + '.volume', this.volume);
    } finally {
      displayGate.leave();
    }
  }

  handleKey(event: KeyEvent, turn: (next: boolean) => void): boolean {
    if (!this.volume || !this.active || (event.keyCode !== KeyCode.KEYCODE_VOLUME_DOWN &&
      event.keyCode !== KeyCode.KEYCODE_VOLUME_UP)) return false;
    if (event.type === KeyType.Down) turn(event.keyCode === KeyCode.KEYCODE_VOLUME_DOWN);
    return true;
  }
}

@Component
export struct ReaderDisplayOptions {
  @ObjectLink displayState: ReaderDisplay;

  private save(): void {
    this.displayState.save().catch(() => {
      this.getUIContext().getPromptAction().showToast({ message: $r('app.string.reader_save_error') });
    });
  }

  @Builder
  option(label: Resource, checked: () => boolean, toggle: (value: boolean) => void, hint?: Resource) {
    Row({ space: 8 }) {
      Column({ space: 2 }) {
        Text(label).fontSize(16).fontColor($r('app.color.on_surface'))
        if (hint) Text(hint).fontSize(12).lineHeight(17).fontColor($r('app.color.on_surface_variant'))
      }.alignItems(HorizontalAlign.Start).layoutWeight(1)
      Toggle({ type: ToggleType.Switch, isOn: checked() }).selectedColor($r('app.color.primary'))
        .switchStyle({ pointRadius: checked() ? 8 : 6, unselectedColor: KomeliaColors.surfaceContainerHigh() })
        .switchPointColor(checked() ? KomeliaColors.surfaceHigh() : $r('app.color.on_surface_variant'))
        .border({ width: checked() ? 0 : 0.7, color: $r('app.color.on_surface_variant') }).borderRadius(14)
        .scale({ x: 1.4, y: 1.55 }).margin({ left: 6, right: 8 }).accessibilityText(label).onChange((value: boolean) => { toggle(value); this.save(); })
    }.width('100%').constraintSize({ minHeight: 54 })
  }

  build() {
    Column({ space: this.displayState.imageMode() ? 9 : 0 }) {
      Column() {
        if (this.displayState.imageMode()) {
          this.option($r('app.string.prefs_mode'), () => this.displayState.hints,
            (value: boolean) => { this.displayState.hints = value; }, $r('app.string.prefs_mode_desc'))
          this.option($r('app.string.prefs_preview'), () => this.displayState.previews,
            (value: boolean) => { this.displayState.previews = value; }, $r('app.string.prefs_scrub_desc'))
        }
        this.option($r('app.string.reader_volume_turn'), () => this.displayState.volume,
          (value: boolean) => { this.displayState.volume = value; })
        if (!this.displayState.imageMode()) {
          this.option($r('app.string.prefs_motion'), () => this.displayState.smooth,
            (value: boolean) => { this.displayState.smooth = value; })
        }
        if (this.displayState.imageMode()) {
          Button($r('app.string.prefs_clear_images')).height(44).fontSize(14)
            .fontColor($r('app.color.on_surface')).backgroundColor(KomeliaColors.surfaceContainerHigh())
            .onClick(() => {
              readerPageByteCache.clearUnused();
              readerPageImageCache.clearUnused();
              panelDetectionCache.clearUnused();
              this.getUIContext().getPromptAction().showToast({ message: $r('app.string.prefs_freed') });
            })
        }
      }.padding({ left: 12, right: 12, top: this.displayState.imageMode() ? 7 : 0, bottom: this.displayState.imageMode() ? 21 : 0 }).width('100%').alignItems(HorizontalAlign.Start)
        .borderRadius(16).border({ width: 1, color: $r('app.color.outline') })
      Column({ space: 8 }) {
        Text($r('app.string.prefs_screen')).fontSize(14).fontWeight(FontWeight.Medium)
          .fontColor($r('app.color.on_surface_variant'))
        Row() {
          Image($r('app.media.settings_appearance')).width(17).height(17)
            .fillColor($r('app.color.on_surface_variant')).margin({ right: 6 })
          Text($r('app.string.prefs_brightness')).layoutWeight(1).fontSize(14).fontColor($r('app.color.on_surface'))
          Button(this.displayState.brightness < 0 ? $r('app.string.prefs_system') :
            Math.round(this.displayState.brightness * 100) + '%').height(40).fontSize(13)
            .backgroundColor(KomeliaColors.surfaceContainerHigh()).fontColor($r('app.color.on_surface'))
            .accessibilityText($r('app.string.reader_auto_light'))
            .onClick(() => { this.displayState.brightness = -1; this.save(); })
        }.width('100%')
        Slider({ min: 1, max: 100, value: this.displayState.brightness < 0 ? 50 :
          Math.round(this.displayState.brightness * 100), step: 1 }).width('100%')
          .selectedColor($r('app.color.primary')).blockColor($r('app.color.on_surface'))
          .onChange((value: number, mode: SliderChangeMode) => {
            this.displayState.brightness = readerBrightness(value / 100);
            if (mode === SliderChangeMode.End || mode === SliderChangeMode.Click) this.save();
          })
        this.option($r('app.string.keep_screen_on_while_reading'), () => this.displayState.keepOn,
          (value: boolean) => { this.displayState.keepOn = value; })
        this.option($r('app.string.prefs_status'), () => this.displayState.status,
          (value: boolean) => { this.displayState.status = value; }, $r('app.string.prefs_status_desc'))
      }.padding(14).width('100%').alignItems(HorizontalAlign.Start)
        .borderRadius(16).border({ width: 1, color: $r('app.color.outline') })
    }.width('100%')
  }
}

@Component
export struct ReaderStatus {
  @Prop title: string;
  @State battery: number = -1;
  private timer: number = -1;

  aboutToAppear(): void {
    this.battery = batteryInfo.batterySOC;
    this.timer = setInterval(() => { this.battery = batteryInfo.batterySOC; }, 60000);
  }

  aboutToDisappear(): void {
    clearInterval(this.timer);
  }

  build() {
    Row({ space: 10 }) {
      Text(this.title).fontSize(12).fontColor($r('app.color.on_surface_variant')).maxLines(1)
        .textOverflow({ overflow: TextOverflow.Ellipsis }).layoutWeight(1)
      TextClock().format('HH:mm').fontSize(12).fontColor($r('app.color.on_surface_variant'))
      if (this.battery >= 0 && this.battery <= 100) {
        Text(this.battery + '%').fontSize(12).fontColor($r('app.color.on_surface_variant'))
      }
    }.padding({ left: 16, right: 16 }).height(22).width('100%').backgroundColor(KomeliaColors.surfaceHigh())
      .hitTestBehavior(HitTestMode.None)
  }
}

@Component
export struct ReaderOverlay {
  @Prop title: string;
  @Prop chrome: boolean;
  @Prop showStatus: boolean;
  @Prop canReturn: boolean;
  onReturn: () => void = () => {};
  onDismiss: () => void = () => {};

  build() {
    Column({ space: 6 }) {
      if (this.canReturn) {
        Row({ space: 6 }) {
          Button($r('app.string.reader_return')).height(48).onClick(this.onReturn)
          Button('×').width(48).height(48).accessibilityText($r('app.string.reader_dismiss')).onClick(this.onDismiss)
        }
      }
      if (!this.chrome && this.showStatus) {
        ReaderStatus({ title: this.title })
      }
    }.width('100%').height('100%').justifyContent(FlexAlign.End)
      .padding({ bottom: this.chrome ? 92 : 16 }).hitTestBehavior(HitTestMode.Transparent)
  }
}
