import {BehaviorSubject} from 'rxjs';
import {
  externalFunctions,
  type EpubDeviceStatus,
  type EpubImmersionPatch,
  type EpubImmersionState,
} from '$lib/external';

export const DEFAULT_IMMERSION_STATE: EpubImmersionState = {
  keepScreenOn: false,
  screenBrightness: null,
  statusBarEnabled: true,
  volumeKeysNavigation: false,
  pageTurnAnimation: true,
  supportsBrightnessControl: false,
  supportsKeepScreenOn: false,
  isMobile: false,
};

export const immersionState$ = new BehaviorSubject<EpubImmersionState>(DEFAULT_IMMERSION_STATE);

function formatLocalClock(): string {
  const now = new Date();
  const hours = String(now.getHours()).padStart(2, '0');
  const minutes = String(now.getMinutes()).padStart(2, '0');
  return `${hours}:${minutes}`;
}

export const deviceStatus$ = new BehaviorSubject<EpubDeviceStatus>({
  timeText: formatLocalClock(),
  batteryPercent: null,
  isCharging: false,
});

export async function refreshImmersionState(): Promise<EpubImmersionState> {
  const next = await externalFunctions.getReaderImmersionState();
  immersionState$.next(next);
  return next;
}

export async function updateImmersionState(patch: EpubImmersionPatch): Promise<EpubImmersionState> {
  const optimistic: EpubImmersionState = {
    ...immersionState$.getValue(),
    ...(patch.keepScreenOn !== undefined ? {keepScreenOn: patch.keepScreenOn} : {}),
    ...(patch.clearScreenBrightness
      ? {screenBrightness: null}
      : patch.screenBrightness !== undefined
        ? {screenBrightness: patch.screenBrightness}
        : {}),
    ...(patch.statusBarEnabled !== undefined ? {statusBarEnabled: patch.statusBarEnabled} : {}),
    ...(patch.volumeKeysNavigation !== undefined
      ? {volumeKeysNavigation: patch.volumeKeysNavigation}
      : {}),
    ...(patch.pageTurnAnimation !== undefined ? {pageTurnAnimation: patch.pageTurnAnimation} : {}),
  };
  immersionState$.next(optimistic);
  const committed = await externalFunctions.updateReaderImmersionState(patch);
  immersionState$.next(committed);
  return committed;
}

export async function refreshDeviceStatus(): Promise<EpubDeviceStatus> {
  const next = await externalFunctions.getDeviceStatus();
  deviceStatus$.next({
    ...next,
    timeText: next.timeText || formatLocalClock(),
  });
  return deviceStatus$.getValue();
}
