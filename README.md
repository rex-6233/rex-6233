# $$ all in us

個人用 Android App，記錄返工、事件、每月人工，同埋用通知自動記帳。

## 功能

- 預先排更、改日子／時間、每更時薪、飯鐘錢
- 事件、生日每年重複同提醒
- 糧單、預期人工、強積金自動計算
- 戶口餘額、信用卡欠款／可用額／分期
- 讀取 PayMe、HSBC、SC Mobile、恒生、Mox、Samsung Wallet、八達通通知
- 本機資料、CSV 匯出、完整備份、指紋／屏幕鎖

## 安裝到 Samsung S24 Ultra

1. 用 Android Studio 或下面指令建立 APK：

```bash
./gradlew assembleDebug
```

2. 將 `app/build/outputs/apk/debug/app-debug.apk` 傳到電話安裝。
3. 如果系統顯示受限制設定：打開 App 資料 → 右上角選單 → 允許受限制設定。
4. 打開 App 內「通知存取」，允許 `$$ all in us` 讀取通知。
5. 確認 PayMe、銀行 App、Samsung Wallet 本身有開交易通知。

資料只留喺電話。換機前請先匯出備份。
