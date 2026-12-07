# yt-speed-button 狀態
小新平板（Lenovo TB331FC，adb -P 5039 -s 192.168.1.116:5555；重開機後用 `adb -P 5039 mdns services` 找 _adb-tls-connect 埠連上再 `tcpip 5555`）。
官方 YouTube 21.47 沒開放外部改速度（media session actions=8615，無 SET_PLAYBACK_SPEED），所以做「協助工具＋浮動鈕」自動點 ⋯→播放速度→倍數。

## 已定案需求（使用者 12-07 最新說法）
- 直接三顆鈕：1× / 1.5× / 2×（不要圓鈕展開六個倍數）。
- 只在 YouTube 全螢幕時浮出（判斷：畫面有 content-desc 含「結束全螢幕」「退出全螢幕」「Exit full screen」的節點），非全螢幕隱藏。
- 協助工具權限由使用者自己打開；安裝不要他按。

## 目前進度（12-08）
- ✅ 可用：小新平板已裝、協助工具已開；YouTube 全螢幕右側出現 1×/1.5×/2×，實測三顆都會變速（logcat YTSpeed：更多選項→播放速度→「1.5,」「2.0,」「1.0, 正常,」）。
- 選單實際文字（YouTube 21.47 繁中）：⋯ 是「更多選項」（在角落，不能限中央區）；速度面板是滑桿＋預設鈕，預設鈕 content-desc「1.0, 正常,」「1.25,」「1.5,」「2.0,」「3.0,」。
- 全螢幕判斷：content-desc「結束全螢幕模式」或橫向且視窗滿版。

## 編譯
- JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew assembleDebug（Java 25 不行）；local.properties 設 sdk.dir（不進 git）。
- 安裝：adb -P 5039 -s 192.168.1.116:5555 install -r app/build/outputs/apk/debug/app-debug.apk（連不上先 adb -P 5039 connect 192.168.1.116:5555）。重裝後協助工具仍保持開啟。

## 已知問題／下一步
- 每次點鈕會有一瞬間看到選單跳出又關（協助工具做法的天生限制）。
- YouTube 改版若選單文字變了，照 logcat 修 SpeedService.kt 的比對。
- 協助工具設定裡要開「使用 YT 速度鈕」主開關，不是「捷徑」。
