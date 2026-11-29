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

## Privacy
All processing happens on the phone. The app **does not request internet permission**, so SMS content cannot be sent anywhere. Messages from personal phone numbers are skipped; only messages from business sender IDs (like `VM-HDFCBK`) are considered.

## Install
1. Open the repository's **Actions** tab, select the latest **Android build** run and download the `DailyExpenses-debug-apk` artifact (a zip containing `app-debug.apk`).
2. Copy the APK to your phone and open it (allow "Install unknown apps" when asked).
3. Open the app and tap **Allow SMS access**.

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
- `ui/`: Jetpack Compose screens

## Publishing on Google Play
Google Play restricts the `READ_SMS` / `RECEIVE_SMS` permissions. An expense tracker has to submit the Permissions Declaration Form and qualify under Google's allowed uses for SMS-based money management. Sideloading the APK (above) has no such restriction.
