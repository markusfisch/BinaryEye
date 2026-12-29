import { common } from '@kit.AbilityKit';
import { preferences } from '@kit.ArkData';
import { pasteboard } from '@kit.BasicServicesKit';
import { HistorySnapshot, parseHistory } from '../model/History';

const STORE = 'binary_eye_history';
const KEY = 'snapshot';

export class HistoryStore {
  private data: preferences.Preferences;

  constructor(context: common.UIAbilityContext) {
    this.data = preferences.getPreferencesSync(context, { name: STORE });
  }

  read(): HistorySnapshot | undefined {
    const raw = this.data.getSync(KEY, '');
    return typeof raw === 'string' ? parseHistory(raw) : undefined;
  }

  async save(snapshot: HistorySnapshot): Promise<void> {
    const previous = this.data.getSync(KEY, '');
    // Store opt-in and contents together: turning history off replaces its payload with an empty list.
    this.data.putSync(KEY, JSON.stringify(snapshot));
    try {
      await this.data.flush();
    } catch (_) {
      this.data.putSync(KEY, previous);
      throw new Error('Could not flush the local history store');
    }
  }
}

export async function copyText(text: string): Promise<void> {
  // Plain text only, opt-in per tap. Do not read or clear the system clipboard.
  const data = pasteboard.createData(pasteboard.MIMETYPE_TEXT_PLAIN, text);
  const property = data.getProperty();
  property.shareOption = pasteboard.ShareOption.LOCALDEVICE;
  data.setProperty(property);
  await pasteboard.getSystemPasteboard().setData(data);
}
