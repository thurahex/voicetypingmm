# Local Voice Keyboard on Google Play

## Listing draft

- Name — Local Voice Keyboard
- Short description — Dictate Burmese offline, edit the transcript, and insert it into any text field.
- Full description — Use your voice to type Burmese in messages, notes, and other apps. Watch the transcript appear as you speak, then edit or undo changes before inserting it. Direct typing puts each recognized phrase into your active field. The Myanmar ASR engine is included and processes speech on your device.
- Initial release notes — Offline Burmese voice typing with an editable transcript preview, Direct typing, and a resizable composer.

## Upload preparation

1. Use the permanent application ID `org.localvoice.keyboard` for a new listing if it is available in your account. Turn on Play App Signing.
2. Build and sign the release AAB with your upload key using `./build.ps1 -PlayBundle -UploadKeystore <path> -UploadAlias <alias>`. Keep a backup of the key outside this project. Building with just `-PlayBundle` produces an unsigned AAB for verification.
3. Publish the bundled [privacy policy](app/src/main/assets/privacy.html) at a public HTTPS URL and add that URL to Play Console. The local policy is available in the app. Enter your support email and upload real device screenshots and listing graphics.
4. Complete the App content declarations and verify Data safety against the exact release. This version performs recognition on-device, uses microphone permission, includes no network permission or analytics, and passes dictated text to the app the user is typing in.
5. Start with the Internal testing track and test keyboard setup, navigation, and dictation on a phone. New personal developer accounts subject to Google's production gate also need a closed test with 12 testers opted in continuously for 14 days.

[Play App Signing](https://support.google.com/googleplay/android-developer/answer/9842756) · [App content requirements](https://support.google.com/googleplay/android-developer/answer/9859455) · [Personal-account testing requirements](https://support.google.com/googleplay/android-developer/answer/14151465)
