export enum BarcodeFormat {
  QR,
  CODE_128,
  CODE_39,
  EAN_8,
  EAN_13,
  UPC_A
}

export interface FormatChoice {
  format: BarcodeFormat;
  label: string;
  hint: string;
}

export const FORMAT_CHOICES: FormatChoice[] = [
  { format: BarcodeFormat.QR, label: 'QR Code', hint: 'Text, up to 512 characters' },
  { format: BarcodeFormat.CODE_128, label: 'Code 128', hint: 'A–Z, a–z, 0–9, space or - . $ / + % * (up to 80)' },
  { format: BarcodeFormat.CODE_39, label: 'Code 39', hint: 'A–Z, 0–9, space or - . $ / + % (up to 80)' },
  { format: BarcodeFormat.EAN_8, label: 'EAN-8', hint: '7 digits; check digit added automatically' },
  { format: BarcodeFormat.EAN_13, label: 'EAN-13', hint: '12 digits, starting with 1–9; check digit added' },
  { format: BarcodeFormat.UPC_A, label: 'UPC-A', hint: '11 digits; check digit added automatically' }
];

export function isBarcodeInputValid(format: BarcodeFormat, text: string): boolean {
  // No trimming/normalisation: the app encodes exactly what the user enters.
  if (!text.trim() || text.includes('\u0000')) {
    return false;
  }
  // Reject any lone UTF-16 surrogate instead of handing malformed Unicode to Scan Kit.
  if (/[\uD800-\uDBFF](?![\uDC00-\uDFFF])|(^|[^\uD800-\uDBFF])[\uDC00-\uDFFF]/.test(text)) {
    return false;
  }
  // (?![\s\S]) is a strict end-of-input check; $ alone can permit a final newline.
  switch (format) {
    case BarcodeFormat.QR:
      return Array.from(text).length <= 512;
    case BarcodeFormat.CODE_128:
      return /^[A-Za-z0-9 .$/+%*\-]{1,80}(?![\s\S])/.test(text);
    case BarcodeFormat.CODE_39:
      return /^[A-Z0-9 .$/+%\-]{1,80}(?![\s\S])/.test(text);
    case BarcodeFormat.EAN_8:
      return /^[0-9]{7}(?![\s\S])/.test(text);
    case BarcodeFormat.EAN_13:
      return /^[1-9][0-9]{11}(?![\s\S])/.test(text);
    case BarcodeFormat.UPC_A:
      return /^[0-9]{11}(?![\s\S])/.test(text);
    default:
      return false;
  }
}
