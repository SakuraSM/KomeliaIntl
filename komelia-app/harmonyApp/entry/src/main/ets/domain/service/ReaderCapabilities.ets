import { deviceInfo } from '@kit.BasicServicesKit';

export function isReaderKitSupportedProduct(productModel: string): boolean {
  return productModel.trim().toLowerCase() !== 'emulator';
}

export class ReaderCapabilities {
  static nativeEpubAvailable(): boolean {
    return isReaderKitSupportedProduct(deviceInfo.productModel) &&
      canIUse('SystemCapability.Reader.ReaderService.BookParser') &&
      canIUse('SystemCapability.Reader.ReaderService.ReaderCore');
  }
}

export const readerCapabilities = new ReaderCapabilities();
