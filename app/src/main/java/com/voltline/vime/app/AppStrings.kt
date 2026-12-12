package com.voltline.vime.app

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

enum class AppLocale(val code: String, val label: String) {
    System("system", "跟随系统"),
    ZhHans("zh-Hans", "简体中文"),
    ZhHant("zh-Hant", "繁體中文"),
    Japanese("ja", "日本語"),
    English("en", "English"),
    Korean("ko", "한국어");

    companion object {
        fun fromCode(code: String?): AppLocale = entries.firstOrNull { it.code == code } ?: System
    }
}

val LocalAppLocale = staticCompositionLocalOf { AppLocale.ZhHans }

fun resolveAppLocale(locale: AppLocale): AppLocale {
    if (locale != AppLocale.System) return locale
    val sys = Locale.getDefault()
    return when (sys.language) {
        "ja" -> AppLocale.Japanese
        "ko" -> AppLocale.Korean
        "en" -> AppLocale.English
        "zh" -> if (sys.script == "Hant" || sys.country in setOf("TW", "HK", "MO")) AppLocale.ZhHant else AppLocale.ZhHans
        else -> AppLocale.ZhHans
    }
}

@Composable
fun ProvideAppStrings(locale: AppLocale, content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalAppLocale provides resolveAppLocale(locale), content = content)
}

/** Translates a Simplified Chinese UI string into the active app language. */
@Composable
fun tr(zhHans: String): String = translate(zhHans, LocalAppLocale.current)

fun translate(zhHans: String, locale: AppLocale): String {
    if (locale == AppLocale.ZhHans || zhHans.isEmpty()) return zhHans
    val entry = i18nTable[zhHans] ?: return zhHans
    return when (locale) {
        AppLocale.ZhHant -> entry.zhHant
        AppLocale.Japanese -> entry.ja
        AppLocale.English -> entry.en
        AppLocale.Korean -> entry.ko
        else -> zhHans
    }
}

private data class I18nEntry(val zhHant: String, val ja: String, val en: String, val ko: String)

private fun t(zhHant: String, ja: String, en: String, ko: String) = I18nEntry(zhHant, ja, en, ko)

private val i18nTable: Map<String, I18nEntry> = mapOf(
    // Tabs & Navigation
    "试打" to t("試打", "試し打ち", "Try", "연습"),
    "定制" to t("自訂", "デザイン", "Customize", "꾸미기"),
    "设置" to t("設定", "設定", "Settings", "설정"),
    "返回" to t("返回", "戻る", "Back", "뒤로"),
    "输入法" to t("輸入法", "入力方式", "Input Methods", "입력 방식"),
    "转换与联想" to t("轉換與聯想", "変換と予測", "Conversion & Prediction", "변환 및 추천"),
    "手感与布局" to t("手感與佈局", "操作感と配列", "Feel & Layout", "키감 및 배열"),
    "剪贴板" to t("剪貼簿", "クリップボード", "Clipboard", "클립보드"),
    "皮肤编辑器" to t("外觀編輯器", "スキン編集", "Skin Editor", "스킨 편집기"),
    "自定义字体" to t("自訂字體", "カスタムフォント", "Custom Fonts", "사용자 글꼴"),
    "用户词典" to t("使用者詞典", "ユーザー辞書", "User Dictionary", "사용자 사전"),
    "学习记录" to t("學習紀錄", "学習履歴", "Learned Words", "학습 기록"),
    "按键上滑自定义" to t("按鍵上滑自訂", "フリック記号編集", "Swipe Symbols", "위로 스와이프 기호"),
    "数字左栏符号" to t("數字左欄符號", "数字左列の記号", "Number Rail Symbols", "숫자 좌측 기호"),
    "界面语言" to t("介面語言", "表示言語", "App Language", "앱 언어"),
    "备份与恢复" to t("備份與還原", "バックアップと復元", "Backup & Restore", "백업 및 복원"),
    "学习与隐私" to t("學習與隱私", "学習とプライバシー", "Learning & Privacy", "학습 및 개인정보"),
    "隐私政策" to t("隱私權政策", "プライバシーポリシー", "Privacy Policy", "개인정보 처리방침"),
    "完整隐私政策" to t("完整隱私權政策", "プライバシーポリシー全文", "Full Privacy Policy", "전체 개인정보 처리방침"),
    "启用指南" to t("啟用指南", "有効化ガイド", "Setup Guide", "활성화 안내"),
    "关于 Vime" to t("關於 Vime", "Vime について", "About Vime", "Vime 정보"),
    "开源许可" to t("開源授權", "ライセンス", "Open Source Licenses", "오픈소스 라이선스"),
    "跟随系统" to t("跟隨系統", "システムに従う", "Follow System", "시스템 설정 따르기"),

    // Typing & Practice
    "还没启用 Vime" to t("尚未啟用 Vime", "Vime が有効になっていません", "Vime is not enabled", "Vime가 활성화되지 않았습니다"),
    "还没切换到 Vime" to t("尚未切換到 Vime", "Vime に切り替わっていません", "Vime is not selected", "Vime가 선택되지 않았습니다"),
    "在系统设置中启用 Vime 后再来试打" to t("在系統設定中啟用 Vime 後再來試打", "システム設定で Vime を有効にしてください", "Enable Vime in system settings first", "시스템 설정에서 Vime를 먼저 활성화하세요"),
    "点输入框后，在导航栏的键盘按钮里选择 Vime" to t("點輸入框後，在導覽列的鍵盤按鈕裡選擇 Vime", "入力欄をタップしてキーボード切替から Vime を選択", "Tap the field and pick Vime from the keyboard switcher", "입력란을 탭한 뒤 키보드 전환에서 Vime를 선택하세요"),
    "去启用" to t("去啟用", "設定へ", "Enable", "활성화"),
    "输入一段文字" to t("輸入一段文字", "文字を入力してみてください", "Type something here", "여기에 입력해 보세요"),
    "试试输入 nihao" to t("試試輸入 nihao", "nihao と入力してみてください", "Try typing nihao", "nihao를 입력해 보세요"),
    "试试输入 nihongo" to t("試試輸入 nihongo", "nihongo と入力してみてください", "Try typing nihongo", "nihongo를 입력해 보세요"),
    "清空" to t("清除", "クリア", "Clear", "지우기"),
    "切换键盘" to t("切換鍵盤", "キーボード切替", "Switch", "키보드 전환"),
    "跟打练习" to t("跟打練習", "入力練習", "Typing Practice", "타자 연습"),
    "✓ 已完成" to t("✓ 已完成", "✓ 完了", "✓ Done", "✓ 완료"),
    "换一句" to t("換一句", "次の例文", "Next", "다음 문장"),
    "键位速查" to t("鍵位速查", "キー操作ガイド", "Quick Reference", "키 조작 안내"),
    "空格" to t("空白鍵", "スペース", "Space", "스페이스"),
    "回车" to t("換行鍵", "確定 / 改行", "Return", "엔터"),
    "输入第一个候选" to t("輸入第一個候選", "先頭候補を確定", "Commit first candidate", "첫 번째 후보 확정"),
    "输入打出的字母，再按换行" to t("輸入打出的字母，再按換行", "入力文字を確定、もう一度で改行", "Commit raw letters, press again for newline", "입력한 알파벳 확정, 다시 누르면 줄바꿈"),
    "切换简体与繁体" to t("切換簡體與繁體", "簡体字と繁体字を切替", "Toggle Simplified / Traditional", "간체/번체 전환"),
    "切换中文与英文" to t("切換中文與英文", "中国語と英語を切替", "Toggle Chinese / English", "중국어/영어 전환"),
    "切换平假名与片假名" to t("切換平假名與片假名", "ひらがなとカタカナを切替", "Toggle Hiragana / Katakana", "히라가나/가타카나 전환"),
    "切换日语与英文" to t("切換日語與英文", "日本語と英語を切替", "Toggle Japanese / English", "일본어/영어 전환"),

    // First launch
    "跳过" to t("略過", "スキップ", "Skip", "건너뛰기"),
    "欢迎使用 Vime" to t("歡迎使用 Vime", "Vime へようこそ", "Welcome to Vime", "Vime에 오신 것을 환영합니다"),
    "完全离线的端侧中日英输入法。\n内置中文 v2 与日文 v6 语言模型，不申请网络权限，输入内容始终留在本机。" to t(
        "完全離線的端側中日英輸入法。\n內建中文 v2 與日文 v6 語言模型，不申請網路權限，輸入內容始終留在本機。",
        "完全オフラインの中・日・英キーボード。\n端末内言語モデルを搭載し、ネットワーク権限は一切使用しません。",
        "A completely offline Chinese, Japanese & English keyboard.\nPowered by on-device language models with zero network permissions.",
        "완전 오프라인 중·일·영 키보드입니다.\n온디바이스 언어 모델을 내장했으며 네트워크 권한을 요청하지 않습니다."
    ),
    "第 2 步 · 启用键盘" to t("第 2 步 · 啟用鍵盤", "ステップ 2 · キーボードを有効化", "Step 2 · Enable Keyboard", "2단계 · 키보드 활성화"),
    "在系统设置中打开 Vime" to t("在系統設定中開啟 Vime", "システム設定で Vime をオンにする", "Turn on Vime in System Settings", "시스템 설정에서 Vime 켜기"),
    "点击下方按钮前往系统「屏幕键盘」列表并启用 Vime。" to t("點擊下方按鈕前往系統「螢幕鍵盤」列表並啟用 Vime。", "下のボタンからシステム設定を開き、Vime を有効にしてください。", "Tap below to open system keyboard settings and enable Vime.", "아래 버튼을 눌러 시스템 키보드 설정에서 Vime를 활성화하세요."),
    "前往系统设置" to t("前往系統設定", "システム設定を開く", "Open System Settings", "시스템 설정 열기"),
    "✓ 已启用" to t("✓ 已啟用", "✓ 有効済み", "✓ Enabled", "✓ 활성화됨"),
    "第 3 步 · 切换键盘" to t("第 3 步 · 切換鍵盤", "ステップ 3 · キーボードを切替", "Step 3 · Switch Keyboard", "3단계 · 키보드 전환"),
    "将当前输入法切到 Vime" to t("將目前輸入法切到 Vime", "入力方式を Vime に切り替える", "Switch input method to Vime", "입력 방식을 Vime로 전환"),
    "在系统输入法选择器中选中「Vime」。" to t("在系統輸入法選擇器中選中「Vime」。", "キーボード選択ダイアログから「Vime」を選んでください。", "Select Vime in the system input method picker.", "시스템 입력기 선택 창에서 Vime를 선택하세요."),
    "打开输入法选择器" to t("開啟輸入法選擇器", "入力方式の選択を開く", "Open Keyboard Picker", "입력기 선택기 열기"),
    "✓ 已切换为 Vime" to t("✓ 已切換為 Vime", "✓ Vime を選択済み", "✓ Vime Selected", "✓ Vime 선택됨"),
    "准备就绪，来打一句试试" to t("準備就緒，來打一句試試", "準備完了！試しに打ってみましょう", "All Set — Try Typing", "준비 완료! 한번 입력해 보세요"),
    "继续" to t("繼續", "次へ", "Continue", "계속"),
    "开始使用 Vime" to t("開始使用 Vime", "Vime をはじめる", "Start Using Vime", "Vime 시작하기"),

    // Customize
    "内置主题" to t("內建主題", "標準テーマ", "Built-in Themes", "기본 테마"),
    "进阶定制" to t("進階自訂", "詳細カスタマイズ", "Advanced Customization", "고급 사용자 지정"),
    "皮肤编辑器与 .vimeskin" to t("外觀編輯器與 .vimeskin", "スキン編集と .vimeskin", "Skin Editor & .vimeskin", "스킨 편집기 및 .vimeskin"),
    "按键上滑符号" to t("按鍵上滑符號", "上フリック記号", "Swipe-Up Symbols", "위로 스와이프 기호"),
    "已启用" to t("已啟用", "有効", "Active", "사용 중"),
    "系统默认" to t("系統預設", "システム標準", "System Default", "시스템 기본값"),
    "默认" to t("預設", "標準", "Default", "기본값"),
    "主题也可在键盘左上角的快捷设置中切换。" to t("主題也可在鍵盤左上角的快捷設定中切換。", "テーマはキーボード左上のクイック設定からも変更できます。", "Themes can also be switched from the keyboard's quick settings.", "테마는 키보드 왼쪽 상단 빠른 설정에서도 변경할 수 있습니다."),

    // Settings overview
    "键盘运行正常" to t("鍵盤運作正常", "キーボードは有効です", "Keyboard Ready", "키보드 준비 완료"),
    "已启用，尚未切换" to t("已啟用，尚未切換", "有効済み・未切替", "Enabled, Not Selected", "활성화됨 · 미선택"),
    "还没启用键盘" to t("尚未啟用鍵盤", "キーボードが無効です", "Keyboard Not Enabled", "키보드 비활성화"),
    "Vime 已在系统键盘列表中" to t("Vime 已在系統鍵盤列表中", "Vime はシステムキーボードに登録済みです", "Vime is registered in system keyboards", "Vime가 시스템 키보드 목록에 있습니다"),
    "在系统设置中启用 Vime" to t("在系統設定中啟用 Vime", "システム設定で Vime を有効化", "Enable Vime in system settings", "시스템 설정에서 Vime 활성화"),
    "打开设置" to t("開啟設定", "設定を開く", "Open", "열기"),
    "更多设置" to t("更多設定", "その他の設定", "More Settings", "추가 설정"),
    "词库与工具" to t("詞庫與工具", "辞書とツール", "Dictionaries & Tools", "사전 및 도구"),
    "下一词联想 开" to t("下一詞聯想 開", "予測変換 オン", "Predictions On", "다음 단어 추천 켜짐"),
    "下一词联想 关" to t("下一詞聯想 關", "予測変換 オフ", "Predictions Off", "다음 단어 추천 꺼짐"),
    "历史记录已开启" to t("歷史紀錄已開啟", "履歴オン", "History On", "기록 켜짐"),
    "历史记录已关闭" to t("歷史紀錄已關閉", "履歴オフ", "History Off", "기록 꺼짐"),

    // Input methods & Conversion
    "输入语言" to t("輸入語言", "入力言語", "Input Language", "입력 언어"),
    "键盘打开时的语言" to t("鍵盤開啟時的語言", "起動時の言語", "Default Language", "기본 언어"),
    "中文" to t("中文", "中国語", "Chinese", "중국어"),
    "日语" to t("日語", "日本語", "Japanese", "일본어"),
    "英文" to t("英文", "英語", "English", "영어"),
    "布局" to t("佈局", "レイアウト", "Layout", "배열"),
    "全拼" to t("全拼", "フルピンイン", "Full Pinyin", "전체 병음"),
    "九键" to t("九鍵", "9キー", "9-Key", "9키"),
    "罗马字" to t("羅馬字", "ローマ字", "Romaji", "로마자"),
    "假名九宫格" to t("假名九宮格", "かな12キー", "Kana 12-Key", "가나 12키"),
    "繁体中文" to t("繁體中文", "繁体字中国語", "Traditional Chinese", "중국어 번체"),
    "所有语言" to t("所有語言", "すべての言語", "All Languages", "모든 언어"),
    "下一词联想" to t("下一詞聯想", "次単語予測", "Next-Word Suggestions", "다음 단어 추천"),
    "智能排序" to t("智慧排序", "スマート並び替え", "Smart Ranking", "스마트 정렬"),
    "用本地模型调整候选顺序" to t("用本機模型調整候選順序", "端末内モデルで候補順を最適化", "Reorder candidates with on-device model", "온디바이스 모델로 후보 순서 최적화"),
    "实时转换" to t("即時轉換", "ライブ変換", "Live Conversion", "실시간 변환"),
    "退格撤销转换" to t("退格復原轉換", "Backspace で変換取消", "Undo Conversion on Backspace", "백스페이스로 변환 취소"),
    "用拼音查词" to t("用拼音查詞", "ピンインで日本語検索", "Pinyin Lookup in Japanese", "병음으로 일본어 검색"),
    "空格宽度" to t("空白寬度", "スペース幅", "Space Width", "공백 너비"),
    "半角" to t("半形", "半角", "Half-width", "반각"),
    "全角" to t("全形", "全角", "Full-width", "전각"),
    "句读点" to t("句讀點", "句読点", "Punctuation", "문장 부호"),
    "上滑输入全角符号" to t("上滑輸入全形符號", "上フリックで全角記号", "Full-width Swipe Symbols", "위로 스와이프 전각 기호"),
    "上滑输入中文标点" to t("上滑輸入中文標點", "上フリックで中国語記号", "Chinese Swipe Punctuation", "위로 스와이프 중국어 문장부호"),
    "句首自动大写" to t("句首自動大寫", "文頭を自動大文字", "Auto-Capitalize", "문장 첫 글자 자동 대문자"),
    "双空格输入句号" to t("雙空白輸入句號", "スペース2回でピリオド", "Double-Space Period", "스페이스 두 번으로 마침표"),

    // Feel & Layout
    "按键反馈" to t("按鍵回饋", "キーフィードバック", "Key Feedback", "키 피드백"),
    "按键声音" to t("按鍵聲音", "キー音", "Key Sound", "키 소리"),
    "振动强度" to t("震動強度", "バイブレーション強度", "Haptic Strength", "진동 세기"),
    "数字布局" to t("數字佈局", "数字配列", "Number Layout", "숫자 배열"),
    "九宫格" to t("九宮格", "テンキー", "9-Key Pad", "9키"),
    "全键盘" to t("全鍵盤", "フル配列", "Full Row", "전체 배열"),
    "单手模式" to t("單手模式", "片手モード", "One-Handed Mode", "한 손 모드"),
    "关闭" to t("關閉", "オフ", "Off", "끄기"),
    "靠左" to t("靠左", "左寄せ", "Left", "왼쪽"),
    "靠右" to t("靠右", "右寄せ", "Right", "오른쪽"),
    "键盘高度" to t("鍵盤高度", "キーボードの高さ", "Keyboard Height", "키보드 높이"),
    "按键预览" to t("按鍵預覽", "キープレビュー", "Key Preview", "키 미리보기"),
    "预览停留时间" to t("預覽停留時間", "プレビュー表示時間", "Preview Dwell Time", "미리보기 유지 시간"),

    // Backup, Privacy, Dictionary, Skins, Fonts
    "导出设置备份" to t("匯出設定備份", "設定をバックアップ", "Export Settings Backup", "설정 백업 내보내기"),
    "从备份恢复设置" to t("從備份還原設定", "バックアップから復元", "Restore from Backup", "백업에서 복원"),
    "导出" to t("匯出", "書き出す", "Export", "내보내기"),
    "导入" to t("匯入", "読み込む", "Import", "가져오기"),
    "重置" to t("重設", "リセット", "Reset", "초기화"),
    "恢复默认设置" to t("還原預設設定", "初期設定に戻す", "Reset to Defaults", "기본 설정으로 초기화"),
    "本机学习数据" to t("本機學習資料", "端末内の学習データ", "On-Device Learning Data", "기기 내 학습 데이터"),
    "清除本机学习与校准数据" to t("清除本機學習與校準資料", "学習履歴と補正データを消去", "Clear Learning & Calibration Data", "학습 및 보정 데이터 삭제"),
    "清除" to t("清除", "消去", "Clear", "삭제"),
    "新建皮肤" to t("新增外觀", "新しいスキンを作成", "New Skin", "새 스킨 만들기"),
    "新建" to t("新增", "作成", "New", "만들기"),
    "导入 .vimeskin" to t("匯入 .vimeskin", ".vimeskin を読み込む", "Import .vimeskin", ".vimeskin 가져오기"),
    "系统默认字体" to t("系統預設字體", "システム標準フォント", "System Default Font", "시스템 기본 글꼴"),
    "导入字体 (.ttf / .otf)" to t("匯入字體 (.ttf / .otf)", "フォントを読み込む (.ttf / .otf)", "Import Font (.ttf / .otf)", "글꼴 가져오기 (.ttf / .otf)"),
    "中文词典" to t("中文詞典", "中国語辞書", "Chinese", "중국어 사전"),
    "日语词典" to t("日語詞典", "日本語辞書", "Japanese", "일본어 사전"),
    "添加词条" to t("新增詞條", "単語を追加", "Add Entry", "단어 추가"),
    "添加" to t("新增", "追加", "Add", "추가"),
    "删除" to t("刪除", "削除", "Delete", "삭제"),
    "应用界面语言" to t("應用程式介面語言", "アプリの表示言語", "App Interface Language", "앱 표시 언어"),
    "源代码" to t("原始碼", "ソースコード", "Source Code", "소스 코드"),
    "剪贴板历史" to t("剪貼簿歷史", "クリップボード履歴", "Clipboard History", "클립보드 기록"),
    "重新观看首启 4 步引导" to t("重新觀看首啟 4 步引導", "初期セットアップをもう一度見る", "Replay 4-Step Setup Guide", "초기 4단계 안내 다시 보기"),
    "打开" to t("開啟", "開く", "Open", "열기"),
    "去设置" to t("去設定", "設定へ", "Set up", "설정"),
    "切换" to t("切換", "切替", "Switch", "전환"),
    // Input methods page and layouts (strings from iOS's Localizable.xcstrings).
    "语言" to t("語言", "言語", "Languages", "언어"),
    "韩语" to t("韓語", "韓国語", "Korean", "한국어"),
    "双拼" to t("雙拼", "双拼", "Shuangpin", "쌍병"),
    "注音" to t("注音", "注音", "Zhuyin", "주음"),
    "仓颉" to t("倉頡", "倉頡", "Cangjie", "창힐"),
    "速成" to t("速成", "速成", "Quick", "속성"),
    "五笔" to t("五筆", "五筆", "Wubi", "오필"),
    "粤拼" to t("粵拼", "粵拼（広東語）", "Jyutping (Cantonese)", "광둥어 병음(Jyutping)"),
    "两套式" to t("兩套式", "2ボル式", "2-Set Korean", "두벌식"),
    "天地人" to t("天地人", "天地人（チョンジイン）", "Cheonjiin", "천지인"),
    "日语键盘" to t("日語鍵盤", "日本語キーボード", "Japanese Keyboard", "일본어 키보드"),
    "中文键盘" to t("中文鍵盤", "中国語キーボード", "Chinese Keyboard", "중국어 키보드"),
    "韩语键盘" to t("韓語鍵盤", "韓国語キーボード", "Korean Keyboard", "한국어 키보드"),
    "双拼方案" to t("雙拼方案", "双拼方式", "Shuangpin Scheme", "쌍병 방식"),
    "小鹤双拼" to t("小鶴雙拼", "小鶴双拼", "Xiaohe", "소학 쌍병"),
    "自然码" to t("自然碼", "自然碼", "Ziranma", "자연마"),
    "微软双拼" to t("微軟雙拼", "微軟双拼", "Microsoft", "Microsoft 쌍병"),
    "搜狗双拼" to t("搜狗雙拼", "搜狗双拼", "Sogou", "Sogou 쌍병"),
    "智能 ABC" to t("智能 ABC", "智能ABC", "Intelligent ABC", "지능 ABC"),
    "拼音加加" to t("拼音加加", "拼音加加", "Pinyin Jiajia", "Pinyin Jiajia"),
    "按字母拼出完整拼音" to t("按字母拼出完整拼音", "ローマ字でピンインをすべて入力", "Type full pinyin with letters", "알파벳으로 병음 전체 입력"),
    "用数字键输入拼音" to t("用數字鍵輸入拼音", "数字キーでピンインを入力", "Type pinyin on number keys", "숫자 키로 병음 입력"),
    "每字两键，声母一键、韵母一键" to t("每字兩鍵，聲母一鍵、韻母一鍵", "1文字2キー、声母と韻母に1キーずつ", "Two keys per character: initial, then final", "한 글자에 두 키: 성모 하나, 운모 하나"),
    "大千排列，默认繁体" to t("大千排列，預設繁體", "大千配列、初期設定は繁体字", "Dachen layout, Traditional by default", "대천 배열, 기본값 번체"),
    "仓颉五代，按字形取码，默认繁体" to t("倉頡五代，按字形取碼，預設繁體", "倉頡第5世代、字形でコード化、初期設定は繁体字", "Cangjie 5, coded by shape, Traditional by default", "창힐 5세대, 자형으로 코드 입력, 기본값 번체"),
    "取仓颉首尾两码，默认繁体" to t("取倉頡首尾兩碼，預設繁體", "倉頡の最初と最後のコード、初期設定は繁体字", "First and last Cangjie codes, Traditional by default", "창힐 첫 코드와 마지막 코드, 기본값 번체"),
    "五笔字型 86 版，z 加拼音反查" to t("五筆字型 86 版，z 加拼音反查", "五筆字型86版、z＋ピンインで逆引き", "Wubi 86; type z and pinyin to look up a character", "오필자형 86판, z와 병음으로 역검색"),
    "粤语拼音，默认港式繁体" to t("粵語拼音，預設港式繁體", "広東語のローマ字、初期設定は香港式繁体字", "Cantonese romanization, Hong Kong Traditional by default", "광둥어 로마자, 기본값 홍콩식 번체"),
    "用字母拼写假名" to t("用字母拼寫假名", "ローマ字でかなを入力", "Spell kana with letters", "로마자로 가나 입력"),
    "点按输入あ段，上下左右滑动输入其他段" to t("點按輸入あ段，上下左右滑動輸入其他段", "タップであ段、上下左右のフリックでほかの段を入力", "Tap for the あ row; flick up, down, left or right for the others", "탭하면 あ단, 상하좌우로 밀면 다른 단 입력"),
    "辅音在左、元音在右的全键盘" to t("子音在左、母音在右的全鍵盤", "左に子音、右に母音が並ぶフルキーボード", "Full keyboard with consonants on the left and vowels on the right", "자음은 왼쪽, 모음은 오른쪽에 있는 전체 자판"),
    "用ㅣ、ㆍ、ㅡ三笔拼出元音的十键键盘，连按辅音键切换" to t("用ㅣ、ㆍ、ㅡ三筆拼出母音的十鍵鍵盤，連按子音鍵切換", "ㅣ・ㆍ・ㅡ の 3 画で母音を組み立てる 10 キー。子音キーは続けて押すと切り替わります", "Ten keys that build vowels from ㅣ, ㆍ and ㅡ; tap a consonant key again to cycle", "ㅣ, ㆍ, ㅡ 세 획으로 모음을 만드는 10키 자판, 자음 키를 반복해서 눌러 바꿉니다"),
    "至少保留一种语言；切换后，下次打开键盘时生效" to t("至少保留一種語言；切換後，下次打開鍵盤時生效", "1つ以上の言語を残してください。変更は次にキーボードを開いたときに反映されます", "Keep at least one language. Changes apply the next time the keyboard opens.", "언어를 하나 이상 남겨 두세요. 변경 사항은 다음에 키보드를 열 때 적용됩니다"),
    "键面标出各键的韵母" to t("鍵面標出各鍵的韻母", "キーに韻母を表示します", "Keys show the finals they type", "키에 운모를 표시합니다"),
    "打开键盘时使用的语言；在键盘上，向上斜滑语言键可在已启用的语言间切换" to t("開啟鍵盤時使用的語言；在鍵盤上，向上斜滑語言鍵即可在已啟用的語言間切換", "キーボードを開いたときの言語です。言語キーを斜め上にスワイプすると、有効な言語を切り替えられます", "Language used when the keyboard opens. Swipe diagonally up on the language key to switch among enabled languages.", "키보드를 열 때 사용하는 언어입니다. 언어 키를 대각선 위로 밀어 활성화된 언어 간에 전환할 수 있습니다."),
    "打开键盘时使用的语言；在键盘上，向上滑动语言键即可在已启用的语言之间切换" to t("開啟鍵盤時使用的語言；在鍵盤上，向上滑動語言鍵即可在已啟用的語言之間切換", "キーボードを開いたときの言語です。言語キーを上にスワイプすると、有効な言語を切り替えられます", "Language used when the keyboard opens. Swipe up on the language key to switch between enabled languages.", "키보드를 열 때 사용하는 언어입니다. 언어 키를 위로 밀어 활성화된 언어 간에 전환할 수 있습니다."),

    // User Dictionaries (G3)
    "搜索词语或拼音" to t("搜尋詞語或拼音", "単語またはピンインを検索", "Search words or pinyin", "단어 또는 병음 검색"),
    "搜索词语或读音" to t("搜尋詞語或讀音", "単語または読みを検索", "Search words or readings", "단어 또는 읽기 검색"),
    "导入词典" to t("匯入詞典", "辞書を読み込む", "Import Dictionary", "사전 가져오기"),
    "导入细胞词库（.scel）" to t("匯入細胞詞庫（.scel）", "セル辞書を読み込む（.scel）", "Import Cell Dictionary (.scel)", "셀 사전 가져오기 (.scel)"),
    "正在导入" to t("正在匯入", "読み込み中", "Importing", "가져오는 중"),
    "导出词典" to t("匯出詞典", "辞書を書き出す", "Export Dictionary", "사전 내보내기"),
    "导出为 Vime JSON" to t("匯出為 Vime JSON", "Vime JSON で書き出す", "Export as Vime JSON", "Vime JSON으로 내보내기"),
    "导出为文本（词语 + Tab + 拼音）" to t("匯出為純文字（詞語 + Tab + 拼音）", "テキストで書き出す（単語 + Tab + ピンイン）", "Export as Text (Word + Tab + Pinyin)", "텍스트로 내보내기 (단어 + Tab + 병음)"),
    "导出为 Google 日本語入力 文本" to t("匯出為 Google 日本語入力 純文字", "Google 日本語入力 テキストで書き出す", "Export as Google Japanese Input Text", "Google 일본어 입력기 텍스트로 내보내기"),
    "词条" to t("詞條", "単語", "Entries", "항목"),
    "还没有词条" to t("還沒有詞條", "まだ登録がありません", "No Entries Yet", "항목 없음"),
    "还没有词条。添加词语和拼音后，打拼音时就会出现在候选里。" to t(
        "還沒有詞條。新增詞語和拼音後，打拼音時就會出現在候選裡。",
        "まだ登録がありません。単語とピンインを追加すると、入力時に候補へ表示されます。",
        "No entries yet. Add a word and its pinyin to see it in candidates.",
        "아직 항목이 없습니다. 단어와 병음을 추가하면 입력 시 후보에 나타납니다."
    ),
    "还没有词条。添加词语和读音后，转换时就会出现在候选里。" to t(
        "還沒有詞條。新增詞語和讀音後，轉換時就會出現在候選裡。",
        "まだ登録がありません。単語と読みを追加すると、変換時に候補へ表示されます。",
        "No entries yet. Add a word and its reading to see it during conversion.",
        "아직 항목이 없습니다. 단어와 읽기를 추가하면 변환 시 후보에 나타납니다."
    ),
    "没有匹配的词条" to t("沒有符合的詞條", "一致する単語はありません", "No Matching Entries", "일치하는 항목 없음"),
    "词语" to t("詞語", "単語", "Word", "단어"),
    "短语快捷输入" to t("短語快捷輸入", "定型文ショートカット", "Phrase Shortcut", "상용구 단축키"),
    "拼音，例如 wei mai / weimai" to t("拼音，例如 wei mai / weimai", "ピンイン（例：wei mai / weimai）", "Pinyin, e.g. wei mai / weimai", "병음 (예: wei mai / weimai)"),
    "读音，例如 とうきょう / toukyou" to t("讀音，例如 とうきょう / toukyou", "読み（例：とうきょう / toukyou）", "Reading, e.g. とうきょう / toukyou", "읽기 (예: とうきょう / toukyou)"),
    "词语或短语" to t("詞語或短語", "単語または定型文", "Word or Phrase", "단어 또는 문구"),
    "短语里可以写 {date} 或 {time}，候选中会换成当天的日期和当前时间；也可以指定格式，例如 {date:M月d日 EEEE}。" to t(
        "短語裡可以寫 {date} 或 {time}，候選中會換成當天的日期和目前時間；也可以指定格式，例如 {date:M月d日 EEEE}。",
        "定型文には {date} や {time} を入れられ、候補で現在の日付・時刻に置き換わります（例：{date:M月d日 EEEE}）。",
        "You can include {date} or {time} in a phrase to insert today's date or current time, or specify a format like {date:M月d日 EEEE}.",
        "문구에 {date} 또는 {time}을 넣으면 후보에서 오늘 날짜와 현재 시간으로 바뀌며 {date:M月d日 EEEE}처럼 형식을 지정할 수도 있습니다."
    ),
    "短语里可以写 {date} 或 {time}，候选中会换成当天的日期和当前时间；也可以指定格式，例如 {date:M/d(E)}。" to t(
        "短語裡可以寫 {date} 或 {time}，候選中會換成當天的日期和目前時間；也可以指定格式，例如 {date:M/d(E)}。",
        "定型文には {date} や {time} を入れられ、候補で現在の日付・時刻に置き換わります（例：{date:M/d(E)}）。",
        "You can include {date} or {time} in a phrase to insert today's date or current time, or specify a format like {date:M/d(E)}.",
        "문구에 {date} 또는 {time}을 넣으면 후보에서 오늘 날짜와 현재 시간으로 바뀌며 {date:M/d(E)}처럼 형식을 지정할 수도 있습니다."
    ),
    "词典只保存在本机。导入会与已有词条合并，可读取 Vime JSON 和每行“词语 + Tab + 拼音”的文本。细胞词库的词语加入“学到的词”，每个文件最多 50,000 个，下次打开键盘时生效。" to t(
        "詞典只儲存在本機。匯入會與已有詞條合併，可讀取 Vime JSON 和每行「詞語 + Tab + 拼音」的純文字。細胞詞庫的詞語加入「學到的詞」，每個檔案最多 50,000 個，下次開啟鍵盤時生效。",
        "辞書は端末内のみに保存されます。読み込みは既存と統合され、Vime JSON と「単語 + Tab + ピンイン」テキストに対応します。セル辞書は学習語に追加され（1ファイル最大50,000語）、次回キーボード起動時に反映されます。",
        "Dictionaries stay on device. Imports merge with existing entries and support Vime JSON or tab-separated Word + Pinyin text. Cell dictionaries (.scel) are added to learned words (up to 50,000 per file) and take effect next time the keyboard opens.",
        "사전은 기기에만 저장됩니다. 가져오기는 기존 항목과 병합되며 Vime JSON 및 '단어 + Tab + 병음' 텍스트를 지원합니다. 셀 사전(.scel)은 학습된 단어에 추가되며(파일당 최대 50,000개) 키보드를 다시 열 때 적용됩니다."
    ),
    "词典只保存在本机。导入会与已有词条合并，可读取 Vime JSON、Google 日本語入力 / Microsoft IME / ATOK 导出的文本和 macOS 用户词典。" to t(
        "詞典只儲存在本機。匯入會與已有詞條合併，可讀取 Vime JSON、Google 日本語入力 / Microsoft IME / ATOK 匯出的純文字和 macOS 使用者詞典。",
        "辞書は端末内のみに保存されます。読み込みは既存と統合され、Vime JSON・Google 日本語入力 / Microsoft IME / ATOK 形式・macOS ユーザー辞書に対応します。",
        "Dictionaries stay on device. Imports merge with existing entries and support Vime JSON, Google Japanese Input / Microsoft IME / ATOK exports, and macOS user dictionaries.",
        "사전은 기기에만 저장됩니다. 가져오기는 기존 항목과 병합되며 Vime JSON, Google 일본어 입력기 / Microsoft IME / ATOK 내보내기 및 macOS 사용자 사전을 지원합니다."
    ),
    "整段拼音与词条的完整拼音，或两个以上音节的首字母一致时，词条排在候选第一位，例如 weimai 或 wm。重新打开键盘或继续输入即可读取更新。最多保留 1,024 条。" to t(
        "整段拼音與詞條的完整拼音，或兩個以上音節的首字母一致時，詞條排在候選第一位，例如 weimai 或 wm。重新開啟鍵盤或繼續輸入即可讀取更新。最多保留 1,024 條。",
        "入力が完全ピンインまたは2音節以上の頭文字と一致すると先頭候補に表示されます（例：weimai / wm）。変更は次回キーボード起動時または続けて入力すると反映されます（最大1,024件）。",
        "Entries rank first when your input matches the full pinyin or the initials of two or more syllables (e.g. weimai or wm). Reopen the keyboard or continue typing to apply changes. Up to 1,024 entries.",
        "입력이 전체 병음 또는 두 음절 이상의 초성과 일치하면 첫 번째 후보에 표시됩니다(예: weimai 또는 wm). 키보드를 다시 열거나 계속 입력하면 반영됩니다. 최대 1,024개."
    ),
    "词语可参与分段转换和预测；短语仅在完整读音匹配时出现。读音支持假名或完整罗马字。重新打开键盘或继续输入即可读取更新。最多保留 1,024 条。" to t(
        "詞語可參與分段轉換和預測；短語僅在完整讀音符合時出現。讀音支援假名或完整羅馬字。重新開啟鍵盤或繼續輸入即可讀取更新。最多保留 1,024 條。",
        "単語は文節変換と予測に使われ、定型文は読みが完全一致したときに表示されます。読みはかな・ローマ字に対応。最大1,024件。",
        "Words participate in segmented conversion and prediction; shortcuts appear only on exact reading match. Readings accept kana or full romaji. Reopen the keyboard or continue typing to apply changes. Up to 1,024 entries.",
        "단어는 분절 변환과 예측에 참여하며 상용구는 읽기가 완전히 일치할 때만 나타납니다. 읽기는 가나 또는 로마자를 지원합니다. 최대 1,024개."
    ),
    "词典操作失败" to t("詞典操作失敗", "辞書の操作に失敗しました", "Dictionary Error", "사전 작업 실패"),
    "导入完成" to t("匯入完成", "読み込み完了", "Import Complete", "가져오기 완료"),
    "好" to t("好", "OK", "OK", "확인"),
    "取消" to t("取消", "キャンセル", "Cancel", "취소"),
    "保存" to t("儲存", "保存", "Save", "저장"),
    "细胞词库" to t("細胞詞庫", "セル辞書", "Cell Dictionary", "셀 사전"),
    "已添加 %d 条。" to t("已新增 %d 條。", "%d 件を追加しました。", "Added %d entries.", "%d개 항목을 추가했습니다."),
    "已添加 %1\$d 条，跳过 %2\$d 条无法使用的词条。" to t("已新增 %1\$d 條，略過 %2\$d 條無法使用的詞條。", "%1\$d 件を追加し、使用できない %2\$d 件をスキップしました。", "Added %1\$d entries, skipped %2\$d invalid entries.", "%1\$d개 항목을 추가하고 사용할 수 없는 %2\$d개를 건너뛰었습니다."),
    "已从“%1\$s”导入 %2\$d 个词，下次打开键盘时生效。" to t("已從「%1\$s」匯入 %2\$d 個詞，下次開啟鍵盤時生效。", "「%1\$s」から %2\$d 語を読み込みました。次回キーボードを開いたときに反映されます。", "Imported %2\$d words from “%1\$s”. Takes effect next time the keyboard opens.", "「%1\$s」에서 %2\$d개 단어를 가져왔습니다. 키보드를 다시 열 때 적용됩니다."),
    "已从“%1\$s”导入 %2\$d 个词，跳过 %3\$d 个无法使用的词。下次打开键盘时生效。" to t("已從「%1\$s」匯入 %2\$d 個詞，略過 %3\$d 個無法使用的詞。下次開啟鍵盤時生效。", "「%1\$s」から %2\$d 語を読み込み、使用できない %3\$d 語をスキップしました。次回キーボードを開いたときに反映されます。", "Imported %2\$d words from “%1\$s” and skipped %3\$d invalid words. Takes effect next time the keyboard opens.", "「%1\$s」에서 %2\$d개 단어를 가져오고 사용할 수 없는 %3\$d개를 건너뛰었습니다. 키보드를 다시 열 때 적용됩니다."),
)
