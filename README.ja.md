# WingRDPad VN

> 📖 For the English version, please see [README.md](./README.md).

WingRDP用のInputアプリで、LG Wingセカンドスクリーンでのビジュアルノベル（VN）操作に特化しています。

WingRDP Display のローカル入力サーバー（`127.0.0.1:3390`）へ接続し、改行区切り JSON でキーやマウス操作を送信します。

## 主な機能

- **VN操作画面**: 「送り」を大きく配置し、左側に「ESC」「オート」「バックログ」を配置
- **マウス画面**: トラックパッドと下部の左右クリックボタン
- **セーブ／ロード**: 550ms 長押しで確定するホールドボタン（プログレス表示、途中で離すとキャンセル）
- **キー割り当て**: 5アクション × 最大3スロットを設定可能
- **プリセット**: キー割り当てを名前付きプリセットとして保存・切替可能
- **JSON入出力**: 設定とプリセットを JSON でエクスポート／インポート可能
- **言語**: WingRDP Display の表示言語設定（`config.uiLanguage`）を取得して UI 言語を切り替え（日本語端末では日本語、それ以外は英語を既定）

## 画面と操作

### ステータスバー

| 表示 | 意味 |
| --- | --- |
| 緑ドット | WingRDP Display へ接続中 |
| 赤ドット | 切断中、または再接続中 |
| グレードット | 接続中（初期状態） |

ステータスバーには「設定」「セーブ」「ロード」「マウス」のボタンを配置しています。その下段から現在のプリセットを切り替えることができます。

### VN操作画面

| ボタン | 既定の割り当て | 備考 |
| --- | --- | --- |
| 送り | `Enter` | 右側の大きなボタン（配布時の既定プリセット） |
| ESC | `Esc` 固定 | キー割り当て設定の対象外 |
| オート | `A` |  |
| バックログ | `R` | タップで開く。上下フリックで `PageUp` / `PageDown` を1回ずつ送信（このプリセット時） |
| セーブ | `S` | ステータスバーのボタン。550ms長押しで送信 |
| ロード | `L` | ステータスバーのボタン。550ms長押しで送信 |

### マウス画面

| 操作 | 動作 |
| --- | --- |
| 1本指ドラッグ | カーソル移動 |
| 1本指タップ | 左クリック |
| 1本指長押し | 左ボタン押下（ドラッグ可） |
| 2本指タップ | 右クリック |
| 2本指ドラッグ | スクロール |
| 下部左半分を押す | 左クリック（押しっぱなしでドラッグ可） |
| 下部右半分を押す | 右クリック（押しっぱなしでドラッグ可） |

## キー割り当て

「設定」画面では、以下の5アクションに最大3つまで送信内容を設定できます。

- セーブ
- ロード
- オート
- バックログ
- 送り

各スロットはプルダウンで種類を選択します。

| 種類 | 内容 |
| --- | --- |
| なし | 何も送信しない |
| アルファベット・数字 | `A`〜`Z`、`0`〜`9` の1文字（小文字は大文字として扱う） |
| システムキー | Enter、Space、Esc、Tab、Backspace、Delete、F1〜F12、矢印キー、PageUp、PageDown、Home、End、Ctrl、Shift、Alt、マウスクリック、ホイール上／下など |

Ctrl / Shift / Alt などの修飾キーを含む場合は、プロトコル仕様に沿って以下の順序で送信します。

```text
修飾キー down → 通常キー down/up → 修飾キー up
```

## プリセットと JSON 入出力

キー割り当ては名前付きプリセットとして保存できます。

- 設定を変更すると、選択中のプリセットへ自動保存されます
- 「新規」は現在の割り当てを複製して作成します
- 名前変更、削除、切替も可能です（プリセットは最低1つ必要です）
- ステータスバー下段の「プリセット: 現在名」からその場で切り替えられます
- ビルトインプリセットとして「サノバウィッチ」「天神乱漫」「ティンクル☆くるせいだーす」を収録しています
- 配布時の既定プリセットはサノバウィッチの割り当てです（名前は既定/Defaultのまま）

エクスポートでは、クリップボードへコピーするか、保存先を選んで JSON ファイルとして保存できます。エクスポートされる JSON には、選択中プリセットを含むプリセット全体が含まれます。

```json
{
  "app": "WingRDPad-VN",
  "version": 2,
  "activePreset": "既定",
  "presets": {
    "既定": {
      "forward": { "entries": [{ "sc": 28, "ext": false, "mouse": "none" }] },
      "backlog": { "entries": [{ "text": "R" }] },
      "auto": { "entries": [{ "text": "A" }] },
      "save": { "entries": [{ "text": "S" }] },
      "load": { "entries": [{ "text": "L" }] }
    }
  }
}
```

インポート時は、上記形式のプリセット全体を読み込むほか、旧形式である「アクション割り当てのみのフラットな JSON」も読み込めます。既知のアクションが含まれていない JSON は不正として扱われます。

エントリの形式は以下のとおりです。

| 種類 | 例 |
| --- | --- |
| 英数字 | `{ "text": "E" }` |
| システムキー | `{ "sc": 63, "ext": false, "mouse": "none" }` |
| マウス操作 | `{ "sc": 0, "ext": false, "mouse": "wheel_up" }` |

## インストールと使い方

1. [Releases](https://github.com/KAKURITU-P/WingRDPad-VN/releases/tag/V1.0.1) から `WingRDPad-VN.apk` をダウンロードします
2. Android 端末にインストールします
3. WingRDP Display を起動し、RDP セッションを接続します
4. WingRDPad VN を起動します

アプリ起動後、自動で `127.0.0.1:3390` へ接続します。接続できるとステータスバーのドットが緑になります。赤い場合は WingRDP Display 側のサーバーが起動していない、または切断されている可能性があり、自動で再接続を試みます。

## ビルド

### 前提

- JDK 17
- Android SDK 34（`compileSdk` / `targetSdk` は 34、`minSdk` は 28）

Android SDK が自動検出できない環境では、`local.properties` に `sdk.dir` を設定するか、`ANDROID_HOME` を設定してください。

### リリースビルド

Windows（PowerShell）の場合:

```powershell
.\gradlew.bat assembleRelease
```

生成される APK:

```text
build\outputs\apk\release\WingRDPad-VN.apk
```

配布用ビルドは、WingRDP と同じ正規の release 署名鍵で署名されます。署名情報は `local.properties` の `WINGRDP_RELEASE_STORE_FILE`、`WINGRDP_RELEASE_STORE_PASSWORD`、`WINGRDP_RELEASE_KEY_ALIAS`、`WINGRDP_RELEASE_KEY_PASSWORD` から読み込まれます（`local.properties` は Git 管理対象外です）。署名情報が設定されていない環境では、誤って debug 署名で配布しないよう `assembleRelease` は失敗します。開発用の `assembleDebug` は従来どおり debug 署名です。

## 接続プロトコル

WingRDP Display のローカル入力サーバーへ TCP 接続し、改行区切りの JSON を送信します。

接続先: `127.0.0.1:3390`

主なイベント:

| 種類 | 例 |
| --- | --- |
| hello | `{"t":"hello","app":"wingrdpad-vn","v":1,"displayTouch":true}` |
| key | `{"t":"key","sc":18,"down":true,"c":0,"s":0,"a":0,"w":0,"e":0}` |
| mouse | `{"t":"mouse","dx":10,"dy":-4}` |
| tap | `{"t":"tap","btn":"left"}` |
| btn | `{"t":"btn","btn":"right","down":true}` |
| scroll | `{"t":"scroll","dx":0,"dy":120}` |
| config（受信） | `{"t":"config","v":1,"uiLanguage":"ja","keyboardLayout":"","theme":"","cursorSpeed":1.0,"scrollSpeed":1.0,"naturalScroll":false,"scrollInertia":false}` |

カーソル／スクロール速度と自然スクロールは `config` から適用します。`scrollInertia` は現在のVNトラックパッドでは未使用です。

## ディレクトリ構成

```text
src/main/java/com/kakuritu/wingrdpad/vn/
├── MainActivity.kt        UI構築、モード切替、キー送信、プリセット管理
├── SettingsScreen.kt      設定画面、スロットUI、JSON入出力の呼び出し
├── MousePadView.kt        トラックパッドと下部クリックボタン
├── HoldProgressButton.kt  550ms長押しボタン
├── VnActionButton.kt      VN用アクションボタン
├── BacklogButton.kt       バックログボタン（タップ／スワイプ）
├── ConnectionDot.kt       接続状態ドット
├── LocaleHelper.kt        WingRDP Displayから受けたUI言語の適用
├── PadClient.kt           WingRDP DisplayへのTCP接続と自動再接続
├── EventJson.kt           送信イベントJSONの生成
├── KeyMapping.kt          キー割り当てモデルと既定値
└── KeyCatalog.kt          選択可能なキー一覧
```

## 姉妹プロジェクト

WingRDPad VN（Vol.1）は、親プロジェクトである [WingRDP](https://github.com/KAKURITU-P/WingRDP) の子プロジェクトです。WingRDPはDisplayアプリと公式Inputアプリを一緒にリリースし、入力プロトコル／`config` を定義します。本アプリはそれにTCPで接続するビジュアルノベル専用カスタムInputです。

姉妹プロジェクトには、自由に配置をカスタマイズできる汎用パッド [WingRDPad FX](https://github.com/KAKURITU-P/WingRDPad-FX)（Vol.2 / FLX UI）があります。どちらのカスタムInputもWingRDP本体のリリースとは独立して開発・リリースされますが、配布ビルドの署名鍵はWingRDPと同じ正規鍵を共用しています。

## ライセンス

WingRDPad VN は [Apache License 2.0](LICENSE) で公開されています。アプリ内では設定画面の「ライセンス」ボタンから、著作権表示とサードパーティライセンス（WingRDP）の表記を確認できます。

本プロジェクトは、[WingRDP](https://github.com/KAKURITU-P/WingRDP) の Input 実装を基に、プロトコルやデザインとの互換性を保ちながらビジュアルノベル向けに最適化したものです。WingRDP自体も Apache License 2.0 でライセンスされています。ライセンス表記上、WingRDPはサードパーティコンポーネント／サードパーティライセンスとして扱い、`LICENSE` には WingRDPad VN と WingRDP（サードパーティコンポーネント）の両方の著作権表示を含めています。

## 注意事項

- 本アプリ単体では動作しません。WingRDP Display 側でローカル入力サーバーが起動している必要があります。
- LG Wing のセカンドスクリーンでの利用を想定したレイアウトです。
- 公開ビルドは WingRDP と同じ正規鍵で署名しています。以前の debug 署名版を入れている端末では、上書き更新できず一度アンインストールが必要です。
- 操作ボタンの横アクセントバーは削除しました。
