import { AppPreferences } from '../persistence/AppPreferences';
import { AppThemeMode } from '../core/design/KomeliaDesign';
import { localizedString } from '../core/i18n/LocalizedResources';
import { KomeliaColors } from '../core/design/KomeliaDesign';
import { router } from '@kit.ArkUI';
import { AppState } from '../state/AppState';

@Component
export struct SettingsPage {
  @ObjectLink state: AppState;
  private confirmLogout(): void {
    this.getUIContext().showAlertDialog({
      title: $r('app.string.logout'),
      message: $r('app.string.logout_confirmation'),
      autoCancel: true,
      buttons: [
        { value: $r('app.string.cancel'), action: () => {} },
        {
          value: $r('app.string.logout'),
          style: DialogButtonStyle.HIGHLIGHT,
          fontColor: $r('app.color.error'),
          action: () => {
            this.state.signOut();
          }
        }
      ]
    });
  }

  @StorageLink('settingsSection') section: number = 0;
  @StorageProp('glassNavigation') glass: boolean = false;
  @StorageProp('oledMode') oled: boolean = false;
  @StorageProp('settingsTheme') theme: number = 0;

  aboutToAppear(): void {
    AppPreferences.getString('appTheme').then(theme => {
      AppStorage.setOrCreate('settingsTheme', theme === AppThemeMode.DARK ? 1 : 0);
    });
  }

  private styleLabel(): string {
    const mode = this.oled ? 'OLED' : localizedString(this.theme === 1 ? $r('app.string.dark_theme') : $r('app.string.light_theme'));
    return mode + ' · ' + localizedString(this.glass ? $r('app.string.prefs_glass') : $r('app.string.prefs_classic'));
  }

  @Builder
  private link(icon: Resource, title: Resource, hint: ResourceStr, id: string, open: () => void) {
    Row({ space: 14 }) {
      Stack() {
        Image(icon).width(21).height(21).fillColor($r('app.color.primary'))
      }.width(42).height(42).borderRadius(9).backgroundColor($r('app.color.primary_container'))
      Column({ space: 2 }) {
        Text(title).fontSize(16).fontWeight(FontWeight.Bold).fontColor($r('app.color.on_surface'))
        Text(id === 'settings_appearance' ? this.styleLabel() : hint).fontSize(12).fontColor($r('app.color.on_surface_variant')).maxLines(2)
      }.layoutWeight(1).alignItems(HorizontalAlign.Start)
      Image($r('app.media.settings_chevron')).width(18).height(18).fillColor($r('app.color.on_surface_variant'))
    }.width('100%').constraintSize({ minHeight: 67 }).padding({ top: 9, bottom: 9 })
      .id(id).onClick(open).accessibilityText(title)
  }

  @Builder
  private item(icon: Resource, title: Resource, route: string, id: string, forMe: boolean = true) {
    Row({ space: 10 }) {
      Image(icon).width(22).height(22).fillColor($r('app.color.on_surface'))
      Text(title).fontSize(16).fontWeight(FontWeight.Medium).layoutWeight(1).fontColor($r('app.color.on_surface'))
      Image($r('app.media.settings_chevron')).width(18).height(18).fillColor($r('app.color.on_surface_variant'))
    }.width('100%').constraintSize({ minHeight: 49 }).padding({ left: 14, right: 16 }).id(id)
      .onClick(() => router.pushUrl({ url: route, params: { forMe: forMe } }))
  }

  @Builder
  private divider() {
    Divider().color($r('app.color.outline')).strokeWidth(0.6)
  }

  @Builder
  private heading(label: Resource) {
    Text(label).fontSize(16).fontWeight(FontWeight.Medium).fontColor($r('app.color.on_surface_variant'))
      .width('100%').lineHeight(26)
  }

  @Builder
  private overview() {
    Column({ space: 8 }) {
      Text($r('app.string.settings')).fontSize(30).fontWeight(FontWeight.Bold).fontColor($r('app.color.on_surface'))
        .width('100%').padding({ left: 8, top: 36, bottom: 8 })
      Column() {
        this.heading($r('app.string.prefs_reading'))
        this.link($r('app.media.nav_library'), $r('app.string.prefs_reader'), $r('app.string.prefs_reader_desc'),
          'settings_epub_reader', () => router.pushUrl({ url: 'pages/EpubSettings' }))
        this.divider()
        this.link($r('app.media.settings_image'), $r('app.string.prefs_comic'), $r('app.string.prefs_comic_desc'),
          'settings_image_reader', () => router.pushUrl({ url: 'pages/ImageReaderSettings' }))
        this.divider()
        this.link($r('app.media.settings_appearance'), $r('app.string.appearance'), this.styleLabel(),
          'settings_appearance', () => router.pushUrl({ url: 'pages/AppearanceSettings' }))
        this.divider()
      }.width('100%').padding(14).backgroundColor(KomeliaColors.surfaceHigh(this.oled)).borderRadius(18)
      Column() {
        this.heading($r('app.string.prefs_files'))
        this.link($r('app.media.settings_download'), $r('app.string.prefs_local'), $r('app.string.prefs_local_desc'),
          'settings_local_libraries', () => router.pushUrl({ url: 'pages/LocalLibraries' }))
        this.divider()
        this.link($r('app.media.detail_download'), $r('app.string.prefs_download'), $r('app.string.prefs_download_desc'),
          'settings_offline', () => router.pushUrl({ url: 'pages/OfflineDownloads' }))
        this.divider()
      }.width('100%').padding(14).backgroundColor(KomeliaColors.surfaceHigh(this.oled)).borderRadius(18)
      Column() {
        this.heading($r('app.string.prefs_books'))
        this.link($r('app.media.settings_network'), $r('app.string.prefs_account'), $r('app.string.prefs_account_desc'),
          'settings_connections', () => { this.section = 1; })
        this.divider()
        this.link($r('app.media.nav_settings'), $r('app.string.prefs_advanced'), $r('app.string.prefs_admin_desc'),
          'settings_advanced', () => { this.section = 2; })
        this.divider()
      }.width('100%').padding(14).backgroundColor(KomeliaColors.surfaceHigh(this.oled)).borderRadius(18)
      Column() {
        this.link($r('app.media.settings_info'), $r('app.string.prefs_about'), $r('app.string.prefs_about_desc'),
          'settings_about', () => router.pushUrl({ url: 'pages/AboutSettings' }))
      }.width('100%').padding({ left: 14, right: 14 }).backgroundColor(KomeliaColors.surfaceHigh(this.oled)).borderRadius(18)
    }.width('100%')
  }

  @Builder
  private detail() {
    Column({ space: 8 }) {
      Row({ space: 8 }) {
        Button() { Image($r('app.media.navigation_back')).width(24).height(24).fillColor($r('app.color.on_surface')) }
          .width(48).height(48).backgroundColor(Color.Transparent).onClick(() => { this.section = 0; })
          .accessibilityText($r('app.string.back'))
        Text(this.section === 1 ? $r('app.string.prefs_account') : $r('app.string.prefs_advanced'))
          .fontSize(20).fontWeight(FontWeight.Bold).fontColor($r('app.color.on_surface'))
      }.height(78).width('100%')
      this.heading($r('app.string.application_settings'))
      Column() {
        if (this.section === 1) {
          this.item($r('app.media.settings_network'), $r('app.string.network_connection'), 'pages/ServerManagement', 'settings_network')
        } else {
          this.item($r('app.media.settings_tune'), $r('app.string.home_groups'), 'pages/HomeGroupSettings', 'settings_home_groups')
        }
      }.width('100%').border({ width: 1, color: $r('app.color.outline') }).borderRadius(16)
      if (this.section === 1 && this.state.isOnline) {
        this.heading($r('app.string.user_settings'))
        Column() {
          this.item($r('app.media.settings_account'), $r('app.string.my_account'), 'pages/AccountSettings', 'settings_account')
          this.divider()
          this.item($r('app.media.settings_history'), $r('app.string.my_authentication_activity'),
            'pages/AuthenticationActivity', 'settings_authentication_activity_me')
        }.width('100%').border({ width: 1, color: $r('app.color.outline') }).borderRadius(16)
      }
      if (this.section === 2 && this.state.canManageServer()) {
        this.heading($r('app.string.server_settings'))
        Column() {
          this.item($r('app.media.nav_settings'), $r('app.string.prefs_general'), 'pages/ServerSettings', 'settings_server')
          this.divider()
          this.item($r('app.media.settings_account'), $r('app.string.user_management'), 'pages/UsersSettings', 'settings_users')
          this.divider()
          this.item($r('app.media.settings_history'), $r('app.string.authentication_activity'), 'pages/AuthenticationActivity', 'settings_authentication_activity_all', false)
          this.divider()
          this.item($r('app.media.settings_server'), $r('app.string.media_management'), 'pages/Management', 'settings_management')
          this.divider()
          this.item($r('app.media.settings_info'), $r('app.string.announcements'), 'pages/Announcements', 'settings_announcements')
        }.width('100%').border({ width: 1, color: $r('app.color.outline') }).borderRadius(16)
      }
      if (this.state.canManageServer()) {
        this.heading($r('app.string.komf_settings'))
        Column() {
          this.item($r('app.media.settings_network'), $r('app.string.prefs_connect'), 'pages/KomfSettings', 'settings_komf')
        }.width('100%').border({ width: 1, color: $r('app.color.outline') }).borderRadius(16)
      }
      if (this.section === 1) {
        Row({ space: 10 }) {
          Image($r('app.media.settings_logout')).width(20).height(20).fillColor($r('app.color.on_surface'))
          Text($r('app.string.logout')).fontSize(16).fontColor($r('app.color.on_surface'))
        }.id('settings_logout').padding(14).width('100%').constraintSize({ minHeight: 48 })
          .border({ width: 1, color: $r('app.color.outline') }).borderRadius(16).onClick(() => this.confirmLogout())
      }
    }.padding({ left: 2, right: 2 }).width('100%')
  }

  build() {
    Scroll() {
      Column() {
        if (this.section === 0) this.overview()
        else this.detail()
      }.padding({ left: 14, right: 14, bottom: 40 }).width('100%').constraintSize({ maxWidth: 840 })
    }.width('100%').height('100%').id('settings_page').align(Alignment.Top).scrollBar(BarState.Off)
  }
}
