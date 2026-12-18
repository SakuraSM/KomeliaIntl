import { window } from '@kit.ArkUI';

export function preferredAppOrientation(): window.Orientation {
  return window.Orientation.AUTO_ROTATION_RESTRICTED;
}

export function themeSystemBars(light: boolean): window.SystemBarProperties {
  const color = light ? '#13283E' : '#EDF4FB';
  return { statusBarColor: '#00000000', navigationBarColor: '#00000000',
    statusBarContentColor: color, navigationBarContentColor: color };
}
