# Rig automation notes: which CA-flow steps need no person

For `tools/rig-ca-flow.sh`. Written from the code of the build under test and from the public sources named below. Nothing here was run on a phone. Only the rig drives the device.

## Step 3, install the CA (Settings)

Verified in the code (`proxy/CaInstall.kt`, `ui/CaExport.kt`, `ui/SetupScreen.kt`):
- The app writes `Download/YTFocus-CA-<8 hex>.pem` through MediaStore. The 8 hex are the start of the CA's SHA-256. Earlier copies named `YTFocus-CA*.pem` are removed first.
- From Android 11 (minSdk 30 is every device we run on) the app cannot install the CA itself. The user must pick the file in Settings.

Can be done without a person:
- Check the file exists: `adb shell ls /sdcard/Download/ | grep '^YTFocus-CA-.*\.pem$'`. Fail the step if there is none or more than one.
- Open Settings at Security: `adb shell am start -a android.settings.SECURITY_SETTINGS` (the script already does this).
- Read each screen with `adb shell uiautomator dump /sdcard/Download/v.xml` and `adb pull`, tap a node by its text with `input tap` at the centre of its bounds. The menu path is: Encryption and credentials, Install a certificate, CA certificate, the warning, the file picker. Android 14 and later has one more level (Security and privacy, More security settings), see `needsMoreSecuritySettings`.

Cannot be done without a person, or not verified:
- The "Install anyway" warning and the file picker are system screens. Labels differ by vendor and language, so node text must be read per device, not hard coded. Not verified on any device.
- Installing a CA asks for the screen lock (PIN, pattern or password). A script would have to hold that secret. Do not put it in a script, a log or a message. A rig that has a device with no lock screen cannot install at all (the app has to leave step 2 through "Not now" there).
- A rooted device could copy the PEM into the user CA store directly. That changes the CA store and is not the flow a user takes, so it does not test the wizard. Not used here, not verified.

## Step 5, accept the VPN dialog

Two ways, both from public sources, neither run here:
1. Pre-grant once per install: `adb shell appops set com.ytfocus.app ACTIVATE_VPN allow`. Source: https://github.com/holtdroid/holtdroid-tunnel (README, "pre-grant the VPN consent"). Not checked on every Android version. If `VpnService.prepare()` then returns null, the app starts the filter without the dialog, and the dialog path is not exercised. Do the dialog run at least once without it.
2. Tap the dialog: it belongs to `com.android.vpndialogs`, the OK button has resource id `android:id/button1` and text "OK". `uiautomator dump`, find that node, `input tap` its centre. Source: https://stackoverflow.com/questions/67980851/grant-android-vpn-permission-via-command-line-using-adb (an answer shows the node and the tap; the question itself says `pm grant` for the VPN permission does not work). Text may be translated; match the resource id first.

The app's own Start button can be tapped the same way, by the text of the `setup_start` string (check `res/values*/strings.xml` for the language of the device).

## Step 6, look at Chrome

- `am start ... -p com.android.chrome` and `screencap` are already in the script.
- To decide "interstitial or not" without a person, `uiautomator dump` may show the page text. Whether Chrome exposes the interstitial text to uiautomator was not checked. Keep the screenshot for a person to look at until it is.

## Result

Automatable by adb and uiautomator, by reading the code and the sources above: the file check, opening Settings, step 4, the Start tap, the VPN consent (appops or tap), the Chrome launch, the log and the verdict. Needs a person or a secret and is not verified: the CA install screens (lock screen), the padlock, Android 11 to 13, other vendors.
