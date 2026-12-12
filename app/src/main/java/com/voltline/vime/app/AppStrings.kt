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

/** Translates a format pattern and applies positional arguments. */
@Composable
fun trFmt(zhHans: String, vararg args: Any): String = translateFmt(zhHans, LocalAppLocale.current, *args)

fun translateFmt(zhHans: String, locale: AppLocale, vararg args: Any): String =
    String.format(Locale.ROOT, translate(zhHans, locale), *args)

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

    // Built-in themes, Sound schemes, Haptic presets (from iOS Localizable.xcstrings)
    "系统" to t("系統", "システム", "System", "시스템"),
    "樱花" to t("櫻花", "桜", "Sakura", "벚꽃"),
    "海蓝" to t("海藍", "オーシャン", "Ocean", "오션"),
    "深夜" to t("深夜", "ミッドナイト", "Midnight", "미드나잇"),
    "声音方案" to t("聲音方案", "キー音のタイプ", "Key Sound", "키 소리"),
    "机械" to t("機械", "メカニカル", "Mechanical", "기계식"),
    "打字机" to t("打字機", "タイプライター", "Typewriter", "타자기"),
    "木质" to t("木質", "ウッド", "Wood", "나무"),
    "泡泡" to t("泡泡", "バブル", "Bubble", "버블"),
    "柔和" to t("柔和", "ソフト", "Soft", "부드러운"),
    "振动" to t("震動", "振動", "Haptics", "햅틱"),
    "振动风格" to t("震動風格", "振動のタイプ", "Haptic Style", "햅틱 스타일"),
    "清脆" to t("清脆", "シャープ", "Crisp", "경쾌한"),
    "厚重" to t("厚重", "重め", "Heavy", "묵직한"),
    "轻点" to t("輕點", "軽め", "Light", "가벼운"),
    "双击感" to t("雙擊感", "ダブル", "Double", "더블 탭"),
    "中" to t("中", "中", "Medium", "중간"),
    "强" to t("強", "強", "Strong", "강하게"),
    "声音开" to t("聲音開", "キー音 オン", "Sound On", "소리 켜짐"),
    "声音关" to t("聲音關", "キー音 オフ", "Sound Off", "소리 꺼짐"),

    // Typing, Practice & First Launch hints
    "试试输入 nihao 或 kyouhaiitenki" to t("試試輸入 nihao 或 kyouhaiitenki", "nihao や kyouhaiitenki を入力してみてください", "Try typing nihao or kyouhaiitenki", "nihao 또는 kyouhaiitenki를 입력해 보세요"),
    "试试整句连打：jintiantianqizhenbucuo" to t("試試整句連打：jintiantianqizhenbucuo", "文まとめて入力：jintiantianqizhenbucuo", "Try full-sentence pinyin: jintiantianqizhenbucuo", "문장 전체 병음 입력: jintiantianqizhenbucuo"),
    "试试简拼与整句结合：dcyymx" to t("試試簡拼與整句結合：dcyymx", "頭文字ピンインを試す：dcyymx", "Try initials + full sentence: dcyymx", "초성 병음 조합 입력: dcyymx"),
    "试试带纠错的连续输入" to t("試試帶糾錯的連續輸入", "誤入力補正つきの連続入力を試す", "Try continuous typing with error correction", "오타 교정이 포함된 연속 입력을 해 보세요"),
    "试试确认后的下一词联想" to t("試試確認後的下一詞聯想", "確定後の次単語予測を試す", "Try next-word suggestions after committing", "확정 후 다음 단어 추천을 사용해 보세요"),
    "试试输入：kyouhaiitenkidesune" to t("試試輸入：kyouhaiitenkidesune", "入力例：kyouhaiitenkidesune", "Try typing: kyouhaiitenkidesune", "입력해 보세요: kyouhaiitenkidesune"),
    "试试输入：yoroshikuonegaishimasu" to t("試試輸入：yoroshikuonegaishimasu", "入力例：yoroshikuonegaishimasu", "Try typing: yoroshikuonegaishimasu", "입력해 보세요: yoroshikuonegaishimasu"),
    "试试长句连续转换" to t("試試長句連續轉換", "長文の連続変換を試す", "Try continuous conversion of longer sentences", "긴 문장 연속 변환을 시험해 보세요"),
    "显示下一个候选" to t("顯示下一個候選", "次の候補を表示", "Show the next candidate", "다음 후보 표시"),
    "开始转换，再按切换候选" to t("開始轉換，再按切換候選", "変換を開始、もう一度押すと次の候補", "Convert; press again for the next candidate", "변환 시작, 다시 누르면 다음 후보"),
    "确认显示的文字，再按换行" to t("確認顯示的文字，再按換行", "表示中の文字を確定、もう一度押すと改行", "Confirm the text shown; press again for a new line", "표시된 글자 확정, 다시 누르면 줄바꿈"),
    "确认输入，再按换行" to t("確認輸入，再按換行", "入力を確定、もう一度押すと改行", "Confirm input; press again for a new line", "입력 확정, 다시 누르면 줄바꿈"),
    "简 / 繁" to t("簡 / 繁", "簡 / 繁", "简 / 繁", "간 / 번"),
    "中 / 英" to t("中 / 英", "中 / 英", "中 / EN", "중 / 영"),
    "日 / 英" to t("日 / 英", "日 / 英", "JA / EN", "일 / 영"),
    "字母上滑输入符号，长按空格拖动移动光标，⌫ 上滑清空一行。" to t(
        "字母上滑輸入符號，長按空白鍵拖曳移動游標，⌫ 上滑清空一行。",
        "文字キーを上にフリックで記号入力、スペース長押しドラッグでカーソル移動、⌫ 上フリックで行を消去。",
        "Swipe up on letters for symbols, press and drag Space to move the cursor, swipe up on ⌫ to clear the line.",
        "글자 키를 위로 스와이프해 기호 입력, 스페이스 길게 눌러 드래그로 커서 이동, ⌫ 위로 스와이프로 한 줄 삭제."
    ),
    "实时转换已打开，输入时直接显示转换结果。" to t(
        "即時轉換已開啟，輸入時直接顯示轉換結果。",
        "ライブ変換はオンです。入力中に変換結果が表示されます。",
        "Live Conversion is on: text converts as you type.",
        "라이브 변환이 켜져 있습니다. 입력하는 동안 변환 결과가 표시됩니다."
    ),
    "在「设置 → 转换与联想」中打开实时转换，输入时就会直接显示转换结果。" to t(
        "在「設定 → 轉換與聯想」中開啟即時轉換，輸入時就會直接顯示轉換結果。",
        "「設定 → 変換と予測」でライブ変換をオンにすると、入力中に変換結果が表示されます。",
        "Turn on Live Conversion in Settings → Conversion & Prediction to see text convert as you type.",
        "설정 → 변환 및 추천에서 실시간 변환을 켜면 입력하는 동안 변환 결과가 표시됩니다."
    ),

    // Input methods & Conversion details (from iOS Localizable.xcstrings)
    "键盘上的语言键上滑也能切换" to t("鍵盤上的語言鍵上滑也能切換", "キーボードの言語キーを上フリックでも切替可能", "You can also swipe up on the language key to switch", "키보드의 언어 키를 위로 스와이프해서도 전환할 수 있습니다"),
    "候选默认显示繁体字" to t("候選預設顯示繁體字", "候補を繁体字で表示", "Show Traditional Chinese candidates by default", "후보를 기본으로 번체자로 표시"),
    "修改后重新打开键盘即可读取更新。" to t("修改後重新開啟鍵盤即可讀取更新。", "変更は次回キーボードを開いたときに反映されます。", "Reopen the keyboard after changes to apply them.", "변경 후 키보드를 다시 열면 적용됩니다."),
    "确认文字后建议接下来的词" to t("確認文字後建議接下來的詞", "確定した後に続く言葉を提案", "Suggests the next word after you confirm text", "텍스트를 확정한 후 다음 단어를 제안합니다"),
    "边打假名边显示转换结果，回车确认" to t("邊打假名邊顯示轉換結果，Return 確認", "かなを入力しながら変換結果を表示し、改行で確定", "Shows the conversion as you type kana; Return confirms it", "가나를 입력하는 동안 변환 결과를 표시하고 리턴으로 확정합니다"),
    "刚转换完按退格回到读音" to t("剛轉換完按退格回到讀音", "変換直後に削除キーで読みに戻る", "Delete right after converting returns to the reading", "변환 직후 삭제 키로 읽기로 돌아갑니다"),
    "输入普通话拼音也能找到日语词" to t("輸入國語拼音也能找到日語詞", "中国語のピンインでも日本語の単語を検索", "Find Japanese words by their Mandarin pinyin", "중국어 병음으로도 일본어 단어를 찾습니다"),
    "Shift + 空格输入另一种" to t("Shift + 空白鍵輸入另一種", "Shift + スペースでもう一方を入力", "Shift + Space types the other width", "Shift + 스페이스로 다른 너비 입력"),
    "键盘输入的逗号和句号" to t("鍵盤輸入的逗號和句號", "キーで入力する読点と句点", "The comma and full stop the keys type", "키로 입력하는 쉼표와 마침표"),
    "平翘舌 z/zh、c/ch、s/sh" to t("平翹舌 z/zh、c/ch、s/sh", "そり舌音 z/zh、c/ch、s/sh", "Retroflex z/zh, c/ch, s/sh", "권설음 z/zh, c/ch, s/sh"),
    "前后鼻音 an/ang、en/eng、in/ing" to t("前後鼻音 an/ang、en/eng、in/ing", "前鼻音・後鼻音 an/ang、en/eng、in/ing", "Nasal finals an/ang, en/eng, in/ing", "앞뒤 비음 an/ang, en/eng, in/ing"),
    "声母 n/l、f/h、r/l" to t("聲母 n/l、f/h、r/l", "声母 n/l、f/h、r/l", "Initials n/l, f/h, r/l", "성모 n/l, f/h, r/l"),
    "纠错时显示正确拼音" to t("糾錯時顯示正確拼音", "修正時に正しいピンインを表示", "Show Corrected Pinyin", "교정 시 올바른 병음 표시"),
    "在纠错候选上方标出改正后的拼音" to t("在糾錯候選上方標出改正後的拼音", "修正候補の上に正しいピンインを表示", "Shows the corrected pinyin above correction candidates", "교정 후보 위에 고친 병음을 표시합니다"),
    "u 拆字" to t("u 拆字", "u 部品検索", "u Component Lookup", "u 부건 검색"),
    "先打 u，再打各部件的拼音查字，如 uwuniao 得到“鹜”" to t("先打 u，再打各部件的拼音查字，如 uwuniao 得到「鶩」", "u に続けて各部品のピンインを入力すると字を探せます。例：uwuniao で「鹜」", "Type u, then the pinyin of each component to find a character: uwuniao gives “鹜”", "u 다음에 각 부건의 병음을 입력해 글자를 찾습니다. 예: uwuniao → “鹜”"),
    "在行首或句末标点后自动大写首字母" to t("在行首或句末標點後自動大寫首字母", "行頭や文末記号の直後を自動で大文字にする", "Capitalize the first letter at the start of a line or sentence", "줄 시작이나 문장 부호 뒤에서 첫 글자를 자동으로 대문자화합니다"),
    "快速连按两次空格自动转为句号加空格" to t("快速連按兩次空白鍵自動轉為句號加空格", "スペースを素早く2回押すとピリオドとスペースに変換", "Double-tap Space to insert a period followed by a space", "스페이스를 빠르게 두 번 누르면 마침표와 공백을 입력합니다"),
    "模糊音：读音相近也能打出想要的字，例如 zi 也能打出“知”。修改后重新打开键盘即可读取更新。" to t(
        "模糊音：讀音相近也能打出想要的字，例如 zi 也能打出「知」。修改後重新開啟鍵盤即可讀取更新。",
        "あいまいピンイン：近い発音でも目的の漢字を入力できます（例：zi で「知」）。変更は次回キーボードを開いたときに反映されます。",
        "Fuzzy pinyin matches similar sounds (e.g., zi can produce “知”). Reopen the keyboard after changes to apply them.",
        "유사 병음: 비슷한 발음으로도 원하는 한자를 입력할 수 있습니다(예: zi → “知”). 변경 후 키보드를 다시 열면 적용됩니다."
    ),

    // Feel & Layout details
    "点按声音方案或振动风格可试听、试振，振动强度对每种风格都有效；靠近关闭、中、强时松手会吸附，档位之间可连续调节；静音时不播放按键声，振动效果以实际设备为准。" to t(
        "點按聲音方案或震動風格可試聽、試震，震動強度對每種風格都有效；靠近關閉、中、強時放開會吸附，檔位之間可連續調整；靜音時不播放按鍵聲，震動效果以實際裝置為準。",
        "キー音のタイプや振動のタイプをタップすると試聴・試振できます。振動強度はすべてのタイプに効きます。オフ・中・強の近くで離すと吸着し、間は連続調整できます。消音時はキー音が鳴らず、振動は端末により異なります。",
        "Tap a sound scheme or haptic style to preview it. Haptic strength scales every style and snaps near Off, Medium, and Strong with continuous adjustment in between. Key sounds follow silent mode; haptic feel depends on the device.",
        "키 소리나 햅틱 스타일을 탭하면 미리 들어보거나 느껴볼 수 있습니다. 진동 세기는 모든 스타일에 적용되며 끄기·중간·강하게 부근에서 스냅되고 그 사이는 연속 조절됩니다. 무음 모드에서는 소리가 나지 않으며 진동감은 기기에 따라 다릅니다."
    ),
    "竖屏时将按键区收窄至一侧" to t("直向時將按鍵區收窄至一側", "縦画面でキーボードを片側に寄せます", "Narrow the keyboard to one side in portrait mode", "세로 모드에서 키보드를 한쪽으로 좁힙니다"),
    "按下字母时在上方放大显示" to t("按下字母時在上方放大顯示", "文字キーを押したときに上に拡大表示します", "Show a magnified popup above pressed letter keys", "글자 키를 누를 때 위쪽에 확대 미리보기를 표시합니다"),
    "声音、振动、单手模式、键盘高度和数字布局也可在键盘左上角快速调整，修改后重新打开键盘即可读取更新。" to t(
        "聲音、震動、單手模式、鍵盤高度和數字佈局也可在鍵盤左上角快速調整，修改後重新開啟鍵盤即可讀取更新。",
        "キー音、振動、片手モード、キーボードの高さ、数字配列はキーボード左上のクイック設定からも変更できます。変更は次回キーボードを開いたときに反映されます。",
        "Sound, haptics, one-handed mode, keyboard height, and number layout can also be adjusted in quick settings at the top-left of the keyboard. Reopen the keyboard after changes to apply them.",
        "소리, 햅틱, 한 손 모드, 키보드 높이 및 숫자 배열은 키보드 왼쪽 상단 빠른 설정에서도 조정할 수 있습니다. 변경 후 키보드를 다시 열면 적용됩니다."
    ),

    // Clipboard
    "记录复制过的文字，可在键盘里再次输入" to t("記錄複製過的文字，可在鍵盤裡再次輸入", "コピーしたテキストを保存し、キーボードから再入力できます", "Keep copied text so you can paste it again from the keyboard", "복사한 텍스트를 저장해 키보드에서 다시 입력할 수 있습니다"),
    "键盘显示时会读取你复制的文本，可能包含敏感信息。最近 24 小时的记录和你固定的条目仅保存在本机，不上传；密码管理器标记为敏感的内容不会记录。关闭功能会删除全部记录。" to t(
        "鍵盤顯示時會讀取你複製的文字，可能包含敏感資訊。最近 24 小時的紀錄和你釘選的項目僅儲存在本機，不上傳；密碼管理員標記為敏感的內容不會記錄。關閉功能會刪除全部紀錄。",
        "キーボード表示時にコピーしたテキストを読み取ります（機密情報が含まれる場合があります）。直近24時間の履歴と固定項目は端末内のみに保存され送信されません。パスワード管理アプリが機密指定した内容は記録されず、オフにすると全履歴が削除されます。",
        "Reads copied text while the keyboard is visible, which may include sensitive information. The last 24 hours and pinned items stay on device only and are never uploaded; sensitive items from password managers are ignored. Turning this off deletes all records.",
        "키보드가 표시될 때 복사한 텍스트를 읽으며 민감한 정보가 포함될 수 있습니다. 최근 24시간 기록과 고정 항목은 기기에만 저장되며 업로드되지 않습니다. 비밀번호 관리자가 민감으로 표시한 내용은 기록되지 않으며 기능을 끄면 모든 기록이 삭제됩니다."
    ),
    "已固定条目（%d）" to t("已釘選項目（%d）", "固定済み（%d）", "Pinned Items (%d)", "고정된 항목 (%d)"),
    "暂无固定条目" to t("暫無釘選項目", "固定された項目はありません", "No Pinned Items", "고정된 항목 없음"),
    "在键盘的剪贴板面板中点击图钉即可固定常用文字，固定条目不会在 24 小时后过期。" to t(
        "在鍵盤的剪貼簿面板中點擊圖釘即可釘選常用文字，釘選項目不會在 24 小時後過期。",
        "キーボードのクリップボード画面でピンを押すとよく使う文を固定できます。固定項目は24時間後も消えません。",
        "Tap the pin icon in the keyboard's clipboard panel to keep frequently used text beyond 24 hours.",
        "키보드의 클립보드 패널에서 핀을 누르면 자주 쓰는 텍스트를 고정할 수 있으며 24시간이 지나도 만료되지 않습니다."
    ),
    "清空全部剪贴板记录" to t("清除全部剪貼簿紀錄", "クリップボード履歴をすべて消去", "Clear All Clipboard History", "모든 클립보드 기록 지우기"),
    "删除最近 24 小时记录与全部固定条目" to t("刪除最近 24 小時紀錄與全部釘選項目", "直近24時間の履歴と固定項目をすべて削除します", "Delete the last 24 hours of history and all pinned items", "최근 24시간 기록과 모든 고정 항목을 삭제합니다"),
    "取消固定" to t("取消釘選", "固定を解除", "Unpin", "고정 해제"),

    // Privacy, Learning, Backup & Guide
    "输入数据留在本机" to t("輸入資料留在本機", "入力データは端末内に", "Your Input Stays on Device", "입력 내용은 기기에만 남습니다"),
    "转换、纠错、排序和联想在设备上完成，不上传输入或剪贴板内容。Vime 不申请网络权限。" to t(
        "轉換、糾錯、排序和聯想在裝置上完成，不上傳輸入或剪貼簿內容。Vime 不申請網路權限。",
        "変換・補正・並び替え・予測はすべて端末内で行われ、入力やクリップボードの内容は送信されません。Vime はネットワーク権限を要求しません。",
        "Conversion, correction, ranking, and predictions run entirely on device without uploading input or clipboard content. Vime requests no network permission.",
        "변환, 교정, 정렬 및 추천은 기기에서 처리되며 입력 내용이나 클립보드를 업로드하지 않습니다. Vime는 네트워크 권한을 요청하지 않습니다."
    ),
    "输入与学习" to t("輸入與學習", "入力と学習", "Input and Learning", "입력 및 학습"),
    "确认的词语、读音和使用情况用于本地学习，帮助调整候选。关闭智能排序或下一词联想会保留已有学习数据。" to t(
        "確認的詞語、讀音和使用情況用於本機學習，協助調整候選。關閉智慧排序或下一詞聯想會保留已有學習資料。",
        "確定した単語や読み、使用状況は端末内の学習に使われ、候補の調整に役立ちます。スマート並べ替えや次の語の予測をオフにしても学習データは残ります。",
        "Confirmed words, readings, and usage are learned on device to improve candidates. Turning off Smart Ranking or Next-Word Suggestions keeps existing learning data.",
        "확정한 단어, 읽기 및 사용 기록은 기기에서 학습되어 후보 개선에 쓰입니다. 스마트 정렬이나 다음 단어 추천을 꺼도 기존 학습 데이터는 유지됩니다."
    ),
    "剪贴板历史默认关闭；开启后仅保留最近 24 小时的记录和你固定的条目。" to t(
        "剪貼簿歷史預設關閉；開啟後僅保留最近 24 小時的紀錄和你釘選的項目。",
        "クリップボード履歴は標準でオフです。オンにすると直近24時間の履歴と固定項目のみ保持します。",
        "Clipboard history is off by default; when enabled, only the last 24 hours and pinned items are kept.",
        "클립보드 기록은 기본적으로 꺼져 있으며 켜면 최근 24시간 기록과 고정 항목만 보관합니다."
    ),
    "按键校准" to t("按鍵校準", "キー補正", "Key Calibration", "키 보정"),
    "只保存每个键的点按偏移统计，不保存打过的文字或单次点按。" to t(
        "只儲存每個鍵的點按偏移統計，不儲存打過的文字或單次點按。",
        "各キーのタップ位置の偏り統計のみを保存し、入力文字や個別のタップ履歴は保存しません。",
        "Only aggregate tap-offset statistics per key are stored, never typed text or individual taps.",
        "각 키의 탭 위치 편차 통계만 저장하며 입력한 글자나 개별 탭은 저장하지 않습니다."
    ),
    "再次点击确认清除本机学习与校准数据" to t("再次點擊確認清除本機學習與校準資料", "もう一度タップして学習・補正データを消去", "Tap again to confirm clearing learning & calibration data", "다시 탭하여 학습 및 보정 데이터 삭제 확인"),
    "清除中/日文用户学习词频与按键触控偏移统计，重新打开键盘生效" to t("清除中/日文使用者學習詞頻與按鍵觸控偏移統計，重新開啟鍵盤生效", "中国語・日本語の学習履歴とキー補正統計を消去します（次回キーボード起動時に反映）", "Clears Chinese/Japanese learned preferences and touch calibration stats; takes effect next time the keyboard opens", "중국어/일본어 학습 빈도와 키 터치 보정 통계를 삭제하며 키보드를 다시 열면 적용됩니다"),
    "已清除本机学习与按键校准数据" to t("已清除本機學習與按鍵校準資料", "端末内の学習・キー補正データを消去しました", "Cleared on-device learning and key calibration data", "기기 내 학습 및 키 보정 데이터를 삭제했습니다"),
    "确认清除" to t("確認清除", "消去を確定", "Confirm Clear", "삭제 확인"),
    "将输入法、布局、手感与表情肤色设置导出为 JSON 文件" to t("將輸入法、佈局、手感與表情符號膚色設定匯出為 JSON 檔案", "入力方式・配列・操作感・絵文字の肌色設定を JSON で書き出します", "Export input, layout, feel, and emoji skin-tone settings to JSON", "입력 방식, 배열, 키감 및 이모지 피부색 설정을 JSON 파일로 내보냅니다"),
    "读取之前导出的 JSON 文件并覆盖当前设置" to t("讀取之前匯出的 JSON 檔案並覆蓋目前設定", "以前書き出した JSON ファイルを読み込み現在の設定を上書きします", "Load a previously exported JSON file and overwrite current settings", "이전에 내보낸 JSON 파일을 불러와 현재 설정을 덮어씁니다"),
    "已导出设置备份" to t("已匯出設定備份", "設定のバックアップを書き出しました", "Settings backup exported", "설정 백업을 내보냈습니다"),
    "导出失败，请检查存储权限" to t("匯出失敗，請檢查儲存權限", "書き出しに失敗しました。ストレージ権限を確認してください", "Export failed; please check storage permissions", "내보내기 실패: 저장소 권한을 확인하세요"),
    "已恢复设置，重新打开键盘生效" to t("已還原設定，重新開啟鍵盤生效", "設定を復元しました。次回キーボードを開くと反映されます", "Settings restored; reopen the keyboard to apply", "설정을 복원했습니다. 키보드를 다시 열면 적용됩니다"),
    "导入失败：文件格式不受支持" to t("匯入失敗：檔案格式不受支援", "読み込みに失敗しました：非対応のファイル形式です", "Import failed: unsupported file format", "가져오기 실패: 지원되지 않는 파일 형식입니다"),
    "再次点击确认恢复默认设置" to t("再次點擊確認還原預設設定", "もう一度タップして初期設定に戻す", "Tap again to confirm resetting to defaults", "다시 탭하여 기본 설정 초기화 확인"),
    "重置全部键盘与偏好设置，不删除已学习的词库" to t("重設全部鍵盤與偏好設定，不刪除已學習的詞庫", "キーボードと設定をすべて初期化します（学習辞書は保持）", "Resets all keyboard preferences without deleting learned words", "학습된 사전을 유지한 채 모든 키보드 설정을 초기화합니다"),
    "已恢复全部默认设置" to t("已還原全部預設設定", "すべての設定を初期状態に戻しました", "All settings reset to defaults", "모든 설정이 기본값으로 초기화되었습니다"),
    "确认重置" to t("確認重設", "リセット確定", "Confirm Reset", "초기화 확인"),
    "备份文件仅包含设置项，不包含输入的文字、学习词库或剪贴板记录。" to t(
        "備份檔案僅包含設定項目，不包含輸入的文字、學習詞庫或剪貼簿紀錄。",
        "バックアップファイルには設定のみが含まれ、入力内容・学習辞書・クリップボード履歴は含まれません。",
        "Backup files contain settings only, never typed text, learned dictionaries, or clipboard history.",
        "백업 파일에는 설정만 포함되며 입력한 텍스트, 학습 사전, 클립보드 기록은 포함되지 않습니다."
    ),

    // Privacy Policy page
    "核心承诺" to t("核心承諾", "基本方針", "Core Commitment", "핵심 약속"),
    "Vime for Android 是一款完全离线的输入法应用。本应用不申请网络权限（INTERNET），不会将你的任何输入内容、剪贴板记录、学习词库或按键统计上传至任何服务器。" to t(
        "Vime for Android 是一款完全離線的輸入法應用程式。本應用程式不申請網路權限（INTERNET），不會將你的任何輸入內容、剪貼簿紀錄、學習詞庫或按鍵統計上傳至任何伺服器。",
        "Vime for Android は完全オフラインのキーボードアプリです。ネットワーク権限（INTERNET）を要求せず、入力内容・クリップボード履歴・学習辞書・キー統計を外部サーバーへ送信することは一切ありません。",
        "Vime for Android is a completely offline keyboard app. It requests no network permission (INTERNET) and never uploads your typed text, clipboard history, learned words, or key statistics to any server.",
        "Vime for Android는 완전 오프라인 키보드 앱입니다. 네트워크 권한(INTERNET)을 요청하지 않으며 입력 내용, 클립보드 기록, 학습 사전 또는 키 통계를 어떤 서버로도 업로드하지 않습니다."
    ),
    "端侧语言模型" to t("端側語言模型", "オンデバイス言語モデル", "On-Device Language Models", "온디바이스 언어 모델"),
    "中文 v2 与日文 v6 端侧语言模型直接打包在应用内，所有候选重排、整句生成、纠错与下词联想均在设备 CPU 本地完成。" to t(
        "中文 v2 與日文 v6 端側語言模型直接打包在應用程式內，所有候選重排、整句產生、糾錯與下詞聯想均在裝置 CPU 本機完成。",
        "中国語 v2・日本語 v6 のオンデバイス言語モデルをアプリ内に同梱しており、候補の並び替え・文変換・補正・次単語予測はすべて端末 CPU 上でローカル処理されます。",
        "The Chinese v2 and Japanese v6 on-device language models are bundled inside the app. Candidate ranking, full-sentence conversion, error correction, and next-word predictions all run locally on your device CPU.",
        "중국어 v2 및 일본어 v6 온디바이스 언어 모델이 앱에 내장되어 있어 후보 정렬, 문장 변환, 오타 교정 및 다음 단어 추천이 모두 기기 CPU에서 로컬로 처리됩니다."
    ),
    "本地学习与用户词典" to t("本機學習與使用者詞典", "ローカル学習とユーザー辞書", "Local Learning & User Dictionary", "로컬 학습 및 사용자 사전"),
    "你确认的词语、读音与常用搭配仅保存在应用私有存储空间中，用于提升后续输入准确率。你可随时在「设置 → 学习与隐私」中清除全部本地学习数据。" to t(
        "你確認的詞語、讀音與常用搭配僅儲存在應用程式私有儲存空間中，用於提升後續輸入準確率。你可隨時在「設定 → 學習與隱私」中清除全部本機學習資料。",
        "確定した単語・読み・組み合わせはアプリ専用のローカル領域にのみ保存され、変換精度の向上に使われます。「設定 → 学習とプライバシー」からいつでも消去できます。",
        "Confirmed words, readings, and phrases are stored only in private app storage to improve future accuracy. You can clear all local learning data anytime in Settings → Learning & Privacy.",
        "확정한 단어, 읽기 및 자주 쓰는 조합은 향후 입력 정확도를 높이기 위해 앱 전용 저장소에만 보관됩니다. 설정 → 학습 및 개인정보에서 언제든 삭제할 수 있습니다."
    ),
    "剪贴板历史默认关闭。开启后仅记录最近 24 小时的普通文本及你手动固定的条目；密码管理器标记为敏感（IS_SENSITIVE）的内容会被自动忽略。关闭开关会立即删除所有记录。" to t(
        "剪貼簿歷史預設關閉。開啟後僅記錄最近 24 小時的純文字及你手動釘選的項目；密碼管理員標記為敏感（IS_SENSITIVE）的內容會被自動忽略。關閉開關會立即刪除所有紀錄。",
        "クリップボード履歴は標準でオフです。オンにすると直近24時間のテキストと手動で固定した項目のみ記録し、パスワード管理アプリが機密（IS_SENSITIVE）とした内容は自動的に除外されます。オフにすると全記録が即座に削除されます。",
        "Clipboard history is off by default. When enabled, it stores only plain text from the last 24 hours and items you pin; content flagged as sensitive (IS_SENSITIVE) by password managers is automatically ignored. Turning it off deletes all records immediately.",
        "클립보드 기록은 기본적으로 꺼져 있습니다. 켜면 최근 24시간의 일반 텍스트와 직접 고정한 항목만 기록하며 비밀번호 관리자가 민감(IS_SENSITIVE)으로 표시한 내용은 자동으로 제외됩니다. 스위치를 끄면 모든 기록이 즉시 삭제됩니다."
    ),
    "按键触控校准" to t("按鍵觸控校準", "キータッチ補正", "Key Touch Calibration", "키 터치 보정"),
    "仅在本地保存各字母键的统计点击偏移量，用于改善 26 键邻键误触，不保存单次击键序列或输入文本。" to t(
        "僅在本機儲存各字母鍵的統計點擊偏移量，用於改善 26 鍵鄰鍵誤觸，不儲存單次擊鍵序列或輸入文字。",
        "26キーの隣接誤タップを減らすため、各文字キーの平均タップ位置の偏りのみを端末内に保存します。打鍵列や入力テキストは保存しません。",
        "Stores only per-key aggregate touch-offset statistics locally to reduce adjacent-key mistypes on 26-key layouts, never keystroke sequences or typed text.",
        "26키 인접 오타를 줄이기 위해 각 문자 키의 평균 터치 편차 통계만 로컬에 저장하며 개별 입력 순서나 텍스트는 저장하지 않습니다."
    ),
    "开源可审计" to t("開源可稽核", "オープンソースで検証可能", "Open Source & Auditable", "오픈소스 및 감사 가능"),
    "Vime for Android 以 GPL-3.0-or-later 许可开源，完整源码公开于 GitHub，可供随时审计。" to t(
        "Vime for Android 以 GPL-3.0-or-later 授權開源，完整原始碼公開於 GitHub，可供隨時檢視。",
        "Vime for Android は GPL-3.0-or-later で公開されており、すべてのソースコードを GitHub 上で確認できます。",
        "Vime for Android is open source under GPL-3.0-or-later, with full source code available on GitHub for audit at any time.",
        "Vime for Android는 GPL-3.0-or-later 라이선스로 공개된 오픈소스이며 전체 소스코드는 GitHub에서 언제든 확인할 수 있습니다."
    ),
    "隐私政策与 Vime iOS 版保持一致。" to t("隱私權政策與 Vime iOS 版保持一致。", "プライバシーポリシーは Vime iOS 版と同一です。", "This privacy policy matches Vime for iOS.", "개인정보 처리방침은 Vime iOS 버전과 동일합니다."),

    // Guide, About & Licenses
    "启用键盘" to t("啟用鍵盤", "キーボードを有効にする", "Enable the Keyboard", "키보드 활성화"),
    "1. 在系统设置中启用 Vime" to t("1. 在系統設定中啟用 Vime", "1. システム設定で Vime を有効にする", "1. Enable Vime in System Settings", "1. 시스템 설정에서 Vime 활성화"),
    "进入“屏幕键盘”列表，打开 Vime" to t("進入「螢幕鍵盤」列表，開啟 Vime", "「画面キーボード」一覧から Vime をオンにします", "Open the On-Screen Keyboard list and turn on Vime", "「화상 키보드」 목록에서 Vime를 켜세요"),
    "2. 切换到 Vime" to t("2. 切換到 Vime", "2. Vime に切り替える", "2. Switch to Vime", "2. Vime로 전환"),
    "当前键盘是 Vime" to t("目前鍵盤是 Vime", "現在のキーボードは Vime です", "Vime is currently active", "현재 키보드가 Vime입니다"),
    "也可以在打字时点导航栏的键盘按钮切换" to t("也可以在打字時點導覽列的鍵盤按鈕切換", "入力中にナビゲーションバーのキーボードボタンからも切替できます", "You can also tap the keyboard button in the navigation bar while typing", "입력 중 내비게이션 바의 키보드 버튼을 눌러 전환할 수도 있습니다"),
    "系统提示" to t("系統提示", "システムの警告について", "System Warning", "시스템 안내"),
    "启用时系统会提示输入法可能收集你输入的文字。Vime 没有网络权限，输入内容只在本机处理。" to t(
        "啟用時系統會提示輸入法可能收集你輸入的文字。Vime 沒有網路權限，輸入內容只在本機處理。",
        "有効化時にシステムが入力収集の警告を表示することがありますが、Vime はネットワーク権限を持たず、入力はすべて端末内で処理されます。",
        "Android shows a standard warning when enabling any keyboard. Vime has no network permission and processes everything locally.",
        "키보드를 활성화할 때 시스템이 기본 경고를 표시할 수 있으나, Vime는 네트워크 권한이 없으며 모든 입력을 기기 내에서만 처리합니다."
    ),
    "系统限制" to t("系統限制", "システムの制限", "System Limits", "시스템 제한"),
    "密码输入框和部分 App 会使用系统自带的键盘。修改 App 设置后，重新打开键盘即可读取更新。" to t(
        "密碼輸入框和部分 App 會使用系統內建鍵盤。修改 App 設定後，重新開啟鍵盤即可讀取更新。",
        "パスワード欄や一部のアプリでは標準キーボードが使用されます。アプリ設定の変更は次回キーボードを開くと反映されます。",
        "Password fields and some apps may use the system keyboard. Reopen the keyboard after changing app settings to apply updates.",
        "비밀번호 입력란 및 일부 앱에서는 기본 키보드가 사용될 수 있습니다. 앱 설정을 변경한 뒤 키보드를 다시 열면 적용됩니다."
    ),
    "版本 %s（安卓测试版）" to t("版本 %s（Android 測試版）", "バージョン %s（Android ベータ）", "Version %s (Android Beta)", "버전 %s (Android 베타)"),
    "Vime 以 GPLv3 许可开源。" to t("Vime 以 GPLv3 授權開源。", "Vime は GPLv3 ライセンスのオープンソースです。", "Vime is open source under GPLv3.", "Vime는 GPLv3 라이선스로 공개된 오픈소스입니다."),
    "安卓版另使用 AndroidX、Jetpack Compose（Apache 2.0）和 Swift 运行库（Apache 2.0）。" to t(
        "Android 版另使用 AndroidX、Jetpack Compose（Apache 2.0）和 Swift 執行時期函式庫（Apache 2.0）。",
        "Android 版では AndroidX、Jetpack Compose（Apache 2.0）、Swift ランタイム（Apache 2.0）も使用しています。",
        "The Android edition also uses AndroidX, Jetpack Compose (Apache 2.0), and the Swift runtime (Apache 2.0).",
        "Android 버전은 AndroidX, Jetpack Compose(Apache 2.0) 및 Swift 런타임(Apache 2.0)을 추가로 사용합니다."
    ),

    // Customization: Skins, Fonts, Key Layout, Number Symbols
    "%d 项" to t("%d 項", "%d 件", "%d items", "%d개"),
    "%d 个" to t("%d 個", "%d 個", "%d items", "%d개"),
    "自定义皮肤" to t("自訂外觀", "カスタムスキン", "Custom Skins", "사용자 스킨"),
    "自定义背景、按键、功能键与强调色" to t("自訂背景、按鍵、功能鍵與強調色", "背景・キー・機能キー・アクセント色を自由に設定", "Customize background, key, utility, and accent colors", "배경, 키, 기능 키 및 강조 색상을 사용자 지정합니다"),
    "从本地文件导入皮肤配置" to t("從本機檔案匯入外觀設定", "ローカルファイルからスキン設定を読み込む", "Import a skin file from local storage", "로컬 파일에서 스킨 설정을 가져옵니다"),
    "已导入并启用皮肤「%s」" to t("已匯入並啟用外觀「%s」", "スキン「%s」を読み込んで適用しました", "Imported and applied skin “%s”", "스킨 「%s」을(를) 가져와 적용했습니다"),
    "导入失败：无法解析 .vimeskin 文件" to t("匯入失敗：無法解析 .vimeskin 檔案", "読み込み失敗：.vimeskin ファイルを解析できません", "Import failed: could not parse .vimeskin file", "가져오기 실패: .vimeskin 파일을 분석할 수 없습니다"),
    "已导出「%s.vimeskin」" to t("已匯出「%s.vimeskin」", "「%s.vimeskin」を書き出しました", "Exported “%s.vimeskin”", "「%s.vimeskin」을(를) 내보냈습니다"),
    "导出失败" to t("匯出失敗", "書き出しに失敗しました", "Export failed", "내보내기 실패"),
    "已保存并启用「%s」" to t("已儲存並啟用「%s」", "「%s」を保存して適用しました", "Saved and applied “%s”", "「%s」을(를) 저장하고 적용했습니다"),
    "已保存皮肤（%d）" to t("已儲存外觀（%d）", "保存済みスキン（%d）", "Saved Skins (%d)", "저장된 스킨 (%d)"),
    "使用中" to t("使用中", "使用中", "In Use", "사용 중"),
    "编辑" to t("編輯", "編集", "Edit", "편집"),
    "点击已保存皮肤即可切换启用或取消启用；未启用自定义皮肤时使用「定制」页内置主题。" to t(
        "點擊已儲存外觀即可切換啟用或取消啟用；未啟用自訂外觀時使用「自訂」頁內建主題。",
        "保存済みスキンをタップすると適用／解除できます。未適用時は「デザイン」の標準テーマが使われます。",
        "Tap a saved skin to enable or disable it. When none is active, the built-in theme from Customize is used.",
        "저장된 스킨을 탭해 적용하거나 해제할 수 있습니다. 사용자 스킨이 꺼져 있으면 꾸미기 탭의 기본 테마가 사용됩니다."
    ),
    "未命名皮肤" to t("未命名外觀", "名称未設定スキン", "Untitled Skin", "이름 없는 스킨"),
    "实时预览" to t("即時預覽", "ライブプレビュー", "Live Preview", "실시간 미리보기"),
    "基本属性" to t("基本屬性", "基本設定", "Basics", "기본 설정"),
    "名称" to t("名稱", "名前", "Name", "이름"),
    "深色基底" to t("深色基底", "ダークベース", "Dark Base", "다크 베이스"),
    "背景色" to t("背景色", "背景色", "Background", "배경색"),
    "字母键色" to t("字母鍵色", "文字キー色", "Letter Keys", "글자 키 색상"),
    "功能键色" to t("功能鍵色", "機能キー色", "Utility Keys", "기능 키 색상"),
    "强调色" to t("強調色", "アクセントカラー", "Accent", "강조 색상"),
    "取消" to t("取消", "キャンセル", "Cancel", "취소"),
    "保存并启用" to t("儲存並啟用", "保存して適用", "Save & Apply", "저장 및 적용"),
    "字体文件" to t("字體檔案", "フォントファイル", "Font Files", "글꼴 파일"),
    "字体将复制到应用私有目录，仅用于键盘渲染" to t("字體將複製到應用程式私有目錄，僅用於鍵盤顯示", "フォントはアプリ専用領域にコピーされ、キーボード表示にのみ使われます", "Fonts are copied to private app storage and used only for keyboard rendering", "글꼴은 앱 전용 저장소에 복사되어 키보드 표시용으로만 사용됩니다"),
    "已导入并启用字体「%s」" to t("已匯入並啟用字體「%s」", "フォント「%s」を読み込んで適用しました", "Imported and applied font “%s”", "글꼴 「%s」을(를) 가져와 적용했습니다"),
    "导入失败：请选择有效的 .ttf 或 .otf 字体文件" to t("匯入失敗：請選擇有效的 .ttf 或 .otf 字體檔案", "読み込み失敗：有効な .ttf または .otf ファイルを選択してください", "Import failed: choose a valid .ttf or .otf font file", "가져오기 실패: 올바른 .ttf 또는 .otf 글꼴 파일을 선택하세요"),
    "已导入字体（%d）" to t("已匯入字體（%d）", "読み込み済みフォント（%d）", "Imported Fonts (%d)", "가져온 글꼴 (%d)"),
    "选择字母键（自定义上滑符号）" to t("選擇字母鍵（自訂上滑符號）", "文字キーを選択（上フリック記号）", "Select a Letter Key (Swipe-Up Symbol)", "글자 키 선택 (위로 스와이프 기호)"),
    "键 %s 的上滑符号" to t("鍵 %s 的上滑符號", "キー %s の上フリック記号", "Swipe-Up Symbol for %s", "%s 키 위로 스와이프 기호"),
    "保存" to t("儲存", "保存", "Save", "저장"),
    "恢复全部默认上滑符号" to t("還原全部預設上滑符號", "上フリック記号をすべて初期状態に戻す", "Restore All Default Swipe Symbols", "모든 위로 스와이프 기호 기본값 복원"),
    "恢复默认" to t("回復預設值", "デフォルトに戻す", "Restore Defaults", "기본값 복원"),
    "留空保存即恢复该键默认符号；修改后重新打开键盘即可生效。" to t("留空儲存即還原該鍵預設符號；修改後重新開啟鍵盤即可生效。", "空欄で保存するとそのキーを初期状態に戻せます。変更は次回キーボードを開くと反映されます。", "Save empty to restore the default symbol for this key. Reopen the keyboard to apply.", "비워 두고 저장하면 해당 키의 기본 기호로 돌아갑니다. 키보드를 다시 열면 적용됩니다."),
    "添加符号" to t("加入符號", "記号を追加", "Add Symbol", "기호 추가"),
    "输入符号（如 ¥、%、#）" to t("輸入符號（如 ¥、%、#）", "記号を入力（例：¥、%、#）", "Enter symbol (e.g. ¥, %, #)", "기호 입력 (예: ¥, %, #)"),
    "当前数字左栏符号（%d）" to t("目前數字左欄符號（%d）", "現在の数字左列記号（%d）", "Current Number Rail Symbols (%d)", "현재 숫자 좌측 기호 (%d)"),
    "上移" to t("上移", "上へ", "Up", "위로"),
    "下移" to t("下移", "下へ", "Down", "아래로"),
    "恢复默认符号列表" to t("還原預設符號列表", "記号リストを初期状態に戻す", "Restore Default Symbol List", "기본 기호 목록 복원"),

    // User Dictionary, Learned Words & App Language
    "词语" to t("詞語", "単語", "Word", "단어"),
    "拼音" to t("拼音", "ピンイン", "Pinyin", "병음"),
    "读音" to t("讀音", "読み", "Reading", "읽기"),
    "例如：维米输入法" to t("例如：維米輸入法", "例：维米输入法", "e.g. 维米输入法", "예: 维米输入法"),
    "例如：推し活" to t("例如：推し活", "例：推し活", "e.g. 推し活", "예: 推し活"),
    "例如：wei mi shu ru fa" to t("例如：wei mi shu ru fa", "例：wei mi shu ru fa", "e.g. wei mi shu ru fa", "예: wei mi shu ru fa"),
    "例如：おしかつ" to t("例如：おしかつ", "例：おしかつ", "e.g. おしかつ", "예: おしかつ"),
    "已添加「%s」" to t("已新增「%s」", "「%s」を追加しました", "Added “%s”", "「%s」을(를) 추가했습니다"),
    "从文本文件导入" to t("從文字檔匯入", "テキストファイルから読み込む", "Import from Text File", "텍스트 파일에서 가져오기"),
    "每行一条：词语 + Tab + 拼音/假名" to t("每行一條：詞語 + Tab + 拼音/假名", "1行1件：単語 + Tab + ピンイン／読み", "One per line: Word + Tab + Pinyin/Reading", "한 줄에 하나씩: 단어 + Tab + 병음/읽기"),
    "已导入 %d 条词条，重新打开键盘生效" to t("已匯入 %d 條詞條，重新開啟鍵盤生效", "%d 件を読み込みました。次回キーボードを開くと反映されます", "Imported %d entries; reopen the keyboard to apply", "%d개 항목을 가져왔습니다. 키보드를 다시 열면 적용됩니다"),
    "未检测到有效词条（格式：词语<Tab>读音）" to t("未偵測到有效詞條（格式：詞語<Tab>讀音）", "有効な単語が見つかりませんでした（形式：単語<Tab>読み）", "No valid entries found (format: Word<Tab>Reading)", "유효한 항목을 찾지 못했습니다(형식: 단어<Tab>읽기)"),
    "已添加词条（%d）" to t("已新增詞條（%d）", "登録済み単語（%d）", "Added Entries (%d)", "추가된 단어 (%d)"),
    "暂无自定义词条" to t("暫無自訂詞條", "登録された単語はありません", "No Custom Entries", "사용자 단어 없음"),
    "添加常用人名、专有名词或快捷短语，重新打开键盘后即可在候选中出现。" to t("新增常用人名、專有名詞或快捷短語，重新開啟鍵盤後即可在候選中出現。", "人名・固有名詞・定型文を登録すると、次回キーボード起動後から候補に表示されます。", "Add names, proper nouns, or phrases to see them in candidates next time the keyboard opens.", "자주 쓰는 인명, 고유명사, 상용구를 추가하면 키보드를 다시 열 때 후보에 나타납니다."),
    "搜索学习记录" to t("搜尋學習紀錄", "学習履歴を検索", "Search Learned Words", "학습 기록 검색"),
    "按词语或拼音筛选" to t("按詞語或拼音篩選", "単語またはピンインで絞り込み", "Filter by word or pinyin", "단어 또는 병음으로 필터링"),
    "已记录词条（%d）" to t("已記錄詞條（%d）", "学習済み単語（%d）", "Learned Entries (%d)", "학습된 단어 (%d)"),
    "暂无可显示的学习记录" to t("暫無可顯示的學習紀錄", "表示できる学習履歴はありません", "No Learned Words to Display", "표시할 학습 기록 없음"),
    "在键盘中长按任意候选词也可直接删除单条学习记录。" to t("在鍵盤中長按任意候選詞也可直接刪除單條學習紀錄。", "キーボード上で候補を長押ししても個別の学習履歴を削除できます。", "You can also long-press any candidate on the keyboard to forget an individual learned word.", "키보드에서 후보를 길게 눌러 개별 학습 기록을 바로 삭제할 수도 있습니다."),
    "忘记" to t("忘記", "忘れる", "Forget", "잊기"),
    "已标记忘记「%s」" to t("已標記忘記「%s」", "「%s」の忘却を予約しました", "Marked “%s” to forget", "「%s」 잊기 예약됨"),
    "支持简体中文、繁體中文、日本語、English 与 한국어 五种界面语言。" to t(
        "支援简体中文、繁體中文、日本語、English 與 한국어 五種介面語言。",
        "简体中文・繁體中文・日本語・English・한국어 の5言語に対応しています。",
        "Supports Simplified Chinese, Traditional Chinese, Japanese, English, and Korean.",
        "简体中文, 繁體中文, 日本語, English, 한국어 5개 인터페이스 언어를 지원합니다."
    ),

    // Input methods page and layouts (strings from iOS's Localizable.xcstrings).
    "语言" to t("語言", "言語", "Languages", "언어"),
    "韩语" to t("韓語", "韓国語", "Korean", "한국어"),
    "双拼" to t("雙拼", "双拼", "Shuangpin", "쌍병"),
    "注音" to t("注音", "ボポモフォ", "Zhuyin", "주음부호"),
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
    // Glide typing (strings from iOS's Localizable.xcstrings).
    "滑行输入" to t("滑動輸入", "スライドで入力", "Slide to Type", "밀어서 입력"),
    "划过字母输入单词，字母键横划不再移动光标" to t("在字母上滑過以輸入單字，字母鍵橫滑不再移動游標", "文字をなぞって単語を入力。文字キーの横スワイプでカーソルは移動しなくなります", "Slide across the letters to type a word; swiping sideways on a letter no longer moves the cursor", "글자 위를 밀어서 단어를 입력합니다. 글자 키를 옆으로 밀어도 커서가 움직이지 않습니다"),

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
