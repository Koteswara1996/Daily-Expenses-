# Daily Expenses (Android)

A native Android app that tracks your money automatically by reading the financial SMS on your phone:

| Message type | Examples | What the app does |
|---|---|---|
| **Debits / spends** | UPI "Sent Rs.120 to SWIGGY", card "spent at MYNTRA", ATM withdrawal | Records it as spending, picks the merchant and a category |
| **Credits / income** | Salary credit, UPI received, refunds, cashback, interest | Records it as income |
| **Bill payments** | Electricity, mobile recharge, EMI, insurance, credit-card bill paid | Records it under Bills → Paid |
| **Bill reminders** | Card statements ("Total Amt Due… payable by"), biller due notices, "will be debited" autopay alerts | Lists it under Bills → Due with the due date; marks it paid automatically when the matching payment SMS arrives |
| **Balance messages** | "Avl Bal Rs…", balance enquiry replies | Shows the latest balance for each account/card |

## Features
- **Reads past SMS** on first launch, and **captures new ones as they arrive** (even when the app is closed), with a notification for each.
- **Home**: monthly received / spent / bills paid / net, account balances, upcoming bills, spending by category, recent activity.
- **Transactions**: search plus filters (Spent, Received, Bills, Balance SMS) by month or all time.
- **Bills**: due and upcoming bills with overdue badges and **Mark paid**, plus bill payment history.
- **Accounts**: every bank account and card seen in SMS, with its latest reported balance and this month's in/out.
- Tap any entry to see the **original SMS**, change its category, or remove it if it isn't a real transaction (it won't be re-imported).
- Supports formats from SBI, HDFC, ICICI, Axis, Kotak, PNB, Bank of Baroda, Canara, Union, IDFC, IndusInd, Yes, Federal and other banks, plus UPI apps and billers. OTPs, promotions, failed transactions and UPI collect requests are ignored.

- **Over-the-air updates**: the app checks for new versions on launch and daily, notifies you, then downloads, verifies and installs the update in-app. Your data is kept.

## Privacy
SMS and financial data are processed and stored **only on the phone** and are never uploaded. The app uses the internet for one thing only: checking GitHub Releases for app updates and downloading them. Messages from personal phone numbers are skipped; only business sender IDs (like `VM-HDFCBK`) are considered.

## Install
1. Open the repository's **Releases** page and download `DailyExpenses-x.y.z.apk` from the latest release.
2. Open the APK on your phone (allow "Install unknown apps" when asked).
3. Open the app and tap **Allow SMS access**.

After that, updates arrive over the air. You can also tap **⋮ → Check for updates**.

> Debug APKs from the **Android build** workflow are for testing only. They are signed with a throwaway key, so they cannot receive over-the-air updates.

## Publishing updates (OTA)
### One-time setup: release signing key
Android only installs an update if it is signed with the **same key** as the installed app, so create one key and keep it forever. Losing it means users must uninstall and reinstall.

1. Create the key on your computer (requires a JDK):
   ```
   keytool -genkeypair -v -keystore release.jks -alias dailyexpenses -keyalg RSA -keysize 2048 -validity 10000
   ```
2. Encode it: `base64 -w0 release.jks > release.jks.b64` (on macOS: `base64 -i release.jks -o release.jks.b64`).
3. In GitHub go to **Settings → Secrets and variables → Actions** and add these repository secrets:
   | Secret | Value |
   |---|---|
   | `SIGNING_KEYSTORE_BASE64` | contents of `release.jks.b64` |
   | `SIGNING_STORE_PASSWORD` | the keystore password |
   | `SIGNING_KEY_ALIAS` | `dailyexpenses` |
   | `SIGNING_KEY_PASSWORD` | the key password |
4. Back up `release.jks` and its passwords somewhere safe. Never commit the key file.

### Releasing a new version
Easiest (works from a phone): **Actions → Release → Run workflow**, enter the version (e.g. `1.1.0`) and the "What's new" notes, then tap **Run workflow**.

Or push a tag:
```
git tag -a v1.1.0 -m "Better SBI message support; faster import"
git push origin v1.1.0
```
The **Release** workflow tests the app, builds a signed APK (version name `1.1.0`, version code `10100`), and publishes a GitHub Release containing the APK and `update.json`. The tag message becomes the "What's new" text. Installed apps pick the update up from `releases/latest/download/update.json`. Version numbers must always increase.

### Releasing without GitHub Actions
If Actions isn't available, build the release on any computer with the Android SDK:
```
export SIGNING_KEYSTORE_PATH=/path/to/release.jks SIGNING_KEY_ALIAS=dailyexpenses
export SIGNING_STORE_PASSWORD=... SIGNING_KEY_PASSWORD=...
scripts/build-release.sh 1.1.0 "What's new in this version"
```
Then on GitHub open **Releases → Draft a new release**, type the tag `v1.1.0` (it must match the version), choose this branch as the target, and attach both files from `dist/`: `DailyExpenses-1.1.0.apk` and `update.json`. Click **Publish release**. The file names must stay exactly as built, because `update.json` points to the APK by name.

## Build locally
Requires Android Studio (or JDK 17 plus the Android SDK).
```
./gradlew assembleDebug          # APK at app/build/outputs/apk/debug/
./gradlew testDebugUnitTest      # SMS parser tests
```

## Project layout
- `app/src/main/java/com/dailyexpenses/app/sms/SmsParser.kt`: rules that turn an SMS into a transaction (pure Kotlin, unit tested)
- `sms/SmsReceiver.kt`: live capture of incoming SMS; `sms/Notifier.kt`: notifications
- `data/`: Room database and the inbox importer (`Repository.kt`)
- `update/`: OTA update check, download/verify/install and the daily background check
- `ui/`: Jetpack Compose screens
- `.github/workflows/android.yml`: test and debug build on every push; `release.yml`: signed release and OTA publishing on version tags

## Google Play
Google Play restricts the `READ_SMS` / `RECEIVE_SMS` permissions; an expense tracker must submit the Permissions Declaration Form. Play also doesn't allow apps to update themselves, so a Play Store version would have to drop the built-in updater and update through Play instead. Installing from GitHub Releases has neither restriction.
