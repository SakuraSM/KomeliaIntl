import type {ChineseConversionMode} from './chinese-convert.d.mts';

export type EpubTextAlign = 'start' | 'justify';

export interface EpubTypographyState {
  paragraphSpacingEm: number;
  firstLineIndent: boolean;
  letterSpacingEm: number;
  textAlign: EpubTextAlign;
  chineseConversion: ChineseConversionMode;
}

export interface EpubTypographyPatch {
  paragraphSpacingEm?: number;
  firstLineIndent?: boolean;
  letterSpacingEm?: number;
  textAlign?: EpubTextAlign;
  chineseConversion?: ChineseConversionMode;
}

export const DEFAULT_TYPOGRAPHY_STATE: EpubTypographyState;
export function normalizeTypographyState(raw: unknown): EpubTypographyState;
export function buildTypographyCss(state: EpubTypographyState, scopeSelector?: string): string;
