# 晨報鬧鐘

早上會依序：播一段音樂 → 報天氣和穿什麼 → 唸今天要做的事 → 嚴厲警告，直到你完成任務。
答對題目後，會跳到首頁顯示今天的天氣和要做的事，做完可以打勾。
前一天晚上會提醒你列清單：先帶出 Notion 的事項，你再補充。支援 Android 8 以上。

## 1. 在 GitHub 編譯

1. 登入 F44124028，建立新的儲存庫，選 **Private**（裡面有簽章檔，不要公開）。
2. 解壓縮 zip，把資料夾**裡面**的所有檔案和資料夾拖進「uploading an existing file」頁面，按 Commit changes。分支名稱要是 `main`。
3. 確認儲存庫裡有 `.github/workflows/build.yml`。沒有的話：Add file → Create new file，檔名輸入 `.github/workflows/build.yml`，貼上同名檔案的內容。
4. 打開 **Actions**，等「編譯 APK」變成綠色勾勾。

## 2. 裝到手機

1. 用手機瀏覽器登入 GitHub，打開儲存庫的 **Releases**，下載 `MorningAlarm.apk`。
2. 點開安裝。手機會問要不要允許這個來源，選允許。
3. 打開 App，把粉紅色卡片要求的權限都開啟。
4. 按「試聽看看」，確認音樂、中文語音和題目都正常。
5. 新增鬧鐘。第一天請同時留著原本的鬧鐘當備用。

小米、OPPO、vivo、三星等手機，請到系統設定把這個 App 設成「允許自動啟動」和「電池不受限制」，否則系統可能會擋掉鬧鐘。

沒有聲音說話時：系統設定 → 搜尋「文字轉語音」→ 安裝中文（台灣）語音資料。

## 3. 連接 Notion（可以之後再做）

1. 打開 Notion 的 Developer 頁面（https://www.notion.so/?target=developer ），建立一個 **internal connection**，只給讀取內容的權限，複製金鑰。
2. 打開你的待辦資料庫，用 **Add connections** 加入剛才建立的 connection。
3. 複製資料庫的連結。
4. 在 App 的「設定 → Notion」貼上金鑰和連結，按「測試連線」。

App 會找日期是隔天、而且狀態不是完成的項目。資料庫要有「日期」欄位；有好幾個日期欄位時，可以在設定指定名稱。
金鑰只貼在手機 App 裡，不要放進 GitHub 或聊天。

## 需要知道的事

- 手機關機時不會響。
- 沒有人關的話，30 分鐘後會自動停止，避免把電用完。
- 從系統設定強制停止 App，鬧鐘就會失效，要再打開 App 一次。

天氣資料：Open-Meteo.com（CC BY 4.0）。標題字體：辰宇落雁體、霞鶩文楷 TC（SIL OFL 1.1，見 FONT-LICENSE.txt）。
