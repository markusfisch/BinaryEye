import { common } from '@kit.AbilityKit';
import { BusinessError } from '@kit.BasicServicesKit';
import { image } from '@kit.ImageKit';
import { scanCore } from '@kit.ScanKit';
import { BarcodeFormat, FORMAT_CHOICES, isBarcodeInputValid } from '../model/BarcodeInput';
import { appendHistory, deleteHistoryEntry, emptyHistory, HistorySnapshot, ScanEntry, ScanOrigin } from '../model/History';
import { PreviewOwner } from '../model/PreviewOwner';
import { copyText, HistoryStore } from '../platform/LocalData';
import { cameraScan, choosePhoto, createPreview, scanFormatLabel, scanPhoto, toEntries } from '../platform/ScanService';

enum ToolkitSection {
  SCAN,
  CREATE,
  HISTORY
}

@Entry
@Component
struct Index {
  @State private section: ToolkitSection = ToolkitSection.SCAN;
  @State private pending: string = '';
  @State private status: string = '';
  @State private results: ScanEntry[] = [];
  @State private history: HistorySnapshot = emptyHistory();
  @State private historyUnavailable: boolean = false;
  @State private formatIndex: number = 0;
  @State private input: string = '';
  @State private preview: image.PixelMap | undefined = undefined;
  private previewOwner: PreviewOwner<image.PixelMap> = new PreviewOwner<image.PixelMap>(
    (pixel: image.PixelMap): Promise<void> => pixel.release());
  private store?: HistoryStore;
  private epoch: number = 0;

  aboutToAppear(): void {
    try {
      this.store = new HistoryStore(this.getContext());
      const saved = this.store.read();
      if (saved !== undefined) {
        this.history = saved;
        this.historyUnavailable = false;
        return;
      }
    } catch (_) {
      this.store = undefined;
    }
    this.history = emptyHistory();
    this.historyUnavailable = true;
  }

  aboutToDisappear(): void {
    // ArkUI is destroying this component: never write @State from this callback.
    this.epoch++;
    this.previewOwner.clear();
    this.store = undefined;
  }

  private getContext(): common.UIAbilityContext {
    return this.getUIContext().getHostContext() as common.UIAbilityContext;
  }

  private begin(label: string): void {
    this.status = '';
    this.pending = label;
  }

  private report(epoch: number, message: string): void {
    if (epoch === this.epoch) {
      this.status = message;
    }
  }

  private finish(epoch: number): void {
    if (epoch === this.epoch) {
      this.pending = '';
    }
  }

  private changeSection(section: ToolkitSection): void {
    if (!this.pending && section !== this.section) {
      this.status = '';
      this.section = section;
    }
  }

  private async showResults(epoch: number, entries: ScanEntry[]): Promise<void> {
    if (epoch !== this.epoch) {
      return;
    }
    this.results = entries;
    if (entries.length === 0) {
      this.status = 'No barcode found.';
      return;
    }
    if (!this.history.enabled || !this.store) {
      return;
    }
    const updated = appendHistory(this.history, entries);
    try {
      await this.store.save(updated);
      if (epoch === this.epoch) {
        this.history = updated;
        if (entries.some((entry: ScanEntry) => !updated.entries.some((saved: ScanEntry) => saved.id === entry.id))) {
          this.status = 'Some results did not fit in local history.';
        }
      }
    } catch (_) {
      this.report(epoch, 'Results are visible but could not be saved to history.');
    }
  }

  private async readCamera(): Promise<void> {
    if (this.pending) {
      return;
    }
    const epoch = this.epoch;
    this.begin('Waiting for the camera…');
    try {
      await this.showResults(epoch, toEntries(await cameraScan(this.getContext()), ScanOrigin.CAMERA));
    } catch (error) {
      const code = (error as BusinessError | undefined)?.code;
      this.report(epoch, code === scanCore.ScanErrorCode.SCAN_SERVICE_CANCELED ? 'Camera scan cancelled.' :
        'Camera scan is unavailable. Try scanning a photo instead.');
    } finally {
      this.finish(epoch);
    }
  }

  private async readPhoto(): Promise<void> {
    if (this.pending) {
      return;
    }
    const epoch = this.epoch;
    this.begin('Waiting for a photo…');
    let selected = false;
    try {
      const uri = await choosePhoto();
      if (epoch !== this.epoch) {
        return;
      }
      if (!uri) {
        this.status = 'No photo selected.';
        return;
      }
      selected = true;
      this.pending = 'Reading photo…';
      await this.showResults(epoch, toEntries(await scanPhoto(uri), ScanOrigin.PHOTO));
    } catch (_) {
      this.report(epoch, selected ? 'Could not read a barcode from this photo.' : 'Could not open the photo picker.');
    } finally {
      this.finish(epoch);
    }
  }

  private clearPreview(): void {
    this.preview = undefined;
    this.previewOwner.clear();
  }

  private async makePreview(): Promise<void> {
    if (this.pending) {
      return;
    }
    this.clearPreview();
    const choice = FORMAT_CHOICES[this.formatIndex];
    if (!isBarcodeInputValid(choice.format, this.input)) {
      this.status = `Invalid ${choice.label} input. ${choice.hint}.`;
      return;
    }
    const format = choice.format;
    const text = this.input;
    const epoch = this.epoch;
    this.begin('Generating barcode…');
    try {
      const pixel = await createPreview(format, text);
      const isCurrent = epoch === this.epoch && text === this.input && format === FORMAT_CHOICES[this.formatIndex].format;
      if (this.previewOwner.accept(pixel, isCurrent)) {
        this.preview = pixel;
        this.status = 'Barcode ready.';
      }
    } catch (_) {
      this.report(epoch, 'Scan Kit could not generate this barcode. Try shorter text or a different format.');
    } finally {
      this.finish(epoch);
    }
  }

  private async copyResult(entry: ScanEntry): Promise<void> {
    if (this.pending) {
      return;
    }
    const epoch = this.epoch;
    this.begin('Copying…');
    try {
      await copyText(entry.text);
      this.report(epoch, 'Copied as plain text to this device’s clipboard.');
    } catch (_) {
      this.report(epoch, 'Could not write to the clipboard.');
    } finally {
      this.finish(epoch);
    }
  }

  private async updateHistory(next: HistorySnapshot, success: string, removeDisplayed: boolean,
    deleteId?: string, confirmation?: string): Promise<void> {
    if (this.pending) {
      return;
    }
    const epoch = this.epoch;
    this.begin('Updating local history…');
    try {
      if (confirmation !== undefined) {
        const response = await this.getUIContext().getPromptAction().showDialog({
          title: 'Delete saved scans?', message: confirmation,
          buttons: [{ text: 'Cancel', color: '#176849' }, { text: 'Delete', color: '#B71C1C' }]
        }).catch(() => undefined);
        if (epoch !== this.epoch || response?.index !== 1) {
          return;
        }
      }
      const store = this.store ?? new HistoryStore(this.getContext());
      await store.save(next);
      if (epoch === this.epoch) {
        this.store = store;
        this.history = next;
        this.historyUnavailable = false;
        if (removeDisplayed) {
          this.results = [];
        } else if (deleteId !== undefined) {
          this.results = this.results.filter((entry: ScanEntry) => entry.id !== deleteId);
        }
        this.status = success;
      }
    } catch (_) {
      this.report(epoch, 'History could not be updated. Previous data may still be stored.');
    } finally {
      this.finish(epoch);
    }
  }

  @Builder
  private SectionButton(label: string, section: ToolkitSection) {
    Button(label)
      .type(ButtonType.Capsule)
      .height(44)
      .layoutWeight(1)
      .backgroundColor(this.section === section ? $r('app.color.accent') : $r('app.color.quiet_bg'))
      .fontColor(this.section === section ? $r('app.color.on_accent') : $r('app.color.ink'))
      .accessibilitySelected(this.section === section)
      .enabled(!this.pending)
      .onClick(() => this.changeSection(section))
  }

  @Builder
  private CardTitle(title: string, description: string) {
    Text(title).fontWeight(FontWeight.Bold).fontSize(23).fontColor($r('app.color.ink'))
    Text(description).fontSize(15).fontColor($r('app.color.muted'))
  }

  @Builder
  private ScanSection() {
    Column({ space: 12 }) {
      this.CardTitle('Read a barcode', 'Use the camera or choose a photo. Results are shown as text, never opened automatically.')
      Button('Scan with camera').width('100%').height(48).enabled(!this.pending)
        .backgroundColor($r('app.color.accent')).fontColor($r('app.color.on_accent'))
        .onClick(() => { this.readCamera(); })
      Button('Choose a photo').width('100%').height(48).enabled(!this.pending)
        .backgroundColor($r('app.color.quiet_bg')).fontColor($r('app.color.ink'))
        .onClick(() => { this.readPhoto(); })
    }
    .alignItems(HorizontalAlign.Start).width('100%').padding(18).borderRadius(20).backgroundColor($r('app.color.card_bg'))

    if (this.results.length > 0) {
      Row() {
        Text(`Results (${this.results.length})`).fontSize(18).fontWeight(FontWeight.Bold).fontColor($r('app.color.ink'))
          .layoutWeight(1)
        Button('Clear view').enabled(!this.pending).height(44)
          .backgroundColor($r('app.color.quiet_bg')).fontColor($r('app.color.ink'))
          .onClick(() => { this.results = []; this.status = ''; })
      }.width('100%')
      ForEach(this.results, (entry: ScanEntry) => {
        Column({ space: 10 }) {
          Text(`${scanFormatLabel(entry.format)} · ${entry.origin === ScanOrigin.CAMERA ? 'Camera' : 'Photo'}`)
            .fontSize(14).fontWeight(FontWeight.Medium).fontColor($r('app.color.muted'))
          Text(entry.text).fontSize(16).fontColor($r('app.color.ink')).wordBreak(WordBreak.BREAK_ALL)
            .enableDataDetector(false).copyOption(CopyOptions.None)
          Button('Copy text').height(44).enabled(!this.pending)
            .backgroundColor($r('app.color.quiet_bg')).fontColor($r('app.color.ink'))
            .onClick(() => { this.copyResult(entry); })
        }
        .alignItems(HorizontalAlign.Start).width('100%').padding(16).borderRadius(16)
        .backgroundColor($r('app.color.card_bg'))
      }, (entry: ScanEntry) => entry.id)
    }
  }

  @Builder
  private CreateSection() {
    Column({ space: 12 }) {
      this.CardTitle('Create a barcode', 'Enter text or digits and choose a format. Previews are not saved to history.')
      Text('Format').fontColor($r('app.color.ink')).fontWeight(FontWeight.Medium)
      Select(FORMAT_CHOICES.map((choice): SelectOption => ({ value: choice.label })))
        .selected(this.formatIndex).value(FORMAT_CHOICES[this.formatIndex].label)
        .enabled(!this.pending).accessibilityText('Barcode format')
        .onSelect((index: number) => {
          if (!this.pending && index >= 0 && index < FORMAT_CHOICES.length) {
            this.formatIndex = index;
            this.status = '';
            this.clearPreview();
          }
        })
      Text(FORMAT_CHOICES[this.formatIndex].hint).fontSize(14).fontColor($r('app.color.muted'))
      TextArea({ text: this.input, placeholder: 'Barcode content' })
        .width('100%').height(104).fontSize(16).maxLength(1024).enabled(!this.pending).enableAutoFill(false)
        .accessibilityText('Barcode content').backgroundColor($r('app.color.page_bg')).fontColor($r('app.color.ink'))
        .onChange((text: string) => {
          if (text !== this.input) {
            this.input = text;
            this.status = '';
            this.clearPreview();
          }
        })
      Button('Generate preview').height(48).width('100%').enabled(!this.pending)
        .backgroundColor($r('app.color.accent')).fontColor($r('app.color.on_accent'))
        .onClick(() => { this.makePreview(); })
      if (this.input.length > 0) {
        Button('Clear input and preview').height(44).enabled(!this.pending)
          .backgroundColor($r('app.color.quiet_bg')).fontColor($r('app.color.ink'))
          .onClick(() => { this.input = ''; this.status = ''; this.clearPreview(); })
      }
      if (this.preview !== undefined) {
        Column() {
          Image(this.preview).width('100%').aspectRatio(FORMAT_CHOICES[this.formatIndex].format === BarcodeFormat.QR ? 1 : 2)
            .objectFit(ImageFit.Contain).interpolation(ImageInterpolation.None)
            .accessibilityText('Generated barcode preview')
        }.width('100%').padding(16).borderRadius(12).backgroundColor(Color.White)
      }
    }
    .alignItems(HorizontalAlign.Start).width('100%').padding(18).borderRadius(20).backgroundColor($r('app.color.card_bg'))
  }

  @Builder
  private HistorySection() {
    Column({ space: 12 }) {
      this.CardTitle('Local history', 'History is off by default. When enabled, barcode text is saved as plain data in app-private storage. Leave it off for sensitive codes.')
      if (this.historyUnavailable) {
        Text('Saved history could not be read. No new scans will be stored until it is reset.')
          .fontColor($r('app.color.muted'))
        Button('Reset saved history').height(44).enabled(!this.pending)
          .onClick(() => {
            this.updateHistory(emptyHistory(), 'History reset and turned off.', true, undefined,
              'This removes unreadable saved data and turns history off.');
          })
      } else if (!this.history.enabled) {
        Button('Enable local history').height(44).enabled(!this.pending)
          .backgroundColor($r('app.color.accent')).fontColor($r('app.color.on_accent'))
          .onClick(() => { this.updateHistory(emptyHistory(true), 'History is on for new scans only.', false); })
      } else {
        Button('Disable and delete history').height(44).enabled(!this.pending)
          .backgroundColor($r('app.color.quiet_bg')).fontColor($r('app.color.ink'))
          .onClick(() => {
            this.updateHistory(emptyHistory(), 'History is off and saved scans were deleted.', true, undefined,
              this.history.entries.length > 0 ? 'This deletes all saved scans and turns history off.' : undefined);
          })
        if (this.history.entries.length > 0) {
          Button('Delete all saved scans').height(44).enabled(!this.pending)
            .backgroundColor($r('app.color.quiet_bg')).fontColor($r('app.color.ink'))
            .onClick(() => {
              this.updateHistory(emptyHistory(true), 'Saved scans deleted. History is still on.', true, undefined,
                'This deletes all saved scans. New scans will still be saved.');
            })
        } else {
          Text('No saved scans yet.').fontColor($r('app.color.muted'))
        }
      }
    }
    .alignItems(HorizontalAlign.Start).width('100%').padding(18).borderRadius(20).backgroundColor($r('app.color.card_bg'))

    if (this.history.enabled) {
      ForEach(this.history.entries, (entry: ScanEntry) => {
        Column({ space: 10 }) {
          Text(`${scanFormatLabel(entry.format)} · ${new Date(entry.timestamp).toLocaleString()}`)
            .fontSize(14).fontColor($r('app.color.muted'))
          Text(entry.text).fontSize(16).fontColor($r('app.color.ink')).wordBreak(WordBreak.BREAK_ALL)
            .enableDataDetector(false).copyOption(CopyOptions.None)
            .maxLines(2).textOverflow({ overflow: TextOverflow.Ellipsis })
          Row({ space: 8 }) {
            Button('View full text').height(44).enabled(!this.pending)
              .backgroundColor($r('app.color.quiet_bg')).fontColor($r('app.color.ink'))
              .onClick(() => { this.results = [entry]; this.changeSection(ToolkitSection.SCAN); })
            Button('Delete').height(44).enabled(!this.pending)
              .backgroundColor($r('app.color.quiet_bg')).fontColor($r('app.color.ink'))
              .onClick(() => {
                this.updateHistory(deleteHistoryEntry(this.history, entry.id), 'Saved scan deleted.', false, entry.id);
              })
          }
        }
        .alignItems(HorizontalAlign.Start).width('100%').padding(16).borderRadius(16)
        .backgroundColor($r('app.color.card_bg'))
      }, (entry: ScanEntry) => entry.id)
    }
  }

  build() {
    Column() {
      Scroll() {
        Column({ space: 14 }) {
          Text('BINARY EYE  /  UNOFFICIAL PORT').fontSize(13).fontWeight(FontWeight.Bold)
            .letterSpacing(1.2).fontColor($r('app.color.accent'))
          Text('Barcode toolkit').fontSize(34).fontWeight(FontWeight.Bold).fontColor($r('app.color.ink'))
          Row({ space: 8 }) {
            this.SectionButton('Scan', ToolkitSection.SCAN)
            this.SectionButton('Create', ToolkitSection.CREATE)
            this.SectionButton('History', ToolkitSection.HISTORY)
          }.width('100%')

          if (this.pending || this.status) {
            Text(this.pending || this.status).width('100%').padding(12).fontSize(14).borderRadius(12)
              .backgroundColor($r('app.color.quiet_bg')).fontColor($r('app.color.ink'))
          }

          if (this.section === ToolkitSection.SCAN) {
            this.ScanSection()
          } else if (this.section === ToolkitSection.CREATE) {
            this.CreateSection()
          } else {
            this.HistorySection()
          }
          Text('Based on Binary Eye by Markus Fisch · MIT').fontSize(12).fontColor($r('app.color.muted'))
        }
        .alignItems(HorizontalAlign.Start).width('100%').constraintSize({ maxWidth: 680 }).padding(20)
      }.width('100%').height('100%').align(Alignment.Top).scrollBar(BarState.Auto)
    }.width('100%').height('100%').backgroundColor($r('app.color.page_bg'))
  }
}
