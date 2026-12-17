# WingRDPad VN

[English](README.md) | [ポータル](https://kakuritu-p.github.io/W2IN-Family/)

LG Wing のセカンド画面でビジュアルノベルを操作しやすくする、WingRDP 用カスタム Input アプリです。進む/オート/バックログ/セーブ/ロード/ESC などの VN 向け操作を、すぐ使える配置で利用できます。

- **こんな用途に**: LG Wing + WingRDP でビジュアルノベル向けの操作パネルをすぐ使いたい方。
- **できること**: VN 操作画面、マウス画面、キー割り当てプリセット、JSON エクスポート/インポート。

## はじめに

- **ダウンロード**: [最新リリース](https://github.com/KAKURITU-P/WingRDPad-VN/releases/latest)
- **直接ダウンロード**: [WingRDPad-VN.apk](https://github.com/KAKURITU-P/WingRDPad-VN/releases/latest/download/WingRDPad-VN.apk)
- **動作環境**: LG Wing（スイベルモード / セカンド画面）+ WingRDP Display
- **ライセンス**: Apache License 2.0

APK を LG Wing にインストールし、WingRDP Display の設定からカスタム Input アプリとして選択/起動してください。

## 概要

WingRDPad VN は WingRDP Display のローカル入力サーバー（`127.0.0.1:3390`）に接続し、改行区切り JSON でキー/マウスイベントを送信します。VN 向けの操作（進む/オート/バックログ/セーブ/ロード/ESC）とマウス画面を提供します。

<img src="docs/images/native-preview.webp" alt="WingRDPad VN のプレビュー" width="320">

*LG Wing セカンド画面向けの VN 専用操作パネル。*

## 主な機能

- **VN操作画面**: 「送り」を大きく配置し、左側に「ESC」「オート」「バックログ」を配置
- **マウス画面**: トラックパッドと下部の左右クリックボタン
- **セーブ／ロード**: 550ms 長押しで確定するホールドボタン（プログレス表示、途中で離すとキャンセル）
- **キー割り当て**: 5アクション × 最大3スロットを設定可能
- **プリセット**: キー割り当てを名前付きプリセットとして保存・切替可能
- **JSON入出力**: 設定とプリセットを JSON でエクスポート／インポート可能
- **言語**: WingRDP Display の表示言語設定（`config.uiLanguage`）を取得して UI 言語を切り替え（日本語端末では日本語、それ以外は英語を既定）

## 互換性

| 項目 | 内容 |
| --- | --- |
| 端末 | LG Wing（セカンド画面 / スイベルモード） |
| ホストアプリ | WingRDP Display（カスタム Input / ローカル TCP 入力チャネル） |
| 接続 | TCP `127.0.0.1:3390`、改行区切り JSON |
| 言語 | 日本語 / 英語（Display の config による） |

## 使い方

1. WingRDPad VN をインストールし、WingRDP Display でカスタム Input アプリに設定します。
2. WingRDP を接続すると、セカンド画面に VN Input が表示されます。
3. VN 操作画面またはマウス画面を使います。セーブ/ロードは 550ms 長押しで確定します。

### 画面と操作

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

### キー割り当て設定



### 設定の保存・エクスポート・インポート



### 言語



## セキュリティと制限

- **ローカル TCP チャネル**: WingRDP Display のローカル入力サーバー（`127.0.0.1:3390`）を使用します。これはローカル互換チャネルであり、認証された公開インターフェースではありません。
- **端末依存**: WingRDP と LG Wing のセカンド画面利用を前提に設計されています。
- **データ取り込み**: 不正な JSON は取り込まず、既存設定を保持します。



## 関連プロジェクト

- [WingRDP](https://github.com/KAKURITU-P/WingRDP)
- [WingRDPad FX](https://github.com/KAKURITU-P/WingRDPad-FX)
- [W2In-Pads](https://github.com/KAKURITU-P/W2In-Pads)（W2IN パッケージ移植）
- [W2IN Family ポータル](https://kakuritu-p.github.io/W2IN-Family/)

## ドキュメントと開発

- [LICENSE](LICENSE)
- 通信仕様の詳細: 本READMEの「通信プロトコル（WingRDP Display 連携）」節

### 通信プロトコル（WingRDP Display 連携）



## ライセンスと帰属

WingRDPad VN は [Apache License 2.0](LICENSE) で公開されています。アプリ内では設定画面の「ライセンス」ボタンから、著作権表示とサードパーティライセンス（WingRDP）の表記を確認できます。

本プロジェクトは、[WingRDP](https://github.com/KAKURITU-P/WingRDP) の Input 実装を基に、プロトコルやデザインとの互換性を保ちながらビジュアルノベル向けに最適化したものです。WingRDP自体も Apache License 2.0 でライセンスされています。ライセンス表記上、WingRDPはサードパーティコンポーネント／サードパーティライセンスとして扱い、`LICENSE` には WingRDPad VN と WingRDP（サードパーティコンポーネント）の両方の著作権表示を含めています。
