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
    if (this.imageMode()) this.hints = await AppPreferences.getBoolean('image.modeHints', true);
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
      if (this.imageMode()) await AppPreferences.putBoolean('image.modeHints', this.hints);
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
  option(label: Resource, checked: boolean, toggle: (value: boolean) => void) {
    Row() {
      Text(label).layoutWeight(1)
      Toggle({ type: ToggleType.Switch, isOn: checked })
        .onChange((value: boolean) => { toggle(value); this.save(); })
    }.width('100%').constraintSize({ minHeight: 44 })
  }

  build() {
    Column() {
      this.option($r('app.string.keep_screen_on_while_reading'), this.displayState.keepOn,
        (value: boolean) => { this.displayState.keepOn = value; })
      if (this.displayState.imageMode()) {
        this.option($r('app.string.reader_mode_tip'), this.displayState.hints,
          (value: boolean) => { this.displayState.hints = value; })
      }
      this.option($r('app.string.reader_status_line'), this.displayState.status,
        (value: boolean) => { this.displayState.status = value; })
      this.option($r('app.string.reader_volume_turn'), this.displayState.volume,
        (value: boolean) => { this.displayState.volume = value; })
      this.option($r('app.string.reader_auto_light'), this.displayState.brightness < 0,
        (value: boolean) => { this.displayState.brightness = value ? -1 : 0.5; })
      if (this.displayState.brightness >= 0) {
        Slider({ min: 1, max: 100, value: Math.round(this.displayState.brightness * 100), step: 1 })
          .onChange((value: number, mode: SliderChangeMode) => {
            this.displayState.brightness = readerBrightness(value / 100);
            if (mode === SliderChangeMode.End || mode === SliderChangeMode.Click) this.save();
          })
      }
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
      Text(this.title).fontSize(12).fontColor(Color.White).maxLines(1)
        .textOverflow({ overflow: TextOverflow.Ellipsis }).layoutWeight(1)
      TextClock().format('HH:mm').fontSize(12).fontColor(Color.White)
      if (this.battery >= 0 && this.battery <= 100) {
        Text(this.battery + '%').fontSize(12).fontColor(Color.White)
      }
    }.padding({ left: 12, right: 12 }).height(22).width('100%').backgroundColor('#88121217')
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
      .padding({ bottom: this.chrome ? 92 : 12 }).hitTestBehavior(HitTestMode.Transparent)
  }
}
