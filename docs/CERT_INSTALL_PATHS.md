# CA install paths by Android version

Read from the code (CaInstall.kt, CaExport.kt, CaInstallPrep.kt, Certs.kt, SetupScreen.kt, CertScreen.kt, HomeScreen.kt). Not run on a device. minSdk is 30, so Android 7 to 10 (API 24 to 29) cannot install the app; the table covers API 30 to 34 and later.

## Where the file goes and how the user installs it

| API | Android | File | Install path | Entry label on screen |
|---|---|---|---|---|
| 30 to 32 | 11 to 12 | Downloads/YTFocus-CA-<hash>.pem, written through MediaStore.Downloads (no storage permission, no FileProvider) | Opens ACTION_SECURITY_SETTINGS; user picks Encryption & credentials, Install a certificate, CA certificate, then the file | Security |
| 33 and later | 13 and later | Same | Same intent; one level deeper (More security settings, then Encryption & credentials) | Security (13) / Security & privacy (14 and later) |

- KeyChain.createInstallIntent() cannot install a CA from API 30 (AOSP CertInstaller redirects the caller to Settings), so the pre-30 branch was removed; the button always exports the PEM and opens Settings.
- The app opens the deepest Settings page the device answers: `com.android.settings.security.SECURITY_ADVANCED_SETTINGS`, then `com.android.settings.MORE_SECURITY_PRIVACY_SETTINGS` (AOSP 13-16 export both; one tap saved), then the public `android.settings.SECURITY_SETTINGS` (`CaInstall.certSettingsAction`, resolved through the PackageManager, never assumed).
- On 13+ the app opens the nested page itself when the build exports it, so the in-app step 1 is "Encryption & credentials"; the "More security settings" step (`setup_cert_steps_14`) appears only after a fallback to the plain Security page.
- ACTION_MANAGE_CA_CERTIFICATES is not used. The app never opens the installer itself; Settings does.
- The file name carries the first 4 bytes of the CA fingerprint, so an older CA's copy never looks current. Older copies are deleted first; a copy owned by another install is refused by MediaStore and the delete failure is ignored.

## Events

| Event | Result in code | Where |
|---|---|---|
| Export fails (insert refused, no stream, short write) | The half-made entry is deleted, the screen shows one line (`cert_export_failed`), Settings still opens | `writeExport`, `openCertInstall`, CertScreen |
| `startActivity` of Settings throws | Caught by the click handler, `certFailed` line shown | SetupScreen click handler |
| User picks a different file or a different name | Only the certificate bytes count. The store scan compares encoded bytes, never the name | `CaInstall.scanStore` |
| User picks an older YTFocus-CA file | Its bytes do not match the current CA: Home and the wizard keep saying "not installed" | `scanStore`, FIRST_RUN_STATES.md |
| User cancels in Settings or in the file picker | Nothing changes; on return ON_RESUME re-scans and the screen still says "not installed" | `resumeTick` in CertScreen, SetupScreen |
| User installs, then returns | ON_RESUME re-scan finds the bytes; the "install again" notice is cleared | `isCaInstalledOrNull` |
| Store cannot be read (alias error, no alias) | Home keeps what it knew (verdict null). CertScreen calls `isCaInstalled`, which maps null to false, so it shows "not installed" for that moment | `CaInstall.verdict`, CertScreen line using `isCaInstalled` |
| CA passes notAfter while the service runs | `caMaterial` re-reads when the cached CA is past its end: a new CA is made, `reopenSetup` and the "install again" notice fire; filtering needs the new CA to be installed. `forgeLeaf` refuses an expired CA | Certs.kt `caMaterial`, `forgeLeaf` |
| CA near its end | `caDaysLeft` drives the attention row and "expired" wording (`caExpired`) | HomeAttention.kt |
| User removes the CA while the VPN runs | No callback exists for a store change. Browsers start rejecting leaves; the app notices on the next Home or Certificate screen resume, or through the broken-load counter after 3 loads per host (RISKS.md row 4) | RISKS.md |
| Clock set back, device restored without the CA, uninstall and reinstall | See FIRST_RUN_STATES.md | FIRST_RUN_STATES.md |

## Result

No path leaves the user on a CA file that looks current but is not, and no path installs a CA without the user choosing it in Settings. Two small points, neither a hole: the CertScreen "not installed" line on an unreadable store (the install button is still the right next step), and the dead pre-30 branch.
