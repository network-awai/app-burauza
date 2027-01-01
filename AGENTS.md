# etzhayyim-project-browser — Browser Agent (L2)

**browser.etzhayyim.com** — L2 Browser Agent。JS rendering, stealth anti-bot bypass, darkweb Tor proxy, phishing detection, LLM entity extraction。browserless (Playwright headless Chromium) 統合済み。

## CRITICAL: L2 Browser Agent Role

→ `etzhayyim dodaf tv1 query --id etzhayyim-project-browser-l2-browser-agent-role` / MCP `etzhayyim.dodaf.tv1.query`

## Components

| Component | Path | 役割 |
|---|---|---|
| browserless (provider) | `provider/browserless/` | Headless Chromium proxy (Playwright, stealth anti-bot) |
| crawl-engine (provider) | `provider/crawl-engine/` | HTTP fetcher + browserless renderer |
| frontier (Rust) | `provider/crawler-frontier-rs/` | URL frontier queue |

## Architecture

Single Worker + KotodamaContainer DO (WASM-in-DO)。W Protocol Event Stream で crawl 結果を channel publish。

### Webpage DID Architecture (CRITICAL)

**1 crawled webpage = 1 path-based DID (AT Protocol actor)**。`com-atproto:identity/identity@1.0.0` WIT 経由。

```
did:web:site.etzhayyim.com                        ← primary DID (controller)
  └── did:web:site.etzhayyim.com:page:{urlHash}   ← webpage path-based DID
```

- `DIDCreate("page:"+urlHash, profile)` で冪等登録 (同一 URL → 同一 DID)
- `DIDWrite(did, "com.etzhayyim.apps.crawler.crawlPage", record)` で crawl data を AT Record として永続化
- `ATPost(did, title, embed)` で webpage DID として Bluesky timeline に投稿
- `actor_id` = webpage DID (provenance tracking)
- yoro.etzhayyim.com/profile/{did} で各 webpage が followable/likeable
- re-crawl 時: 同一 DID → DIDWrite で update + ATPost で更新通知
- `ListWebpageDIDs` / `DeactivateWebpageDID` で DID lifecycle 管理

### Darkweb Proxy (Container sidecar)

Darkweb crawling は自前 Container (`darkweb-proxy.etzhayyim.com`) 経由で Tor + headless Chromium を使用。Worker が `kotodama.Send()` で Container HTTP API を呼ぶ hybrid 構成。

```
site.etzhayyim.com (Worker) → POST darkweb-proxy.etzhayyim.com/fetch
  → Tor SOCKS5 (127.0.0.1:9050)
    → Chromium headless (--proxy-server=socks5://...)
      → .onion page HTML + screenshot (base64 PNG)
```

## W Protocol Channels

| Channel | Kind | 用途 |
|---|---|---|
| `crawl-feed` | public (default) | Crawl results + extracted entities |
| `crawl-alerts` | public | Job status changes, anomaly alerts |
| `darkweb-feed` | public | Darkweb crawl results, discovered .onion sites |
| `phishing-alerts` | public | High-confidence phishing site detections with screenshots |

## API (agent tool call style)

### Surface Web

| Method | Description | Tags |
|--------|-------------|------|
| `StartCrawl` | Start a crawl job for a URL | data-collection, crawler, web |
| `CancelCrawl` | Cancel a running crawl job | crawler |
| `FetchPage` | Fetch + parse a single page | data-collection, http, web |
| `LLMExtract` | Extract entities via Murakumo LLM | nlp, extraction, murakumo |
| `SchedulerTick` | Internal: find seeds to crawl | scheduler, internal |
| `RunPending` | Internal: process frontier URLs | worker, internal |
| `SeedBootstrap` | Initialize default seed catalog | crawler, seed |
| `AddSeed` | Add a custom seed URL | crawler, seed |
| `RemoveSeed` | Remove a seed URL | crawler, seed |
| `Chat` | Chat with the crawler agent | crawler, chat |

### Darkweb

| Method | Description | Tags | Approval |
|--------|-------------|------|----------|
| `DarkwebCrawl` | Start darkweb crawl for .onion URLs via Tor | darkweb, tor, threat-intel | DecisionClassB |
| `DarkwebFetch` | Fetch single .onion page with screenshot | darkweb, tor, screenshot | DecisionClassB |
| `DarkwebSeedBootstrap` | Initialize darkweb seed catalog | darkweb, seed | DecisionClassB |
| `DarkwebSchedulerTick` | Internal: darkweb seed scheduler (30min) | scheduler, darkweb | DecisionClassC |

### Webpage DID Management

| Method | Description | Tags |
|--------|-------------|------|
| `ListWebpageDIDs` | List all webpage DIDs controlled by this crawler | crawler, did |
| `DeactivateWebpageDID` | Deactivate a webpage DID | crawler, did |

### Phishing Scoring

| Method | Description | Tags |
|--------|-------------|------|
| `PhishingScore` | Score page for phishing via LLM text analysis | phishing, scoring, murakumo |
| `PhishingScoreScreenshot` | Visual phishing analysis of screenshot via LLM | phishing, visual-analysis, murakumo |

## Queries

`GetStats`, `ListJobs`, `ListResults`, `ListRecentResults`, `SearchResults`, `FrontierStats`, `ListFrontierHosts`, `ListFrontierURLs`, `ListSeeds`, `GetRealtimeSnapshot`, `GetEntityGraph`, `ListDarkwebPages`, `ListPhishingAlerts`, `GetPhishingScore`

## Storage (W Protocol Event Stream)

| Table | PK | 用途 |
|---|---|---|
| `crawl_job` | `id` | Crawl jobs with status/progress (JSON `data` column) |
| `crawl_frontier` | `id` | Frontier URLs with depth/priority |
| `crawl_link` | `id` | Discovered link edges |
| `crawl_banner` | `id` | Server banner observations |
| `crawl_anti_bot` | `id` | Anti-bot detection records |
| `darkweb_page` | `id` | Darkweb page captures |
| `darkweb_seed` | `id` | Darkweb seed catalog (.onion directories) |
| `phishing_score` | `id` | Phishing analysis results |

## SQL Graph Nodes

| Label | Key | 用途 |
|---|---|---|
| `:CrawlJob` | `job_id` | Surface web crawl jobs |
| `:CrawlResult` | `result_id` | Surface web crawl results (`page_did` = webpage DID) |
| `:CrawlPage` | `url_hash` | Surface web page graph (`page_did` = webpage DID) |
| `:CrawlLink` | `source_hash,target_hash` | Surface web link edges |
| `:CrawlBanner` | `banner_id` | Server banner observations |
| `:DarkwebPage` | `url_hash` | Darkweb page captures (onion_url, screenshot_url, tor_exit_node) |
| `:PhishingScore` | `score_id` | Phishing scoring results (phishing_score, brand_impersonated, alert_level) |

## SQL Edges

| Edge | From → To | 意味 |
|---|---|---|
| `DARKWEB_LINK` | `:DarkwebPage` → `:DarkwebPage` | Discovered .onion inter-links |
| `PHISHING_SCORE_FOR` | `:PhishingScore` → `:DarkwebPage`/`:CrawlPage` | Scoring → target page |

## Phishing Scoring Algorithm

Evidence-weighted scoring (yabai pattern):

| Category | Weight | Description |
|---|---|---|
| BrandImpersonation | ×25 | Login form + visual similarity to known brand |
| CredentialHarvesting | ×20 | Password/card/SSN form fields |
| MalwareDistribution | ×18 | Executable DL, crypto miners |
| URLDeception | ×15 | Homograph attack, misleading domain |
| DataExfiltration | ×15 | Hidden form targets, cross-origin submit |
| SSLAnomaly | ×12 | Invalid/self-signed SSL |
| ContentCloning | ×10 | SimHash similarity to legitimate site |
| SocialEngineering | ×10 | Urgency language, fake warnings |
| SuspiciousInfra | ×8 | Bullet-proof hosting indicators |
| DarkwebSpecific | ×5 | Tor hosting, cryptocurrency payment |

`score = min(Σ(severity × confidence × weight), 100)`

| Level | Score | Action |
|---|---|---|
| Low | < 40 | Log only |
| Monitor | ≥ 40 | Watch list |
| High | ≥ 70 | W Protocol alert |
| Critical | ≥ 85 | cross-actor → malak (threat intel) + yabai (risk) |
| Takedown | ≥ 95 | cross-actor → malak law enforcement referral |

## Cross-actor Integration

| Target | Tool | Trigger |
|---|---|---|
| malak.etzhayyim.com (`m4l4k001`) | `CreateThreatActor` | PhishingScore ≥ 85 |
| malak.etzhayyim.com (`m4l4k001`) | `SubmitIntelReport` | PhishingScore ≥ 95 |
| yabai.etzhayyim.com (`y8b41k0x`) | `IngestEvidence` | All high-scoring pages |
| ← malak/yabai | `DarkwebCrawl`/`DarkwebFetch` | Inbound cross-actor crawl request |

## WIT Capability

```wit
package etzhayyim:crawler@1.0.0;
interface crawl-engine {
    start-crawl, fetch-page, llm-extract, get-entity-graph, add-seed
}
interface darkweb-engine {
    darkweb-crawl, darkweb-fetch, phishing-score, list-phishing-alerts
}
```

## App UI (Tauri v3 Android, `network.awai.burauza`)

- Screens live in `src/screens/` (ブラウザ / タブ / ブックマーク / 履歴 / ダウンロード / 設定). They read and write only through the generated SDK (`@burauza/osdk` → `osdk/sdk`) with `@osdk/react` hooks. No `fetch`, no second data model, no copied types. The crawler namespace (`provider/`) has no UI.
- `src/osdk/localEngine.ts` is the on-device adapter (same shape as app-kensaku): it answers the Foundry v2 REST subset in-process from `osdk/runtime.mts` + `osdk/ontology-metadata.json` and persists to `localStorage` (`network.awai.burauza:ontology`).
- Renderer: the OS WebView (Tauri `wry` on Android System WebView), not the kotoba-lang/browser engine. The app's screens are local files in Tauri's own WebView, whose CSP allows no outside connection. Web pages are fetched and shown (the app has the INTERNET permission) in a second, plain WebView without the app's bridge (`PageView.kt`, AWAI-3525). It contacts the sites that the person opens and their parts. Without an open page nothing is contacted.
- Address row (`AddressBar.kt`, AWAI-5135): native views above both WebViews, so a page can neither draw over the row nor read it. It shows the address of the page that is really on the screen (`PageAddress.kt`), never `WebView.getUrl()`, which already names a page that is still loading. Typed text goes through `AddressInput.kt` and then `BrowseUrl.validate`, like a link from another app. What is no address is refused with a reason and sent nowhere: no search engine, no suggestions. There is no way past a certificate error, and `http` pages do not open (`usesCleartextTraffic=false`).
- Esc (AWAI-5178, `EscapeKey.kt`): the page gets it first. If the page does not use it, nothing happens; Android would make Back of it.
- Passkeys (AWAI-5140, `docs/passkeys.md`): WebView's own support, switched on for the WebView of web pages only. No page script and no bridge of our own. Try them with every new WebView before it goes into an image.
- KOTOBA-164: allowing location, camera, microphone or clipboard for a site, and turning on sync for a profile, show the consent dialog first; refusing sends nothing.
- Cross-app jumps go through the Awai Shell / Android explicit intent (`src/osdk/shell.ts`, `AwaiShellPlugin.kt`): search words → 検索 (kensaku `SearchQuery`), finished downloads → 保存 (hozon `File`), profile owner → 連絡先 (renrakusaki `Person`). Other apps are never embedded.
- Tests: `pnpm test` (component tests per screen with synthetic data, plus `test/reachability.test.ts`: every action and Function must be used by the UI). The Kotlin rules have JVM tests (`./gradlew :app:testUniversalDebugUnitTest`); `rules-test` runs the same tests without Tauri and Rust, for the CI. `pnpm --dir osdk run check` stays the ontology gate. CI runs on the Awai-side runner.
- APK: `pnpm build && pnpm tauri android build --apk --debug --target x86_64` (debug signer only, no release signing).
