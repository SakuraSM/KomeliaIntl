import { coverImageCache } from '../components/AuthenticatedImage';
import { panelDetectionCache, readerPageByteCache, readerPageImageCache } from '../domain/service/ReaderPageCache';
import { openReaderPage } from '../core/navigation/ReaderNavigation';
import { KomeliaColors } from '../core/design/KomeliaDesign';
import { AppNavigationFrame } from '../components/AppNavigationFrame';
import { router } from '@kit.ArkUI';
import { EmptyState, LoadingState } from '../components/CommonUi';
import { localizedString } from '../core/i18n/LocalizedResources';
import { TaskPhase } from '../core/model/UiState';
import { DownloadJobRecord, namespaceOf, OfflineBookRecord, OfflineLogLevel, OfflineLogRecord,
  OfflineMediaKind } from '../data/local/DatabaseModels';
import { downloadScheduler, offlineLogRepository, offlineRepository,
  sessionRepository } from '../data/repository/DefaultRepositories';
import { OfflineSessionProfile } from '../domain/repository/Repositories';
import { offlineDownloadService } from '../domain/service/OfflineDownloadService';
import { downloadRuntimeEvents, DownloadRuntimeEvent,
  DownloadRuntimeListener } from '../domain/service/DownloadRuntimeEvents';
import { formatDateTime } from '../model/UserPresentation';
import { AppState } from '../state/AppState';

interface OfflineRoute { downloads?: boolean; }

enum OfflineSettingsTab {
  ACCOUNTS = 0,
  DOWNLOADS = 1,
  LOGS = 2,
  CACHE = 3
}

@Entry
@Component
struct OfflineDownloads {
  @State selectedTab: OfflineSettingsTab = OfflineSettingsTab.ACCOUNTS;
  @State profiles: OfflineSessionProfile[] = [];
  @State books: OfflineBookRecord[] = [];
  @State jobs: DownloadJobRecord[] = [];
  @State logs: OfflineLogRecord[] = [];
  @State logLevel: OfflineLogLevel = OfflineLogLevel.ERROR;
  @State logPage: number = 0;
  @State totalLogPages: number = 0;
  @State loading: boolean = true;
  @State actionMessage: string = '';
  @State manageProfiles: boolean = false;
  @State bySeries: boolean = true;
  @State cacheType: number = 0;
  @State memoryBytes: number = 0;
  @State deleting: boolean = false;
  private namespace: string = '';
  private readonly logPageSize: number = 20;
  private readonly downloadListener: DownloadRuntimeListener = (event: DownloadRuntimeEvent): void => {
    this.applyDownloadEvent(event);
  };

  aboutToAppear(): void {
    if ((router.getParams() as OfflineRoute | undefined)?.downloads) this.selectedTab = OfflineSettingsTab.DOWNLOADS;
    this.updateNamespace();
    downloadRuntimeEvents.subscribe(this.downloadListener);
    this.load().catch(() => {});
  }

  aboutToDisappear(): void {
    downloadRuntimeEvents.unsubscribe(this.downloadListener);
  }

  private updateNamespace(): void {
    const key = AppState.getInstance().namespace;
    this.namespace = key === undefined ? '' : namespaceOf(key);
  }

  private applyDownloadEvent(event: DownloadRuntimeEvent): void {
    if (event.namespace !== undefined && event.namespace !== this.namespace) return;
    if (event.filesRemoved && event.bookId) {
      this.books = this.books.filter((book: OfflineBookRecord) => book.bookId !== event.bookId);
    }
    if (event.removed === true) {
      this.jobs = this.jobs.filter((job: DownloadJobRecord) => job.jobId !== event.jobId);
      return;
    }
    const index = this.jobs.findIndex((job: DownloadJobRecord) => job.jobId === event.jobId);
    if (index >= 0) {
      const current = this.jobs[index];
      const next: DownloadJobRecord = {
        title: event.title === undefined ? current.title : event.title,
        completedBytes: event.completedBytes === undefined ? current.completedBytes : event.completedBytes,
        totalBytes: event.totalBytes === undefined ? current.totalBytes : event.totalBytes,
        bytesPerSecond: event.bytesPerSecond === undefined ? current.bytesPerSecond : event.bytesPerSecond,
        namespace: current.namespace,
        jobId: current.jobId,
        bookId: event.bookId === undefined ? current.bookId : event.bookId,
        phase: event.phase === undefined ? current.phase : event.phase,
        completedParts: event.completedParts === undefined ? current.completedParts : event.completedParts,
        totalParts: event.totalParts === undefined ? current.totalParts : event.totalParts,
        attempts: current.attempts,
        errorMessage: event.errorMessage === undefined ? current.errorMessage : event.errorMessage,
        updatedAt: Date.now()
      };
      const jobs = this.jobs.slice();
      jobs[index] = next;
      this.jobs = jobs;
    } else if (event.namespace !== undefined && event.bookId !== undefined && event.phase !== undefined) {
      const job: DownloadJobRecord = {
        title: event.title || '',
        completedBytes: event.completedBytes || 0,
        totalBytes: event.totalBytes || 0,
        bytesPerSecond: event.bytesPerSecond || 0,
        namespace: event.namespace,
        jobId: event.jobId,
        bookId: event.bookId,
        phase: event.phase,
        completedParts: event.completedParts || 0,
        totalParts: event.totalParts || 0,
        attempts: 0,
        errorMessage: event.errorMessage || '',
        updatedAt: Date.now()
      };
      this.jobs = [job].concat(this.jobs);
    }
    if (event.record !== undefined) {
      const bookIndex = this.books.findIndex(
        (book: OfflineBookRecord) => book.bookId === event.record?.bookId);
      if (bookIndex >= 0) {
        const books = this.books.slice();
        books[bookIndex] = event.record;
        this.books = books;
      } else {
        this.books = [event.record].concat(this.books);
      }
    }
  }

  private async refreshDownloads(showLoading: boolean = false): Promise<void> {
    if (showLoading) this.loading = true;
    this.updateNamespace();
    try {
      const values = await Promise.all([
        offlineRepository.listBooks(this.namespace),
        downloadScheduler.jobs(this.namespace)
      ]);
      this.books = values[0];
      this.jobs = values[1];
    } finally {
      this.loading = false;
    }
  }

  private selectTab(tab: OfflineSettingsTab): void {
    if (this.selectedTab === tab) return;
    this.selectedTab = tab;
    if (tab === OfflineSettingsTab.CACHE) this.measureMemory();
  }

  private async refreshSelectedTab(): Promise<void> {
    if (this.selectedTab === OfflineSettingsTab.ACCOUNTS) {
      this.profiles = await sessionRepository.offlineProfiles();
    } else if (this.selectedTab === OfflineSettingsTab.DOWNLOADS || this.selectedTab === OfflineSettingsTab.CACHE) {
      await this.refreshDownloads(true);
      this.measureMemory();
    } else {
      await this.loadLogs();
    }
  }

  private async load(showLoading: boolean = true): Promise<void> {
    if (showLoading) this.loading = true;
    this.updateNamespace();
    try {
      const values = await Promise.all([
        sessionRepository.offlineProfiles(),
        offlineRepository.listBooks(this.namespace),
        downloadScheduler.jobs(this.namespace),
        offlineLogRepository.page(this.namespace, this.logLevel, this.logPage, this.logPageSize)
      ]);
      this.profiles = values[0];
      this.books = values[1];
      this.jobs = values[2];
      this.logs = values[3].content;
      this.totalLogPages = values[3].totalPages;
      if (this.logPage > 0 && this.logPage >= this.totalLogPages) {
        this.logPage = Math.max(0, this.totalLogPages - 1);
        await this.loadLogs();
      }
    } finally {
      this.loading = false;
    }
  }

  private async loadLogs(): Promise<void> {
    const page = await offlineLogRepository.page(
      this.namespace, this.logLevel, this.logPage, this.logPageSize);
    this.logs = page.content;
    this.totalLogPages = page.totalPages;
  }

  private serverIds(): string[] {
    const result: string[] = [];
    for (let index = 0; index < this.profiles.length; index++) {
      const serverId = this.profiles[index].serverId;
      if (!result.includes(serverId)) result.push(serverId);
    }
    return result;
  }

  private profilesForServer(serverId: string): OfflineSessionProfile[] {
    return this.profiles.filter((profile: OfflineSessionProfile) => profile.serverId === serverId);
  }

  private isCurrentProfile(profile: OfflineSessionProfile): boolean {
    return profile.namespace === this.namespace;
  }

  private serverContainsCurrentProfile(serverId: string): boolean {
    return this.profilesForServer(serverId).some(
      (profile: OfflineSessionProfile) => this.isCurrentProfile(profile));
  }

  private async enterOffline(profile: OfflineSessionProfile): Promise<void> {
    this.actionMessage = localizedString($r('app.string.entering_offline'));
    try {
      await AppState.getInstance().signInOffline(profile.namespace);
      router.back();
    } catch (error) {
      this.actionMessage = (error as Error).message;
    }
  }

  private async goOnline(): Promise<void> {
    this.actionMessage = localizedString($r('app.string.reconnecting'));
    try {
      const connected = await AppState.getInstance().reconnectConfiguredNetwork();
      this.actionMessage = connected ? localizedString($r('app.string.online')) :
        localizedString($r('app.string.connection_failed'));
      if (connected) router.back();
    } catch (error) {
      this.actionMessage = (error as Error).message;
    }
  }

  private confirmDeleteProfile(profile: OfflineSessionProfile): void {
    if (this.isCurrentProfile(profile)) return;
    this.getUIContext().showAlertDialog({
      title: $r('app.string.offline_delete_user_title'),
      message: localizedString($r('app.string.offline_delete_user_message'), profile.user.email),
      autoCancel: true,
      buttons: [
        { value: $r('app.string.cancel'), action: () => {} },
        { value: $r('app.string.delete'), style: DialogButtonStyle.HIGHLIGHT,
          fontColor: $r('app.color.error'), action: () => {
          this.deleteProfileData(profile).catch((error: Error) => this.actionMessage = error.message);
        } }
      ]
    });
  }

  private confirmDeleteServer(serverId: string): void {
    if (this.serverContainsCurrentProfile(serverId)) return;
    this.getUIContext().showAlertDialog({
      title: $r('app.string.offline_delete_server_title'),
      message: localizedString($r('app.string.offline_delete_server_message'), serverId),
      autoCancel: true,
      buttons: [
        { value: $r('app.string.cancel'), action: () => {} },
        { value: $r('app.string.delete'), style: DialogButtonStyle.HIGHLIGHT,
          fontColor: $r('app.color.error'), action: () => {
          this.deleteServerData(serverId).catch((error: Error) => this.actionMessage = error.message);
        } }
      ]
    });
  }

  private async deleteProfileData(profile: OfflineSessionProfile, reload: boolean = true): Promise<void> {
    const jobs = await downloadScheduler.jobs(profile.namespace);
    for (let index = 0; index < jobs.length; index++) {
      await offlineDownloadService.cancel(profile.namespace, jobs[index].bookId, jobs[index].jobId);
    }
    const books = await offlineRepository.listBooks(profile.namespace);
    for (let index = 0; index < books.length; index++) {
      await offlineDownloadService.delete(profile.namespace, books[index].bookId);
    }
    await offlineDownloadService.deleteNamespace(profile.namespace);
    await sessionRepository.deleteOfflineProfile(profile.namespace);
    this.actionMessage = localizedString($r('app.string.offline_user_deleted'));
    if (reload) await this.load(false);
  }

  private async deleteServerData(serverId: string): Promise<void> {
    const profiles = this.profilesForServer(serverId);
    for (let index = 0; index < profiles.length; index++) {
      await this.deleteProfileData(profiles[index], false);
    }
    this.actionMessage = localizedString($r('app.string.offline_server_deleted'));
    await this.load(false);
  }

  private formatBytes(value: number): string {
    if (value >= 1073741824) return `${(value / 1073741824).toFixed(1)} GiB`;
    if (value >= 1048576) return `${(value / 1048576).toFixed(1)} MiB`;
    return `${Math.max(0, value / 1024).toFixed(1)} KiB`;
  }

  private confirmDeleteBook(book: OfflineBookRecord): void {
    const namespace = this.namespace;
    this.getUIContext().showAlertDialog({
      title: $r('app.string.book_delete_download_title'),
      message: localizedString($r('app.string.book_delete_download_message'), book.title),
      buttons: [
        { value: $r('app.string.cancel'), action: () => {} },
        { value: $r('app.string.delete'), fontColor: $r('app.color.error'), action: () => {
          if (this.deleting || namespace !== this.namespace || namespace !== book.namespace) return;
          this.deleting = true;
          offlineDownloadService.delete(namespace, book.bookId).catch(() => {
            this.getUIContext().getPromptAction().showToast({ message: $r('app.string.prefs_delete_error') });
          }).finally(() => { this.deleting = false; });
        } }
      ]
    });
  }

  private measureMemory(): void {
    this.memoryBytes = coverImageCache.weight() + readerPageByteCache.weight() + readerPageImageCache.weight();
  }

  private confirmMemory(): void {
    this.measureMemory();
    this.getUIContext().showAlertDialog({
      title: localizedString($r('app.string.prefs_memory')) + ' · ' + this.formatBytes(this.memoryBytes),
      message: $r('app.string.prefs_clear_hint'),
      buttons: [
        { value: $r('app.string.cancel'), action: () => {} },
        { value: $r('app.string.prefs_clear'), action: () => this.clearUnused() }
      ]
    });
  }

  private clearUnused(): void {
    coverImageCache.clearUnused();
    readerPageByteCache.clearUnused();
    readerPageImageCache.clearUnused();
    panelDetectionCache.clearUnused();
    this.measureMemory();
    this.getUIContext().getPromptAction().showToast({ message: $r('app.string.prefs_freed') });
  }

  private cachedSeries(record: OfflineBookRecord): string {
    const item = AppState.getInstance().availableBooks.find(value => value.namespace === record.namespace &&
      value.book.id === record.bookId);
    return item?.book.seriesTitle || record.title;
  }

  private cachedBooks(): OfflineBookRecord[] {
    const books = this.books.filter(record => {
      if (this.cacheType === 0) return true;
      if (record.mediaKind === OfflineMediaKind.EPUB_FILE) return this.cacheType === 2;
      const item = AppState.getInstance().availableBooks.find(value => value.namespace === record.namespace &&
        value.book.id === record.bookId);
      const type = item?.book.media.mediaType.toLowerCase() || '';
      const category = type.includes('pdf') ? 3 : type.includes('zip') || type.includes('rar') ||
        type.includes('cbz') || type.includes('cbr') || type.startsWith('image/') ? 1 : 4;
      return category === this.cacheType;
    });
    if (!this.bySeries) return books;
    const names = new Map<string, string>();
    books.forEach(book => { names.set(book.bookId, this.cachedSeries(book)); });
    return books.sort((a, b) => (names.get(a.bookId) || '').localeCompare(names.get(b.bookId) || ''));
  }

  private downloadedBytes(): number {
    return this.books.reduce((sum: number, book: OfflineBookRecord) => sum + Math.max(0, book.sizeBytes), 0);
  }


  private openBook(book: OfflineBookRecord): void {
    openReaderPage(this.getUIContext(), book.mediaKind === OfflineMediaKind.EPUB_FILE, {
      bookId: book.bookId, initialPage: 0, bookTitle: book.title,
      seriesTitle: ''
    }, true);
  }

  private phaseLabel(phase: TaskPhase): string {
    if (phase === TaskPhase.QUEUED) return localizedString($r('app.string.queued'));
    if (phase === TaskPhase.RUNNING) return localizedString($r('app.string.downloading'));
    if (phase === TaskPhase.PAUSED) return localizedString($r('app.string.paused'));
    if (phase === TaskPhase.RETRYING) return localizedString($r('app.string.retrying'));
    if (phase === TaskPhase.FAILED) return localizedString($r('app.string.failed'));
    if (phase === TaskPhase.CANCELLED) return localizedString($r('app.string.cancelled'));
    return localizedString($r('app.string.completed'));
  }

  private startTaskAction(job: DownloadJobRecord, action: string): void {
    this.actionMessage = action === 'pause' ? localizedString($r('app.string.pausing')) :
      action === 'cancel' ? localizedString($r('app.string.cancelling')) :
        localizedString($r('app.string.resuming'));
    this.taskAction(job, action).catch((error: Error) => {
      this.actionMessage = error.message;
    });
  }

  private async taskAction(job: DownloadJobRecord, action: string): Promise<void> {
    const expectedPhase = action === 'pause' ? TaskPhase.PAUSED :
      action === 'cancel' || action === 'discard' ? TaskPhase.CANCELLED : TaskPhase.QUEUED;
    for (let index = 0; index < this.jobs.length; index++) {
      if (this.jobs[index].jobId === job.jobId) this.jobs[index].phase = expectedPhase;
    }
    this.jobs = this.jobs.slice();
    try {
      if (action === 'pause') await offlineDownloadService.pause(job.jobId);
      else if (action === 'cancel') {
        await offlineDownloadService.cancel(this.namespace, job.bookId, job.jobId);
      } else {
        offlineDownloadService.resume(this.namespace, job.bookId, job.jobId).catch(() => {
          if (this.namespace !== job.namespace) return;
          this.actionMessage = localizedString($r('app.string.prefs_retry_error'));
          this.refreshDownloads().catch(() => {});
        });
      }
      this.actionMessage = action === 'pause' ? localizedString($r('app.string.download_paused')) :
        action === 'cancel' ? localizedString($r('app.string.download_cancelled')) :
          localizedString($r('app.string.download_resumed'));
    } finally {
      await this.refreshDownloads();
    }
  }

  private confirmRemoveTask(job: DownloadJobRecord): void {
    this.getUIContext().showAlertDialog({
      title: $r('app.string.download_remove_title'),
      message: $r('app.string.download_remove_message'),
      buttons: [
        { value: $r('app.string.cancel'), action: () => {} },
        { value: $r('app.string.download_remove_task'), action: () => { this.removeTask(job, false); } },
        { value: $r('app.string.download_remove_files'), fontColor: $r('app.color.error'),
          action: () => { this.removeTask(job, true); } }
      ]
    });
  }

  private async removeTask(job: DownloadJobRecord, deleteFiles: boolean): Promise<void> {
    try {
      await offlineDownloadService.removeTask(this.namespace, job.bookId, job.jobId, deleteFiles);
      await this.refreshDownloads();
    } catch (error) { this.actionMessage = (error as Error).message; }
  }

  private async selectLogLevel(level: OfflineLogLevel): Promise<void> {
    this.logLevel = level;
    this.logPage = 0;
    await this.loadLogs();
  }

  private async changeLogPage(page: number): Promise<void> {
    this.logPage = Math.max(0, Math.min(page, Math.max(0, this.totalLogPages - 1)));
    await this.loadLogs();
  }

  private confirmClearLogs(): void {
    this.getUIContext().showAlertDialog({
      title: $r('app.string.offline_clear_logs'),
      message: $r('app.string.offline_clear_logs_message'),
      autoCancel: true,
      buttons: [
        { value: $r('app.string.cancel'), action: () => {} },
        { value: $r('app.string.clear'), style: DialogButtonStyle.HIGHLIGHT,
          fontColor: $r('app.color.error'), action: () => {
          offlineLogRepository.deleteAll(this.namespace).then(() => {
            this.logPage = 0;
            return this.loadLogs();
          }).catch((error: Error) => this.actionMessage = error.message);
        } }
      ]
    });
  }

  @Builder
  private tabButton(tab: OfflineSettingsTab, label: ResourceStr) {
    Button(label).padding({ left: 2, right: 2 }).fontSize(16)
      .height(42)
      .layoutWeight(1)
      .fontColor(this.selectedTab === tab ? $r('app.color.on_surface') :
        $r('app.color.on_surface_variant'))
      .type(ButtonType.Normal).backgroundColor(Color.Transparent).borderRadius(0)
      .border({ width: { bottom: this.selectedTab === tab ? 2 : 0 }, color: $r('app.color.primary') })
      .onClick(() => this.selectTab(tab))
  }

  @Builder
  private accountContent() {
    List({ space: 10 }) {
      if (this.actionMessage.length > 0) {
        ListItem() {
          Text(this.actionMessage).fontSize(13).fontColor($r('app.color.on_surface_variant'))
            .padding({ left: 14, right: 14, top: 8, bottom: 8 }).width('100%')
        }
      }
      ListItem() {
        Column({ space: 5 }) {
          Text(localizedString($r('app.string.prefs_user')) + '  ' + (AppState.getInstance().user?.email || '-'))
            .fontSize(16).width('100%')
          Text(localizedString($r('app.string.offline_account_status'), AppState.getInstance().isOnline ?
            localizedString($r('app.string.online')) : localizedString($r('app.string.offline')))).fontSize(16).width('100%')
          Text(localizedString($r('app.string.prefs_current_server')) + '  ' + AppState.getInstance().effectiveServerUrl)
            .fontSize(16).width('100%').maxLines(2)
          Button($r('app.string.prefs_show_offline')).height(44).fontSize(14)
            .fontColor($r('app.color.primary')).backgroundColor(Color.Transparent)
            .onClick(() => { this.manageProfiles = !this.manageProfiles; })
          if (this.manageProfiles) {
          if (AppState.getInstance().isOnline &&
            this.profiles.some((profile: OfflineSessionProfile) => this.isCurrentProfile(profile))) {
            Button($r('app.string.enter_offline')).height(40)
              .onClick(() => {
                const current = this.profiles.find(
                  (profile: OfflineSessionProfile) => this.isCurrentProfile(profile));
                if (current !== undefined) this.enterOffline(current);
              })
          } else if (!AppState.getInstance().isOnline) {
            Button($r('app.string.go_online')).height(40).onClick(() => this.goOnline())
          }
        }
        }.padding(10).width('100%').alignItems(HorizontalAlign.Start)
      }
      if (this.manageProfiles) {
      if (this.profiles.length === 0) {
        ListItem() { EmptyState($r('app.string.no_offline_accounts')) }
      } else {
        ForEach(this.serverIds(), (serverId: string) => {
          ListItem() {
            Column({ space: 8 }) {
              Row({ space: 8 }) {
                Column({ space: 2 }) {
                  Text(serverId).fontSize(15).fontWeight(FontWeight.Medium).maxLines(1)
                    .textOverflow({ overflow: TextOverflow.Ellipsis }).width('100%')
                  Text(localizedString($r('app.string.offline_available'),
                    this.profilesForServer(serverId).length))
                    .fontSize(12).fontColor($r('app.color.on_surface_variant')).width('100%')
                }.layoutWeight(1).alignItems(HorizontalAlign.Start)
                if (!this.serverContainsCurrentProfile(serverId)) {
                  Button($r('app.string.delete_server_data')).height(40)
                    .fontColor($r('app.color.error')).backgroundColor(Color.Transparent)
                    .onClick(() => this.confirmDeleteServer(serverId))
                }
              }.width('100%')
              ForEach(this.profilesForServer(serverId), (profile: OfflineSessionProfile) => {
                Row({ space: 8 }) {
                  Column({ space: 2 }) {
                    Text(profile.user.email).fontSize(15).maxLines(1)
                      .textOverflow({ overflow: TextOverflow.Ellipsis }).width('100%')
                    if (this.isCurrentProfile(profile)) {
                      Text($r('app.string.current_account')).fontSize(12).fontColor($r('app.color.primary'))
                    }
                  }.layoutWeight(1).alignItems(HorizontalAlign.Start)
                  if (!this.isCurrentProfile(profile)) {
                    Button($r('app.string.enter_offline')).height(40)
                      .onClick(() => this.enterOffline(profile))
                    Button($r('app.string.delete')).height(40)
                      .fontColor($r('app.color.error')).backgroundColor(Color.Transparent)
                      .onClick(() => this.confirmDeleteProfile(profile))
                  }
                }.width('100%').constraintSize({ minHeight: 52 })
                  .padding({ left: 10, right: 4, top: 4, bottom: 4 })
                  .backgroundColor(KomeliaColors.surfaceContainer()).borderRadius(12)
              }, (profile: OfflineSessionProfile) => profile.namespace)
            }
            .padding(14).width('100%').alignItems(HorizontalAlign.Start)
            .backgroundColor(KomeliaColors.surfaceHigh())
            .border({ width: 1, color: $r('app.color.outline') }).borderRadius(16)
          }
        }, (serverId: string) => serverId)
      }
      }
    }.layoutWeight(1).width('100%')
  }

  @Builder
  private downloadsContent() {
    if (this.jobs.length === 0) {
      Column({ space: 22 }) {
        Text($r('app.string.prefs_storage')).fontSize(14)
        Text($r('app.string.prefs_app_storage')).fontSize(13)
        Flex({ wrap: FlexWrap.Wrap }) {
          Button($r('app.string.prefs_manage_space')).margin({ right: 8, bottom: 6 }).height(44).fontSize(13).backgroundColor($r('app.color.primary'))
          .fontColor(KomeliaColors.surface()).onClick(() => this.selectTab(OfflineSettingsTab.CACHE))
          Button($r('app.string.prefs_clear_images')).height(44).fontSize(14).backgroundColor($r('app.color.primary'))
            .fontColor(KomeliaColors.surface()).onClick(() => this.clearUnused())
        }
        Text($r('app.string.prefs_await')).fontSize(14).fontColor($r('app.color.on_surface_variant'))
      }.width('100%').padding(12).alignItems(HorizontalAlign.Start)
    } else {
      List({ space: 8 }) {
        if (this.actionMessage.length > 0) {
          ListItem() {
            Text(this.actionMessage).fontSize(13).fontColor($r('app.color.on_surface_variant'))
              .padding({ left: 14, right: 14, top: 8, bottom: 8 }).width('100%')
          }
        }
        ForEach(this.jobs, (job: DownloadJobRecord) => {
          if (job.jobId.length > 0) {
            ListItem() {
              Column({ space: 6 }) {
                Row() {
                  Text(job.title || localizedString($r('app.string.download_task'), job.bookId))
                    .fontSize(15).fontWeight(FontWeight.Medium).layoutWeight(1)
                  Text(this.phaseLabel(job.phase)).fontSize(13).fontColor($r('app.color.primary'))
                }.width('100%')
                Progress({ value: job.completedParts, total: Math.max(1, job.totalParts),
                  type: ProgressType.Linear }).color($r('app.color.primary')).width('100%')
                Text(localizedString($r('app.string.page_progress'), job.completedParts,
                  job.totalParts > 0 ? `${job.totalParts}` : '…'))
                  .fontSize(12).fontColor($r('app.color.on_surface_variant')).width('100%')
                if (job.errorMessage.length > 0) {
                  Text(job.errorMessage).fontSize(12).fontColor($r('app.color.error'))
                }
                Text(`${this.formatBytes(job.completedBytes || 0)} / ` +
                  `${(job.totalBytes || 0) > 0 ? this.formatBytes(job.totalBytes || 0) : '—'}` +
                  `${job.phase === TaskPhase.RUNNING ? ' · ' + this.formatBytes(job.bytesPerSecond || 0) + '/s' : ''}`)
                  .fontSize(12).fontColor($r('app.color.on_surface_variant')).width('100%')
                Flex({ wrap: FlexWrap.Wrap }) {
                  if (job.phase === TaskPhase.RUNNING) {
                    Button($r('app.string.pause')).height(40)
                      .onClick((): void => this.startTaskAction(job, 'pause'))
                  } else if (job.phase === TaskPhase.PAUSED || job.phase === TaskPhase.FAILED || job.phase === TaskPhase.CANCELLED) {
                    Button(job.phase === TaskPhase.FAILED ? $r('app.string.retry') : $r('app.string.resume')).height(48).enabled(AppState.getInstance().isOnline)
                      .onClick((): void => this.startTaskAction(job, 'resume'))
                  }
                  if (job.phase === TaskPhase.RUNNING || job.phase === TaskPhase.QUEUED || job.phase === TaskPhase.PAUSED) {
                    Button($r('app.string.cancel')).height(40).fontColor($r('app.color.error'))
                      .backgroundColor(Color.Transparent)
                      .onClick((): void => this.startTaskAction(job, 'cancel'))
                  }
                  Button($r('app.string.delete')).height(40).fontColor($r('app.color.error'))
                    .backgroundColor(Color.Transparent)
                    .onClick((): void => this.confirmRemoveTask(job))
                }.width('100%')
              }.padding(16).width('100%').backgroundColor(KomeliaColors.surfaceHigh())
                .border({ width: 1, color: $r('app.color.outline') }).borderRadius(16)
            }
          }
        }, (job: DownloadJobRecord) => `${job.jobId}:${job.phase}:${job.completedParts}:${job.completedBytes}:${job.bytesPerSecond}:${job.errorMessage}`)
      }.layoutWeight(1).width('100%')
    }
  }

  @Builder
  private cacheContent() {
    List({ space: 18 }) {
      ListItem() {
        Row({ space: 6 }) {
          Text(localizedString($r('app.string.card_books'), this.books.length) + ' · ' + (this.downloadedBytes() ? this.formatBytes(this.downloadedBytes()) : '0 B'))
            .fontWeight(FontWeight.Bold).fontSize(14).layoutWeight(1).fontColor($r('app.color.on_surface'))
          Button($r('app.string.card_clear')).fontSize(14).height(44).accessibilityText($r('app.string.prefs_memory')).backgroundColor(Color.Transparent)
            .fontColor($r('app.color.primary')).onClick(() => this.confirmMemory())
        }.padding({ left: 22, right: 22, top: 12, bottom: 12 }).width('100%').backgroundColor(KomeliaColors.surfaceContainer()).borderRadius(14)
          .margin({ top: 10, bottom: 8 })
      }
        ListItem() {
          Row({ space: 6 }) {
            ForEach([localizedString($r('app.string.all')), localizedString($r('app.string.prefs_comics')), 'EPUB', 'PDF', localizedString($r('app.string.prefs_other'))],
              (label: string, index: number) => {
                Button(label).type(ButtonType.Normal).borderRadius(12).height(36).layoutWeight(1).fontSize(15).padding(2)
                  .border({ width: 1, color: $r('app.color.outline') })
                  .backgroundColor(this.cacheType === index ? KomeliaColors.surfaceContainerHigh() : Color.Transparent)
                  .fontColor($r('app.color.on_surface')).onClick(() => { this.cacheType = index; })
              })
          }.width('100%')
        }
        ListItem() {
          Row({ space: 8 }) {
            Button($r('app.string.prefs_group')).fontSize(15).height(40).fontColor($r('app.color.on_surface'))
              .backgroundColor(this.bySeries ? $r('app.color.primary_container') : KomeliaColors.surfaceContainer())
              .onClick(() => { this.bySeries = true; })
            Button($r('app.string.prefs_single')).fontSize(15).height(40).fontColor($r('app.color.on_surface'))
              .backgroundColor(!this.bySeries ? $r('app.color.primary_container') : KomeliaColors.surfaceContainer())
              .onClick(() => { this.bySeries = false; })
          }.width('100%')
        }
        if (this.cachedBooks().length === 0) {
          ListItem() {
            Column({ space: 8 }) {
              Text($r('app.string.prefs_empty_cache')).fontSize(16).fontWeight(FontWeight.Bold)
              Text($r('app.string.prefs_cached_desc')).fontSize(16).lineHeight(24).padding({ right: 22 }).fontColor($r('app.color.on_surface_variant'))
            }.width('100%').padding({ left: 24, right: 12, top: 20, bottom: 16 }).alignItems(HorizontalAlign.Start)
          }
        }
        ForEach(this.cachedBooks(), (book: OfflineBookRecord) => {
          ListItem() {
            Row({ space: 12 }) {
              Column({ space: 4 }) {
                if (this.bySeries) Text(this.cachedSeries(book)).fontSize(12).fontColor($r('app.color.primary'))
                Text(book.title).fontSize(16).fontWeight(FontWeight.Medium).maxLines(2).width('100%')
                Text(`${book.downloadedPages}/${book.pageCount} · ${this.formatBytes(book.sizeBytes)}`)
                  .fontSize(13).fontColor($r('app.color.on_surface_variant')).width('100%')
              }.layoutWeight(1).alignItems(HorizontalAlign.Start).onClick(() => this.openBook(book))
              Button($r('app.string.delete')).height(48).enabled(!this.deleting).fontColor($r('app.color.error'))
                .backgroundColor(Color.Transparent).onClick(() => this.confirmDeleteBook(book))
            }.padding(16).width('100%').backgroundColor(KomeliaColors.surfaceHigh())
              .border({ width: 1, color: $r('app.color.outline') }).borderRadius(16)
          }
        }, (book: OfflineBookRecord) => book.bookId)
    }.layoutWeight(1).width('100%')
  }

  @Builder
  private logsContent() {
    Column({ space: 10 }) {
      Row({ space: 8 }) {
        Button($r('app.string.errors')).height(40)
          .fontColor(this.logLevel === OfflineLogLevel.ERROR ? $r('app.color.primary') :
            $r('app.color.on_surface_variant'))
          .backgroundColor(this.logLevel === OfflineLogLevel.ERROR ?
            $r('app.color.primary_container') : Color.Transparent)
          .onClick(() => this.selectLogLevel(OfflineLogLevel.ERROR))
        Button($r('app.string.information')).height(40)
          .fontColor(this.logLevel === OfflineLogLevel.INFO ? $r('app.color.primary') :
            $r('app.color.on_surface_variant'))
          .backgroundColor(this.logLevel === OfflineLogLevel.INFO ?
            $r('app.color.primary_container') : Color.Transparent)
          .onClick(() => this.selectLogLevel(OfflineLogLevel.INFO))
        Blank().layoutWeight(1)
        Button($r('app.string.clear')).height(40).fontColor($r('app.color.error'))
          .backgroundColor(Color.Transparent).onClick(() => this.confirmClearLogs())
      }.width('100%')
      if (this.totalLogPages > 1) {
        Row({ space: 8 }) {
          Button($r('app.string.previous')).height(40).enabled(this.logPage > 0)
            .onClick(() => this.changeLogPage(this.logPage - 1))
          Text(localizedString($r('app.string.page_of'), this.logPage + 1,
            Math.max(1, this.totalLogPages))).fontSize(13)
            .fontColor($r('app.color.on_surface_variant')).layoutWeight(1).textAlign(TextAlign.Center)
          Button($r('app.string.next')).height(40)
            .enabled(this.logPage + 1 < this.totalLogPages)
            .onClick(() => this.changeLogPage(this.logPage + 1))
        }.width('100%')
      }
      if (this.logs.length === 0) {
        EmptyState($r('app.string.no_offline_logs'))
      } else {
        List({ space: 8 }) {
          ForEach(this.logs, (record: OfflineLogRecord) => {
            ListItem() {
              Row({ space: 12 }) {
                Text(record.message).fontSize(13)
                  .fontColor(record.level === OfflineLogLevel.ERROR ? $r('app.color.error') :
                    $r('app.color.on_surface')).layoutWeight(1)
                Text(formatDateTime(new Date(record.timestamp).toISOString()))
                  .fontSize(12).fontColor($r('app.color.on_surface_variant'))
              }.padding(14).width('100%').backgroundColor(KomeliaColors.surfaceHigh())
                .border({ width: 1, color: $r('app.color.outline') }).borderRadius(14)
            }
          }, (record: OfflineLogRecord) => `${record.id}`)
      }.layoutWeight(1).width('100%')
      }
    }.layoutWeight(1).width('100%')
  }

  @Builder
  private pageContent() {
    Column() {
      Row({ space: 8 }) {
        Button({ type: ButtonType.Circle }) { Image($r('app.media.navigation_back')).width(24).height(24).fillColor($r('app.color.on_surface')) }.width(48).height(48).fontColor($r('app.color.on_surface'))
          .backgroundColor(Color.Transparent).onClick(() => router.back())
          .accessibilityText($r('app.string.back'))
        Text($r('app.string.offline_mode')).fontSize(20).fontWeight(FontWeight.Bold)
          .fontColor($r('app.color.on_surface')).layoutWeight(1)
        Button($r('app.string.refresh')).height(48).fontSize(14).fontColor($r('app.color.primary'))
          .backgroundColor(Color.Transparent)
          .onClick(() => this.refreshSelectedTab().catch((error: Error) => this.actionMessage = error.message))
      }.height(80).width('100%')

      Row({ space: 0 }) {
        this.tabButton(OfflineSettingsTab.ACCOUNTS, $r('app.string.prefs_user'))
        this.tabButton(OfflineSettingsTab.DOWNLOADS, $r('app.string.downloads'))
        this.tabButton(OfflineSettingsTab.CACHE, $r('app.string.prefs_cache'))
        this.tabButton(OfflineSettingsTab.LOGS, $r('app.string.logs'))
      }.width('100%').backgroundColor(KomeliaColors.surfaceHigh()).borderRadius(6)
        .margin({ bottom: 12 })

      if (this.loading) {
        LoadingState()
      } else if (this.selectedTab === OfflineSettingsTab.ACCOUNTS) {
        this.accountContent()
      } else if (this.selectedTab === OfflineSettingsTab.DOWNLOADS) {
        this.downloadsContent()
      } else if (this.selectedTab === OfflineSettingsTab.CACHE) {
        this.cacheContent()
      } else {
        this.logsContent()
      }
    }
    .padding({ left: 12, right: 12, bottom: 12 }).width('100%').height('100%')
    .align(Alignment.Top)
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
