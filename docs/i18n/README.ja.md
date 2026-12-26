<div align="center">

<img src="https://raw.githubusercontent.com/Voltline/Vime/main/site/static/logo.svg" width="128" height="128" alt="Vime">

# Vime for Android

[简体中文](../../README.md) | [繁體中文](README.zh-Hant.md) | [English](README.en.md) | **日本語** | [한국어](README.ko.md)

![Status](https://img.shields.io/badge/status-%E9%96%8B%E7%99%BA%E4%B8%AD-orange) ![Platform](https://img.shields.io/badge/platform-Android%209%2B-3DDC84?logo=android&logoColor=white) ![Kotlin](https://img.shields.io/badge/Kotlin-Jetpack%20Compose-7F52FF) ![Engine](https://img.shields.io/badge/engine-Swift%20%2B%20JNI-orange) ![License](https://img.shields.io/badge/license-GPL--3.0--or--later-green)

</div>

**1.0.5** · Android 9+ · arm64-v8a

設定画面にキーボードの状態、モデルの読み込み状況、辞書の件数を表示します。次の単語の予測、キー音、クリップボードの読み取りを切り替えられます。バックアップは学習とプライバシーから開けます。

Vime for Android は、端末内で入力を処理する中・日・英キーボード [Vime](https://github.com/Voltline/Vime) の Android 版クライアントです。iOS 版と同一の入力エンジン（`VimeEngine` の Swift コード：変換・並び替え・誤入力補正・学習・予測）を `libVimeEngine.so` にクロスコンパイルし、JNI 経由で利用しています。中国語入力は [librime](https://github.com/rime/librime)、日本語のかな漢字変換は [azooKey](https://github.com/azooKey/AzooKeyKanaKanjiConverter) を採用し、UI は Jetpack Compose で iOS 版の外観・ジェスチャーに合わせて実装されています。すべての処理は端末内で完結し、ネットワーク権限は一切要求しません。

## 主な機能

### 入力
- **日本語**：ローマ字 QWERTY とかな 12 キー（フリック入力）に対応。`↶` 取り消し、`゛゜小` 濁点・小文字切替、`→` 確定送りキーを装備。
- **中国語**：フルピンインと 9 キーに対応。連文節変換・頭文字入力・左列音節選択（通常画面および展開候補パネル）をサポート。
- **英語入力と誤タップ防止**：`中 / A` キーで英数切替（高速入力時の誤タップ防止 `LanguageSwitchGuard` 付き）、文頭自動大文字・ダブルスペースピリオド対応。上フリックで中日切替。
- **タップ補正・キャリブレーション**：26 キーの中日入力でピンイン／ローマ字の出現確率を用いた隣接キー補正とキー別タッチ位置キャリブレーションを実行。
- **数字キー・ジェスチャー**：テンキー／フル配列切替、編集可能な数字左列記号、文字キー上フリック記号入力、スペース長押し／横スワイプによるカーソル移動。

### 変換・候補・端末内モデル
- **オンデバイス言語モデル**：VimeML 中国語 v2・日本語 v6（各 20M）を軽量 C++17 + ARM64 NEON（block-32 INT8）ランタイムで完全オフライン実行。文脈および送信直後メッセージを考慮した候補再ランキング、中国語連文節生成・校正、次単語予測、日本語かな制約ビーム探索に対応。
- **文節調整と未対応グリフ除外**：展開候補から「短縮／延長／全文」で変換範囲を調整可能。端末フォントで描画できない文字や絵文字を自動除外。
- **ライブ変換・ピンイン検索**：ライブ変換（初期設定オフ）、日本語入力中のピンイン検索、簡体字／繁体字切替（OpenCC）、長押しによる 1 文字選択・学習削除に対応。

### 操作性とコンパニオンアプリ
- **片手モードと高さ調整**：縦画面の左右片手モード（ワンタップで全幅復帰）、キーボード高さ 85%–160% 調整。
- **クリップボード・編集パネル・記号**：24 時間履歴＋ピン留め対応クリップボード（初期設定オフ）、テキスト編集パネル、肌色記憶付き絵文字・記号・顔文字パネル。
- **コンパニオンアプリ**：夜空デザイン、5 言語 UI（簡体字・繁体字・日本語・英語・韓国語）、4 ステップ初回ガイド、対話式入力練習、スキン編集（`.vimeskin` 入出力・ライブプレビュー）、カスタム `.ttf`/`.otf` フォント、ユーザー辞書、学習履歴管理、上フリック／数字左列カスタマイズ、`.vimebackup` 設定バックアップ／復元、プライバシーポリシー全文。

## その他の入力方式と端末対応

双拼 6 方式、五筆、注音、倉頡、速成、粤拼、韓国語の 2 ボル式と天地人、英語と中国語全拼のグライド入力に対応しています。横画面とタブレット向けの配列、キー音と振動のプリセットも利用できます。

[機能比較と確認中の項目（中国語）](../FunctionalParity.md)

## ビルドと開発
Android 9 以上（`arm64-v8a`）、JDK 21、Android SDK（platform 37.1, NDK r30）、Swift 6.4.3、Swift SDK for Android が必要です。

```bash
# VIME_ENGINE_PATH=/path/to/Vime-Engine
# VIME_RESOURCES=/path/to/Resources
python3 scripts/verify_engine.py
export ORG_GRADLE_PROJECT_vimeEngineAar=source
scripts/build_engine.sh
scripts/sync_assets.sh
scripts/install.sh
```

リリース署名は git 管理外の `keystore.properties` または環境変数から読み込みます。ブランチ保護ルールは [Voltline/Vime](https://github.com/Voltline/Vime) と統一されています（デフォルトブランチ：`dev`）。

## プライバシーとライセンス
[GPL-3.0-or-later](../../LICENSE) の下で公開されています。キーボードはネットワークに接続しません。アプリは 1 日 1 回（起動時とバックグラウンドで。新しいバージョンがあれば通知、「Vime について」でオフ可）に GitHub Releases で新しいバージョンを確認し、アプリ内でダウンロードできます。詳細は [プライバシーポリシー](https://github.com/Voltline/Vime/blob/main/Docs/Guides/Privacy.md) をご覧ください。
