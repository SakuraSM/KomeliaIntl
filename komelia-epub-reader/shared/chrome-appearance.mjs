/** Normalize an optional host bridge without changing publication or reader preferences. */
export function normalizeChromeAppearance(value) {
  const settings = value && typeof value === 'object' ? value : {};
  return {
    surface: settings.reduceTransparency === true || (settings.surfaceStyle === 'LIQUID_GLASS' && settings.renderingSupported === false) ? 'solid' : settings.surfaceStyle === 'LIQUID_GLASS' ? 'glass' : 'classic',
    theme: ['LIGHT', 'DARK', 'DARKER'].includes(settings.theme) ? settings.theme : 'DARK',
    reducedMotion: settings.reducedMotion === true,
  };
}

// A command from the host supersedes all outstanding appearance snapshots.
const imeRevisions = new WeakMap();
const appearanceRequests = new WeakMap();

/** Refresh on control entry; there is no timer or sampling work while controls are hidden. */
export async function refreshChromeAppearance(host = window, root = document.documentElement) {
  const request = {};
  appearanceRequests.set(root, request);
  const revision = imeRevisions.get(root);
  let appearance;
  let timeout;
  try {
    if (typeof host.getChromeAppearance === 'function') {
      const result = await Promise.race([
        host.getChromeAppearance(),
        new Promise(resolve => { timeout = setTimeout(() => resolve(undefined), 750); }),
      ]);
      appearance = result?.result;
    }
  } catch {
    // Older hosts do not expose the optional appearance bridge.
  } finally {
    clearTimeout(timeout);
  }
  const settings = normalizeChromeAppearance(appearance);
  if (appearanceRequests.get(root) !== request) {
    return settings;
  }
  root.dataset.komeliaSurface = settings.surface;
  root.dataset.komeliaTheme = settings.theme;
  root.dataset.komeliaReducedMotion = String(settings.reducedMotion);
  if (appearance?.isMacOS === true) root.dataset.komeliaPlatform = 'macos';
  else if (appearance?.isAndroid === true) root.dataset.komeliaPlatform = 'android';
  else delete root.dataset.komeliaPlatform;
  if (root?.style && typeof root.style.setProperty === 'function') {
    const safeTopDp = Number.isFinite(appearance?.safeTopDp) && appearance.safeTopDp > 0 ? Math.round(appearance.safeTopDp) : 0;
    const safeBottomDp = Number.isFinite(appearance?.safeBottomDp) && appearance.safeBottomDp > 0 ? Math.round(appearance.safeBottomDp) : 0;
    if (safeTopDp > 0) root.style.setProperty('--komelia-safe-top', `${safeTopDp}px`);
    else root.style.removeProperty?.('--komelia-safe-top');
    if (safeBottomDp > 0) root.style.setProperty('--komelia-safe-bottom', `${safeBottomDp}px`);
    else root.style.removeProperty?.('--komelia-safe-bottom');
  }
  if (revision === imeRevisions.get(root) && (!revision || !host.getChromeAppearance || appearance?.imeBottomDp != null)) {
    setImeInset(appearance?.imeBottomDp, root);
  }
  return settings;
}

export function parseImeBottomCommand(command) {
  if (typeof command !== 'string') return null;
  const match = /^ime_bottom:(\d+)$/.exec(command);
  return match ? Number.parseInt(match[1], 10) : null;
}

export function applyImeBottomInset(imeBottomDp, root = document.documentElement) {
  imeRevisions.set(root, {});
  return setImeInset(imeBottomDp, root);
}

function setImeInset(imeBottomDp, root) {
  const px = Number.isFinite(imeBottomDp) && imeBottomDp > 0 ? Math.round(imeBottomDp) : 0;
  if (root?.style) {
    if (px > 0 && typeof root.style.setProperty === 'function') {
      root.style.setProperty('--komelia-ime-bottom', `${px}px`);
    } else if (px <= 0 && typeof root.style.removeProperty === 'function') {
      root.style.removeProperty('--komelia-ime-bottom');
    }
  }
  if (root?.dataset) {
    if (px > 0) root.dataset.komeliaImeOpen = 'true';
    else delete root.dataset.komeliaImeOpen;
  }
  return px;
}

export function shouldSuppressImeViewportResize({ imeActive = false, modalOpen = false, width = 0, previousWidth = 0 } = {}) {
  if (!imeActive && !modalOpen) return false;
  if (!Number.isFinite(previousWidth) || previousWidth <= 0) return false;
  return Math.abs(width - previousWidth) <= 1;
}

export function resolveReaderViewportDimensions(input, previous) {
  const layoutWidth = input?.windowWidth || input?.visualWidth || 0;
  const layoutHeight = input?.windowHeight || input?.visualHeight || 0;
  const visualWidth = input?.visualWidth || layoutWidth;
  const visualHeight = input?.visualHeight || layoutHeight;

  if (
    (input?.imeActive || input?.noteModalOpen) &&
    previous &&
    previous.width > 0 &&
    previous.height > 0 &&
    Math.abs(layoutWidth - previous.width) <= 1
  ) {
    return previous;
  }

  const widthMatchesLayout = Math.abs(visualWidth - layoutWidth) <= 1;
  const isVerticalOnlyVisualShrink =
    widthMatchesLayout && layoutHeight > 0 && visualHeight > 0 && visualHeight < layoutHeight;

  return {
    width: layoutWidth || visualWidth,
    height: isVerticalOnlyVisualShrink ? layoutHeight : (visualHeight || layoutHeight),
  };
}

export function prefersReducedChromeMotion() {
  return document.documentElement.dataset.komeliaReducedMotion === 'true' || window.matchMedia('(prefers-reduced-motion: reduce)').matches;
}

// Android can report zero IME inset before the final layout resize. Release
// immediately on restoration or rotation. Bound the wait for split-screen changes.
export function createViewportGuard(onSettled) {
  let timer;
  let frozen;
  function reset() {
    clearTimeout(timer);
    timer = undefined;
    frozen = undefined;
  }
  function hold(size) {
    reset();
    frozen = size;
  }
  function blocked(active, width, height) {
    if (!frozen) {
      return false;
    }
    if (Math.abs(width - frozen.width) > 1 || (!active && height >= frozen.height - 1)) {
      reset();
      return false;
    }
    if (!active && timer === undefined) {
      timer = setTimeout(() => {
        reset();
        onSettled();
      }, 350);
    }
    return true;
  }
  return {hold, blocked, reset};
}
