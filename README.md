# OpenTDS SMS Capture

> **Open source (MIT), not accepting contributions at this time.** Fork freely; see [CONTRIBUTING.md](CONTRIBUTING.md).

An Android app that turns a phone with a test SIM into an OpenTDS **capture handset**. It sends
every text the SIM receives to your own deployment of the
[OpenTDS Helper APIs](https://github.com/OpenTDS/opentds-helper-apis), where a test script can read
it with `sms/get`. That lets an automated test use the real one-time code from a real text.

You set these on the phone, so one build works on every handset:

* **Endpoint:** the deployment to send to.
* **Secret:** the device key that stops anyone else posting texts to it.
* **SIMs:** which SIMs to capture, and each one's service number. On a dual-SIM phone each text is
  filed under the number of the SIM it arrived on.

## Before you start

* A phone with **Android 10 or later**. For catching one-time codes, see [Android 17](#android-17) first.
* A SIM used only for testing. The app sends the full text of every message that arrives on it.
* A deployment of the Helper APIs with `sms/receive` on, and one of its device keys. The keys are in
  `sms-device-keys.txt`, beside `deploy.ps1`.
* [Android Studio](https://developer.android.com/studio), to build and install the app.

## Install

1. Clone this repository. In Android Studio choose **File > Open**, pick the folder, and wait for the
   Gradle sync to finish.
2. On the phone, turn on developer options (**Settings > About phone**, tap **Build number** seven
   times), then turn on **USB debugging**. Menu names vary a little by make.
3. Plug the phone in, choose it in Android Studio's device list, and press **Run**.

Or from a terminal, with the phone plugged in:

```powershell
.\gradlew.bat installDebug
```

If you install by opening an APK file on the phone, Android 15 and later may refuse the SMS
permission. Open the app's settings, tap **⋮**, choose **Allow restricted settings**, then grant it.

## Set up

1. Tap **Grant permissions** and allow both. SMS is to receive texts. Phone is to tell the SIMs apart
   and to suggest their numbers.
2. Enter the **endpoint**, e.g. `https://api.example.com`. The app adds `/v1/sms/receive`.
3. Paste the **secret**.
4. Switch on each SIM to capture and enter its own number, e.g. `+61400000000`. The app fills the
   number in if the SIM knows it; many prepaid SIMs don't, and some are wrong, so check it.
5. Tap **Save and check**. This tests the endpoint and the secret without storing anything.
6. If the app warns about unused apps, tap **Open app settings** and turn that option off. Otherwise
   Android can remove the permissions after a few months, and capture stops without a word.

Then send the phone a text and read it back:

```
https://api.example.com/v1/sms/get?number=0400000000
```

You can now close the app. It keeps working in the background and after a restart, once the phone has
been unlocked. Don't use **Force stop**: that stops capture until you open the app again.

## What it sends

```
POST https://api.example.com/v1/sms/receive?number=%2B61400000000
Content-Type: application/json; charset=utf-8
X-Device-Key: <the secret>

{"sender": "+61499999999", "time": 1735689600000, "body": "Your code is 123456"}
```

`time` is the time stamped on the text, in milliseconds since 1970 UTC. A long text sent in several
parts arrives as one `body`.

## Good to know

* **One try per text.** If the phone is offline or the service fails at that moment, the text is not
  sent again. **Recent activity** in the app shows what happened to each one.
* **It never guesses the number.** If a SIM is switched off here, is new, or can't be identified, its
  texts are not sent, and the activity list says so. Settings follow the SIM if you move it to the
  other slot.
* **RCS chats are not texts.** Turn RCS off in the phone's messages app, or some messages may arrive
  as chats, which this app can't see.
* **The secret** is encrypted with a key held in the phone's Android Keystore, is left out of backups,
  and is never shown again. It is sent only over HTTPS, and redirects are not followed.
* **Changing the secret:** add the new key to the deployment, deploy, enter it on each phone, then
  remove the old key and deploy again.
* **Privacy:** the activity list keeps the SIM, its number and the result. It never keeps the sender or
  the words of a text. The app has no analytics and contacts only your endpoint.

### Android 17

Android 17 holds back texts that contain one-time codes from most apps for **three hours**:

* **Ordinary code texts** are held back from apps that target Android 17 (API level 37) or higher. This
  app targets API 34 for that reason. Don't raise `targetSdk` past 36.
* **WebOTP texts**, whose last line looks like `@example.com #123456`, are held back whatever an app
  targets. This app can't avoid that, so keep a handset that must catch them on Android 16 or earlier.

See Google's notes for [apps targeting Android 17](https://developer.android.com/about/versions/17/behavior-changes-17)
and for [all apps](https://developer.android.com/about/versions/17/behavior-changes-all).

## Develop

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleDebug
```

GitHub Actions runs the same on every push to `main`. The app uses no third-party libraries.

| File in `app/src/main/java/…/smscapture` | What it does |
|---|---|
| `SmsReceiver.kt` | Receives each text and sends it on for the right SIM |
| `ReceiveClient.kt` | Calls `sms/receive`, and makes the check that stores nothing |
| `Sims.kt` | Lists the SIMs, and works out which one a text arrived on |
| `Input.kt` | Checks the endpoint, number and secret |
| `Settings.kt`, `SecretBox.kt` | Keep the settings; encrypt the secret |
| `MainActivity.kt` | The screen |

## Licence

[MIT](LICENSE). Copyright (c) 2026 Test Data Services Pty. Ltd. See [NOTICE](NOTICE).
