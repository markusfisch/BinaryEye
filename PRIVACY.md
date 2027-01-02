# Privacy Policy

Binary Eye does not collect any personal information.

Android can include your scan history in backups and device transfers
according to your system backup settings.

This also includes certificates you add to check digital seals. Private
keys never leave your device unless you export them to a file yourself.

If you have any questions or suggestions about my Privacy Policy, do not
hesitate to contact me.

## Permissions

### [ACCESS_FINE_LOCATION][ACCESS_FINE_LOCATION]

Required to add a WiFi network from a barcode (usually a QR Code).

Before Android Q, this feature requires using
[WifiManager.getConfiguredNetworks][getConfiguredNetworks]
which requires `ACCESS_FINE_LOCATION`.

On Android Q and better, this permission is not requested nor required.

### [BLUETOOTH][BLUETOOTH], [BLUETOOTH_ADMIN][BLUETOOTH_ADMIN] and [BLUETOOTH_CONNECT][BLUETOOTH_CONNECT]

Required to optionally forward scans to a Bluetooth device.

[BLUETOOTH][BLUETOOTH] and [BLUETOOTH_ADMIN][BLUETOOTH_ADMIN] are required
before Android S. [BLUETOOTH_CONNECT][BLUETOOTH_CONNECT] from Android S on.

### [CAMERA][CAMERA]

Required to read a barcode from the camera image.

### [INTERNET][INTERNET]

Required to send a scanned code to a custom URL you can specify in settings.
If you choose a request type with a camera image, the camera frame used to
read the code is also sent to that URL.

Also required to download the list of certificates that is used to check
digital seals. The list comes from the German Federal Office for
Information Security (www.bsi.bund.de). It is only downloaded if you open
a digital seal that can't be checked without the list (or with a list that
wasn't updated for a month), or if you start the download in the settings.
Nothing about the seal is sent.

### [VIBRATE][VIBRATE]

Required to vibrate on detection.

### [WRITE_EXTERNAL_STORAGE][WRITE_EXTERNAL_STORAGE]

Required to save generated barcodes as files before Android Q.

### [CHANGE_WIFI_STATE][CHANGE_WIFI_STATE]

Required to add a WiFi network from a barcode (usually a QR Code).

On Android Q and better, this feature requires using
[WifiManager.addNetworkSuggestions][addNetworkSuggestions]
which requires `CHANGE_WIFI_STATE`.

### [ACCESS_WIFI_STATE][ACCESS_FINE_LOCATION]

Required to add a WiFi network from a barcode (usually a QR Code).

Before Android Q, this feature requires using
[WifiManager.getConfiguredNetworks][getConfiguredNetworks]
which requires `ACCESS_WIFI_STATE`.

From Android R, `ACCESS_WIFI_STATE` is required for
[WifiManager.getNetworkSuggestions][getNetworkSuggestions]
which is used to remove individual network suggestions.

[ACCESS_FINE_LOCATION]: https://developer.android.com/reference/android/Manifest.permission#ACCESS_FINE_LOCATION
[BLUETOOTH]: https://developer.android.com/reference/android/Manifest.permission#BLUETOOTH
[BLUETOOTH_ADMIN]: https://developer.android.com/reference/android/Manifest.permission#BLUETOOTH_ADMIN
[BLUETOOTH_CONNECT]: https://developer.android.com/reference/android/Manifest.permission#BLUETOOTH_CONNECT
[CAMERA]: https://developer.android.com/reference/android/Manifest.permission#CAMERA
[INTERNET]: https://developer.android.com/reference/android/Manifest.permission#INTERNET
[VIBRATE]: https://developer.android.com/reference/android/Manifest.permission#VIBRATE
[WRITE_EXTERNAL_STORAGE]: https://developer.android.com/reference/android/Manifest.permission#WRITE_EXTERNAL_STORAGE
[CHANGE_WIFI_STATE]: https://developer.android.com/reference/android/Manifest.permission#CHANGE_WIFI_STATE
[ACCESS_WIFI_STATE]: https://developer.android.com/reference/android/Manifest.permission#ACCESS_FINE_LOCATION
[getConfiguredNetworks]: https://developer.android.com/reference/android/net/wifi/WifiManager#getConfiguredNetworks()
[addNetworkSuggestions]: https://developer.android.com/reference/android/net/wifi/WifiManager#addNetworkSuggestions(java.util.List%3Candroid.net.wifi.WifiNetworkSuggestion%3E)
[getNetworkSuggestions]: https://developer.android.com/reference/android/net/wifi/WifiManager#getNetworkSuggestions()
