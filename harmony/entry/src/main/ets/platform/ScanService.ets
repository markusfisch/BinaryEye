import { common } from '@kit.AbilityKit';
import { util } from '@kit.ArkTS';
import { image } from '@kit.ImageKit';
import { photoAccessHelper } from '@kit.MediaLibraryKit';
import { detectBarcode, generateBarcode, scanBarcode, scanCore } from '@kit.ScanKit';
import { BarcodeFormat } from '../model/BarcodeInput';
import { ScanEntry, ScanOrigin } from '../model/History';

export async function cameraScan(context: common.UIAbilityContext): Promise<scanBarcode.ScanResult[]> {
  // Default Scan Kit UI has its own system camera authorization; no CAMERA permission is needed here.
  const result = await scanBarcode.startScanForResult(context, {
    scanTypes: [scanCore.ScanType.ALL], enableMultiMode: false, enableAlbum: false
  });
  return result ? [result] : [];
}

export async function choosePhoto(): Promise<string | undefined> {
  const options = new photoAccessHelper.PhotoSelectOptions();
  options.MIMEType = photoAccessHelper.PhotoViewMIMETypes.IMAGE_TYPE;
  options.maxSelectNumber = 1;
  options.isPhotoTakingSupported = false;
  options.isEditSupported = false;
  const picked = await new photoAccessHelper.PhotoViewPicker().select(options);
  return picked?.photoUris?.[0];
}

export async function scanPhoto(uri: string): Promise<scanBarcode.ScanResult[]> {
  return detectBarcode.decode({ uri: uri }, { scanTypes: [scanCore.ScanType.ALL], enableMultiMode: true });
}

export function toEntries(results: scanBarcode.ScanResult[], origin: ScanOrigin): ScanEntry[] {
  const timestamp = Date.now();
  return results.filter((result: scanBarcode.ScanResult) =>
    !!result && typeof result.originalValue === 'string' && result.originalValue.length > 0)
    .map((result: scanBarcode.ScanResult): ScanEntry => ({
      id: util.generateRandomUUID(), text: result.originalValue, format: result.scanType, origin: origin,
      timestamp: timestamp
    }));
}

export function scanFormatLabel(format: number): string {
  switch (format) {
    case scanCore.ScanType.AZTEC_CODE: return 'Aztec';
    case scanCore.ScanType.CODABAR_CODE: return 'Codabar';
    case scanCore.ScanType.CODE39_CODE: return 'Code 39';
    case scanCore.ScanType.CODE93_CODE: return 'Code 93';
    case scanCore.ScanType.CODE128_CODE: return 'Code 128';
    case scanCore.ScanType.DATAMATRIX_CODE: return 'Data Matrix';
    case scanCore.ScanType.EAN8_CODE: return 'EAN-8';
    case scanCore.ScanType.EAN13_CODE: return 'EAN-13';
    case scanCore.ScanType.ITF14_CODE: return 'ITF-14';
    case scanCore.ScanType.PDF417_CODE: return 'PDF417';
    case scanCore.ScanType.QR_CODE: return 'QR Code';
    case scanCore.ScanType.UPC_A_CODE: return 'UPC-A';
    case scanCore.ScanType.UPC_E_CODE: return 'UPC-E';
    case scanCore.ScanType.MULTIFUNCTIONAL_CODE: return 'Multifunctional code';
    default: return 'Unknown format';
  }
}

function createScanType(format: BarcodeFormat): scanCore.ScanType {
  switch (format) {
    case BarcodeFormat.QR: return scanCore.ScanType.QR_CODE;
    case BarcodeFormat.CODE_128: return scanCore.ScanType.CODE128_CODE;
    case BarcodeFormat.CODE_39: return scanCore.ScanType.CODE39_CODE;
    case BarcodeFormat.EAN_8: return scanCore.ScanType.EAN8_CODE;
    case BarcodeFormat.EAN_13: return scanCore.ScanType.EAN13_CODE;
    case BarcodeFormat.UPC_A: return scanCore.ScanType.UPC_A_CODE;
    default: throw new Error('Unsupported generation format');
  }
}

export async function createPreview(format: BarcodeFormat, text: string): Promise<image.PixelMap> {
  const options: generateBarcode.CreateOptions = {
    scanType: createScanType(format), width: 960, height: format === BarcodeFormat.QR ? 960 : 480, margin: 10
  };
  if (format === BarcodeFormat.QR) {
    options.level = generateBarcode.ErrorCorrectionLevel.LEVEL_M;
  }
  return generateBarcode.createBarcode(text, options);
}
