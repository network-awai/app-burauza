# Passkeys on web pages (AWAI-5140)

A page in Burauza can make a passkey and sign in with it, on a PC alone and without Google services. WebView does the work, and Kagitaba keeps the passkey.

## Who does what

- **WebView** serves `navigator.credentials`. `MainActivity.preparePage` switches that on with `WEB_AUTHENTICATION_SUPPORT_FOR_BROWSER`, for the WebView of web pages only. WebView checks that the passkey belongs to the site whose page asks, names this site to Android, and gives the answer to that page only. There is no script and no bridge of our own.
- **Android** shows the question and passes it to the passkey provider. An app may name a site only with the permission `CREDENTIAL_MANAGER_SET_ORIGIN`. Without the permission, a page that asks would close the app.
- **The provider** (Kagitaba on Awai OS) decides whether it answers, asks for the screen lock and signs. Which provider is used is a setting of Android; Awai OS comes with Kagitaba.

When another page takes the place of the one that asked, or when the page is closed, also because its process died, Burauza closes the question (`PageView.endQuestion`).

Between the page's request and Android's window there is a short moment in which there is nothing to close yet. If the page goes away in it, the question still comes up. It names the site that asked, and no other page gets the answer. If the person confirms it all the same, a passkey is left over that no site knows.

## What a page gets

| Case | Answer |
|---|---|
| The person confirms | the passkey or the signature |
| The person gives up, or the screen lock is not opened | `NotAllowedError` |
| The passkey belongs to another site | `SecurityError` |
| The page is embedded in another site | an error |
| There is no passkey for the site, or no provider | an error |

Suggestions in a form field (`mediation: 'conditional'`) are not offered; WebView answers `false` to `isConditionalMediationAvailable()`.

## With every new WebView

Make a passkey and sign in with it before the new WebView goes into an image. Burauza and the provider both rely on how WebView asks.
