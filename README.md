# Car Browser (side project)

A small WebView browser for Android Auto **parked** use: full-screen video, history,
and steering-wheel media buttons (play/pause, next = +30 s, previous = -10 s).

## Get the APK
**A. Android Studio:** File > Open this folder > Build > Build APK(s).
APK: app/build/outputs/apk/debug/app-debug.apk

**B. No install (GitHub):** push this folder to a new GitHub repo > Actions tab >
"Build APK" > download the `car-browser-debug-apk` artifact.

## Set up the phone
1. Phone must run Android 15+ (parked apps on Android Auto need it).
2. Install the APK.
3. Android Auto settings > tap "Version" 10 times > developer settings > enable "Unknown sources".
4. Connect to the car. Park. Open the Android Auto app launcher and look for "Car Browser".

Try it first on the Desktop Head Unit (DHU) from Android Studio's SDK Tools before the car.

## Honest limitations
- Android Auto does not officially support browser or video apps. This app declares itself a
  "game" (see AndroidManifest.xml) so the launcher lists it. Unsupported workaround: personal
  sideloading only, not Play Store, and it may break with Android Auto updates.
- Parked only. Android Auto stops parked apps when the car moves; the app also pauses
  playback in onPause(). Nothing here tries to bypass that.
- DRM video (Netflix etc.) may play black. Typing on the car screen may be limited,
  so use the Home page quick links (edit QUICK_LINKS in MainActivity.kt) and History.
- Not compiled or tested yet: expect to fix small things.
