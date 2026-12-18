import { KomeliaColors } from '../core/design/KomeliaDesign';
import { AppState } from '../state/AppState';
import { LoginPage } from './LoginPage';
import { MainShell } from './MainShell';

@Entry
@Component
struct Index {
  @State state: AppState = AppState.getInstance();
  @StorageProp('oledMode') oledMode: boolean = false;

  @StorageLink('settingsSection') settingsSection: number = 0;
  @State selectedSeriesIds: string[] = [];

  onBackPress(): boolean {
    if (this.settingsSection !== 0) {
      this.settingsSection = 0;
      return true;
    }
    if (!this.selectedSeriesIds.length) return false;
    this.selectedSeriesIds = [];
    return true;
  }

  aboutToAppear(): void {
    this.state.bootstrap();
  }

  build() {
    Stack({ alignContent: Alignment.TopStart }) {
      if (this.state.isBootstrapping) {
        Column({ space: 14 }) {
          Image($r('app.media.app_icon')).width(72).height(72).borderRadius(20)
          LoadingProgress().width(32).height(32).color($r('app.color.primary'))
        }
        .width('100%')
        .height('100%')
        .justifyContent(FlexAlign.Center)
      } else if (this.state.isAuthenticated) {
        MainShell({ state: this.state, selectedSeriesIds: $selectedSeriesIds })
      } else {
        LoginPage({ state: this.state })
      }
    }
    .width('100%')
    .height('100%')
    .align(Alignment.TopStart)
    .id('komelia_root')
    .backgroundColor(KomeliaColors.surface(this.oledMode))
  }
}
