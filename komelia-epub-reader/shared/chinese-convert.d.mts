export type ChineseConversionMode = 'none' | 'to_simplified' | 'to_traditional';

export function convertChineseText(text: string, mode: ChineseConversionMode): string;
export function applyChineseConversionToRoot(root: Element | null | undefined, mode: ChineseConversionMode): void;
