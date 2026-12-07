# yt-speed-button 狀態
小新平板（Lenovo TB331FC，adb -P 5039 -s 192.168.1.116:5555；重開機後用 `adb -P 5039 mdns services` 找 _adb-tls-connect 埠連上再 `tcpip 5555`）。
官方 YouTube 21.47 沒開放外部改速度（media session actions=8615，無 SET_PLAYBACK_SPEED），所以做「協助工具＋浮動鈕」自動點 ⋯→播放速度→倍數。

## 已定案需求（使用者 12-07 最新說法）
- 直接三顆鈕：1× / 1.5× / 2×（不要圓鈕展開六個倍數）。
- 只在 YouTube 全螢幕時浮出（判斷：畫面有 content-desc 含「結束全螢幕」「退出全螢幕」「Exit full screen」的節點），非全螢幕隱藏。
- 協助工具權限由使用者自己打開；安裝不要他按。

## 進行中
- code-agent 1207-220609-d677（舊規格：圓鈕展開六個倍數）從零建專案：Kotlin、minSdk 26、targetSdk 35、套件 com.jjptt.ytspeed、App 名「YT 速度鈕」。結果看 ~/.claude/tools/job-queue.d/done/1207-220609-d677.md。

## 下一步
1. d677 回來 → 看 diff、合併 → 改成三顆鈕＋全螢幕才顯示（可再派 code-agent，測試指令用 true，它環境沒 SDK）。
2. 本機編：local.properties 設 sdk.dir=~/Library/Android/sdk；JDK 21（或 ~/Library/Java/JavaVirtualMachines/jdk-25）。
3. adb install 到平板 → 請使用者到協助工具打開「YT 速度鈕」→ YouTube 全螢幕實測，`adb logcat -s YTSpeed` 看每步找到的節點，修正選單文字比對。
