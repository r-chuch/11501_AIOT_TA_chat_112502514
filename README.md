# 11501 AIOT — Android Socket 聊天室與共用畫布 (Online Paint)

本專案為 AIOT 課程作業的完整實作，包含「基礎連線聊天室」與「加分題：多人連線畫布」。專案架構分為 `server` 與 `client` 兩個獨立的 Module，皆透過原生 Java Socket 進行 TCP 連線通訊。

## 功能亮點

### 💬 基礎：多人連線聊天室 (Chat Room)
- 支援多人（一對多）同時連線與即時訊息廣播。
- 完善的執行緒安全設計（Thread-Safe），防止 `NetworkOnMainThreadException` 與 `ConcurrentModificationException`。
- **Graceful Shutdown**：
  - Client 主動離開或斷線時，Server 不會閃退，且會通知所有人「某人已離開」。
  - Server 關閉時，所有 Client 會收到推播通知並安全跳轉回首頁。

### 🎨 加分題：線上共用畫布 (Paint Canvas)
- **獨立畫面入口**：於首頁點擊 `Paint Canvas` 即可進入。
- **即時繪圖同步**：Client 繪製筆跡後，經過 `0~1` 正規化壓縮為字串傳送給 Server，再廣播給所有設備，保證不同解析度的模擬器也能精準對齊畫布。
- **多色分配**：Server 自動為不同使用者分配不同的畫筆顏色。
- **實用畫布工具 (Client)**：
  - `Undo`：退回並刪除自己的最後一筆畫作。
  - `Erase` (橡皮擦)：點擊後可精確點選並刪除畫布上的一筆畫作。
  - `Clear`：一鍵清除自己於畫布上的所有筆跡。
- **管理員權限 (Server)**：
  - 獨立的使用者列表，可檢視連線者的 IP 與分配顏色。
  - 支援強制清除單一使用者的所有畫作 (`Clear`)。
  - 支援踢出使用者 (`Kick`)，被踢出者將自動清除筆跡並返回首頁。
  - 一鍵清除全場畫布 (`Clear All`)。

## 專案結構

- **`server/`**：Server 端的 Android 應用程式。負責管理 `ServerSocket`、維護 Client 名單（與畫布狀態），以及負責訊息/指令的廣播。
- **`client/`**：Client 端的 Android 應用程式。負責連線至 Server，並提供聊天介面與畫布 UI。

## 測試與執行方式

1. 於 Android Studio 開啟三台獨立的 Android 模擬器（例如：`emulator-5554`, `emulator-5556`, `emulator-5558`）。
2. 將 `server` module 安裝至第一台模擬器；將 `client` module 安裝至其餘兩台模擬器。
3. 設定 ADB 通訊埠轉發 (Port Forwarding)，請於 Android Studio Terminal 輸入：
   ```bash
   adb -s emulator-5554 forward tcp:6100 tcp:6100
   ```
   *(註：請確認 `emulator-5554` 為 Server 模擬器之代號)*
4. 在 Server 模擬器輸入名稱並點選功能啟動 Server。
5. 在 Client 模擬器輸入名稱，並將 IP 設為 `10.0.2.2`，Port 設為 `6100`，點擊與 Server 相同的功能按鈕連線即可開始測試。

## 開發環境
- Android Studio
- Java 11
- Minimum SDK: API 25
- Target SDK: API 37
