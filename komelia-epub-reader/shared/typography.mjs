export const DEFAULT_TYPOGRAPHY_STATE = {
  paragraphSpacingEm: 0.6,
  firstLineIndent: false,
  letterSpacingEm: 0,
  textAlign: 'start',
  chineseConversion: 'none',
};

function clampNumber(value, min, max, fallback) {
  const numeric = typeof value === 'number' ? value : Number(value);
  if (!Number.isFinite(numeric)) return fallback;
  return Math.min(max, Math.max(min, numeric));
}

export function normalizeTypographyState(raw) {
  const input = raw && typeof raw === 'object' ? raw : {};
  const textAlign = input.textAlign === 'justify' ? 'justify' : 'start';
  const chineseConversion = input.chineseConversion === 'to_simplified' || input.chineseConversion === 'to_traditional'
    ? input.chineseConversion
    : 'none';
  return {
    paragraphSpacingEm: Number(clampNumber(input.paragraphSpacingEm, 0, 2, DEFAULT_TYPOGRAPHY_STATE.paragraphSpacingEm).toFixed(2)),
    firstLineIndent: Boolean(input.firstLineIndent),
    letterSpacingEm: Number(clampNumber(input.letterSpacingEm, 0, 0.25, DEFAULT_TYPOGRAPHY_STATE.letterSpacingEm).toFixed(2)),
    textAlign,
    chineseConversion,
  };
}

export function buildTypographyCss(rawState, scopeSelector = '.book-content') {
  const state = normalizeTypographyState(rawState);
  const rules = [];
  if (state.letterSpacingEm > 0) {
    rules.push(`${scopeSelector} { letter-spacing: ${state.letterSpacingEm}em !important; }`);
  }
  rules.push(
    `${scopeSelector} p { margin-block-end: ${state.paragraphSpacingEm}em !important; }`
  );
  if (state.firstLineIndent) {
    rules.push(
      `${scopeSelector} p:not(.ttu-img-parent):not([style*="text-align: center"]):not([style*="text-align:center"]) { text-indent: 2em !important; }`
    );
  }
  if (state.textAlign === 'justify') {
    rules.push(
      `${scopeSelector} p { text-align: justify !important; text-justify: inter-ideograph; line-break: strict; hanging-punctuation: allow-end; }`
    );
  }
  return rules.join('\n');
}
