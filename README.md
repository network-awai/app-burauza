# ブラウザ (app-burauza) — React screen

タブ一覧・詳細・設定系UIを生成OSDKクライアント上のReact画面に移行した。 Phase 0 template shape に合わせ、`OsdkProvider`、`OsdkThemeProvider`、`@osdk/react` hooks、`@osdk/react-components` primitives、`@awai/ui/react` adapter を使う。

## Screens and states

- 画面は生成OSDKクライアントの `useOsdkObjects` で読み込み、コンポーネント内でクライアントを再生成しない。
- loading / empty / denied / error / stale / unknown を区別し、未確認状態で 0 を値として表示しない。
- Stories は `src/*.stories.tsx` に置き、Light/Dark × 6状態を単一 awai-os Storybook 用に提供する。
- Actions は `useAction` で VALIDATE_ONLY の VALID receipt を確認してから VALIDATE_AND_EXECUTE を呼ぶ。
- Android host は共有 `awai-system-bars` をコンパイルし、作成時と構成変更時に `SystemBars.applyForUiMode` を呼ぶ。`App.tsx` は `bind_native` を一度適用する。

## Legacy contracts

WebView描画エンジンとcrawler/fetch/parse wasmには触れていない。旧画面は契約参照として残す。

## Develop and test

```console
pnpm install
pnpm run typecheck
pnpm run test:unit
pnpm run build
```
