export interface ChromeAppearance {
  surfaceStyle?: 'CLASSIC' | 'LIQUID_GLASS';
  theme?: 'LIGHT' | 'DARK' | 'DARKER';
  reduceTransparency?: boolean;
  reducedMotion?: boolean;
  renderingSupported?: boolean;
  isMacOS?: boolean;
  isAndroid?: boolean;
  safeTopDp?: number;
  safeBottomDp?: number;
  imeBottomDp?: number;
}
export interface NormalizedChromeAppearance {
  surface: 'classic' | 'glass' | 'solid';
  theme: 'LIGHT' | 'DARK' | 'DARKER';
  reducedMotion: boolean;
}
export interface ReaderViewportDimensions {
  width: number;
  height: number;
}
export interface ReaderViewportMeasurementInput {
  windowWidth?: number;
  windowHeight?: number;
  visualWidth?: number;
  visualHeight?: number;
  imeActive?: boolean;
  noteModalOpen?: boolean;
}
export function normalizeChromeAppearance(value: unknown): NormalizedChromeAppearance;
export function refreshChromeAppearance(
  host?: {getChromeAppearance?: () => Promise<{result: ChromeAppearance}>},
  root?: {dataset: Record<string, string | undefined>; style?: {setProperty?: (name: string, value: string) => void; removeProperty?: (name: string) => void}},
): Promise<NormalizedChromeAppearance>;
export function parseImeBottomCommand(command: unknown): number | null;
export function applyImeBottomInset(
  imeBottomDp: number | undefined,
  root?: {dataset?: Record<string, string | undefined>; style?: {setProperty?: (name: string, value: string) => void; removeProperty?: (name: string) => void}},
): number;
export function shouldSuppressImeViewportResize(options?: {
  imeActive?: boolean;
  modalOpen?: boolean;
  width?: number;
  previousWidth?: number;
}): boolean;
export function resolveReaderViewportDimensions(
  input: ReaderViewportMeasurementInput,
  previous?: ReaderViewportDimensions,
): ReaderViewportDimensions;

export function prefersReducedChromeMotion(): boolean;

export function createViewportGuard(onSettled: () => void): {
  hold(size: ReaderViewportDimensions): void;
  blocked(active: boolean, width: number, height: number): boolean;
  reset(): void;
};
