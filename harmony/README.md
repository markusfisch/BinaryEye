# Binary Eye for HarmonyOS (unofficial)

A standalone native ArkTS/ArkUI port for HarmonyOS NEXT phones and tablets. It is based on the feature set of [Binary Eye](https://github.com/markusfisch/BinaryEye) by Markus Fisch; it does not use Android or ZXing-C++ code and does not change the Android build. This is not an official Markus Fisch release. See the repository's [MIT license](../LICENSE).

## What it does

- **Scan:** Use the system Scan Kit camera UI, or choose a single photo and view the codes Scan Kit recognizes in it. Results are plain text. The app never opens, executes, or forwards scan content. Use **Copy text** to explicitly put the complete result on the local device clipboard; **Clear view** only clears the current screen.
- **Create:** Preview a QR Code, Code 128, Code 39, EAN-8, EAN-13, or UPC-A. The input hints show the accepted nonblank content and lengths; for EAN/UPC, enter the digits *without* the final check digit. EAN-13 must not start with `0` due to the SDK requirement. Use **Clear input and preview** to discard the current draft. This port does not export barcode image files.
- **History:** Off by default. Opting in stores only future scan results, not photos, camera frames, clipboard data, or generated barcodes. **Delete** removes one item; **Delete all saved scans** retains the opt-in setting; **Disable and delete history** removes saved scans and stops further writes. Storage is bounded to 25 scans and a small byte budget, so fewer may fit. An oversized result can still be read and copied without saving it.

The default [Scan Kit camera UI](https://developer.huawei.com/consumer/cn/doc/harmonyos-references/scan-scanbarcode-api) handles system camera authorization. The separate [photo picker and decoder](https://developer.huawei.com/consumer/cn/doc/harmonyos-references/scan-imagedecode) receive only the photo the user selects, with no broad media permission. The app declares no internet permission, cloud sync, or backup extension. Opt-in history is app-private Preferences data, not encrypted by this app. Deleting it removes the app's retained records, not copies already pasted into other apps or captured by other means. Turn it off before scanning sensitive content.

History controls only what the app saves to Preferences. Moving the app to the background does not necessarily close the page or hide its contents from the system's recent-apps thumbnail. For sensitive data, leave history off and clear the result view and any generated draft before switching away. This app does not block system screenshots.

Scan formats and generation limits depend on [Huawei Scan Kit](https://developer.huawei.com/consumer/cn/doc/harmonyos-references/scan-generatebarcode), not ZXing. No parity is claimed for Android history, continuous scanning, deep links, network/Bluetooth forwarding, or format support. Generic OpenHarmony distributions without Huawei Scan Kit are not supported.

## Build

Open this `harmony/` directory as its own project in DevEco Studio or use the DevEco Command Line Tools with HarmonyOS SDK `6.1.1(24)` and JDK 17. In PowerShell from this directory:

```powershell
$env:DEVECO_SDK_HOME = 'C:\path\to\command-line-tools'
$env:JAVA_HOME = 'C:\path\to\jdk-17'
$env:PATH = "$env:DEVECO_SDK_HOME\bin;$env:JAVA_HOME\bin;$env:PATH"
& "$env:DEVECO_SDK_HOME\bin\hvigorw.bat" assembleHap --mode module -p product=default -p 'module=entry@default' -p buildMode=debug --no-daemon
```

The unsigned output is `entry/build/default/outputs/default/entry-default-unsigned.hap`. No signing material is included. For device testing, configure local test signing and install on a compatible HarmonyOS NEXT device. The placeholder bundle ID `org.example.binaryeye.harmony` is nonofficial.

## Test

With Node.js 22.7+ (Node 24 recommended), run `node --experimental-transform-types --test tests/core.test.mjs` from this directory. This exercises SDK-free input validation, history and preview ownership code, and checks the app's permission/entry manifest. It does not execute ArkUI or Scan Kit.

Device checklist (not run as part of this port):

1. Fresh install: open **History** and confirm it is off. Scan a QR containing `https://example.invalid/test` with the camera. Verify the QR format, full text, and that no browser opens and the clipboard does not change until **Copy text**. Paste elsewhere on the device. Cancel a second scan and close/reopen the camera; verify no history was written.
2. Choose a local photo containing a QR or linear barcode. Try an image containing several codes, an image with no code, and a picker cancellation. Check error/empty feedback and verify that only the explicitly selected photo is used. Also test with system camera access unavailable and confirm the app still offers photo scanning.
3. Create and scan back previews with another reader: Unicode QR (`Binary Eye 测试`), Code 128 (`Bin-123`), Code 39 (`BE-39`), EAN-8 (`5512345` → `55123457`), EAN-13 (`400638133393` → `4006381333931`), UPC-A (`03600029145` → `036000291452`). Try wrong-length numbers and lowercase Code 39. Change content/format after generation and confirm the old preview disappears; **Clear input and preview** should discard both. Repeat creation, switching sections and relaunching to check for stale renders or resource exceptions.
4. Enable history, scan two results, then close and reopen the app. View the full text of a saved result, delete one, and relaunch again. Test **Delete all saved scans** (history remains on), then scan once more, disable history, relaunch, re-enable, and confirm deleted scans do not return. Verify cancellations and generated previews do not appear in history.
5. Check narrow phone and tablet layouts, light/dark system themes, and enlarged system text for readable labels and usable controls.
6. With history off and dummy content visible, try switching via recent apps and returning. Verify the page still handles camera and photo-picker results. Close/reopen the page during generation and check that a late result never replaces the new page's preview.
