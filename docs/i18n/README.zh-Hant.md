<div align="center">

<img src="https://raw.githubusercontent.com/Voltline/Vime/main/site/static/logo.svg" width="128" height="128" alt="Vime">

# Vime for Android

[简体中文](../../README.md) | **繁體中文** | [English](README.en.md) | [日本語](README.ja.md) | [한국어](README.ko.md)

![Status](https://img.shields.io/badge/status-%E9%96%8B%E7%99%BC%E4%B8%AD-orange) ![Platform](https://img.shields.io/badge/platform-Android%209%2B-3DDC84?logo=android&logoColor=white) ![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF) ![Engine](https://img.shields.io/badge/engine-Swift%20%2B%20JNI-orange) ![License](https://img.shields.io/badge/license-GPL--3.0--or--later-green)

</div>

**1.0 beta 7** · Android 9+ · arm64-v8a

設定顯示鍵盤、模型與詞庫狀態，可直接切換下一詞聯想、按鍵聲音與剪貼簿讀取。備份與還原位於「學習與隱私」。

Vime for Android 是 [Vime](https://github.com/Voltline/Vime) 的 Android 用戶端，一款在本機完成輸入的中日英輸入法。它與 iOS 版共用同一套輸入引擎：將 iOS 鍵盤的 `VimeEngine` 核心程式碼（排序、糾錯、學習、聯想）交叉編譯為 `libVimeEngine.so`，透過 JNI 供 Android 鍵盤呼叫；中文輸入基於 [librime](https://github.com/rime/librime)，日語假名漢字轉換基於 [azooKey](https://github.com/azooKey/AzooKeyKanaKanjiConverter)。鍵盤介面以 Jetpack Compose 撰寫，外觀與手勢逐項對齊 iOS 版。所有轉換、糾錯、學習與聯想均於本機完成，App 不申請任何網路權限。

## 亮點

### 輸入體驗
- **中文**：支援全拼與九宮格，支援整句輸入、簡拼與未打完音節補全；九宮格主介面與展開候選左欄均列出可選音節。
- **日語**：支援羅馬字全鍵盤與假名九宮格（點按あ段，四向滑動輸入其他段），附 `↶` 回退、`゛゜小` 濁音/小寫修飾與 `→` 結束連打鍵。
- **英文直輸與防誤觸**：點擊 `中 / A` 切換中英（內建快打防誤觸機制），支援句首自動大寫與雙空白自動句號；上滑語言鍵即可在中日語間切換。
- **點擊糾偏與觸控校準**：26 鍵中/日文支援結合拼音/羅馬字先驗的鄰鍵糾偏與逐鍵觸控偏移校準。
- **數字頁與手勢**：數字頁可選九宮格或全鍵盤，數字左欄支援自訂符號；字母上滑輸入符號，橫滑按鍵或長按空白鍵拖曳可移動游標。

### 轉換與候選
- **端側語言模型**：內建 VimeML 中文 v2 與日文 v6 模型，透過輕量級自研 C++17 + ARM64 NEON 執行期（block-32 對稱 INT8）完全離線執行，支援結合上文與剛傳送訊息上下文的候選智慧重排、中文整句生成與糾錯、下一詞聯想，以及日語假名約束束搜尋。
- **整句與分段轉換**：展開候選後可用「縮短 / 延長 / 整句」調整轉換範圍；自動過濾系統字體無法顯示的生僻字與 Emoji。
- **即時轉換**（ライブ変換，預設關閉）與**日語中以拼音查詞**，行為與 iOS 版一致。
- **簡繁切換與本機學習**：工具列一鍵切換簡繁（OpenCC）；長按候選可逐字選取或刪除該筆學習紀錄。

### 效率工具與主 App
- **單手模式與鍵盤高度**：直向支援靠左/靠右單手模式，鍵盤高度支援 85%–160% 連續調整。
- **剪貼簿與編輯面板**：剪貼簿歷史（預設關閉）保留最近 24 小時紀錄與固定項目；內建方向鍵、跳詞、行首行尾編輯面板。
- **符號與表情**：分類符號、Emoji 與顏文字，自動記住每個表情上次選擇的膚色。
- **主 App 完整功能**：夜空視覺設計、五種介面語言（簡/繁/日/英/韓）、首啟 4 步引導與互動跟打練習、皮膚編輯器（支援 `.vimeskin` 匯入匯出）、自訂 `.ttf`/`.otf` 字體、中/日文使用者詞典、學習紀錄管理、按鍵上滑與數字左欄自訂、設定 `.vimebackup` 備份/還原與完整隱私權政策。

## 更多輸入與裝置支援

支援六種雙拼、五筆、注音、倉頡、速成、粵拼、韓語兩套式與天地人、英文滑行輸入、橫向與平板配置，以及多種按鍵音與振動預設。

[功能對照與待驗收項目](../FunctionalParity.md)

## 安裝與開發
需要 Android 9（API 28）或以上版本（`arm64-v8a`）。從原始碼建置需準備 JDK 21、Android SDK（platform 37.1、NDK r30）、Swift 6.4.3 與 Swift SDK for Android：

```bash
# VIME_ENGINE_PATH=/path/to/Vime-Engine
# VIME_RESOURCES=/path/to/Resources
python3 scripts/verify_engine.py
export ORG_GRADLE_PROJECT_vimeEngineAar=source
scripts/build_engine.sh
scripts/sync_assets.sh
scripts/install.sh
```

正式簽名透過 git-ignored 的 `keystore.properties` 或環境變數提供；分支規則與 [Voltline/Vime](https://github.com/Voltline/Vime) 保持一致（`dev` 為預設分支）。

## 授權與隱私
以 [GPL-3.0-or-later](../../LICENSE) 開源授權發布。鍵盤從不連網；主 App 每天會到 GitHub Releases 檢查一次新版本（開啟時與背景各一次，發現新版本時傳送通知，可在「關於 Vime」中關閉），並可在 App 內下載更新。完整隱私說明見 [Vime 隱私權政策](https://github.com/Voltline/Vime/blob/main/Docs/Guides/Privacy.md)。
