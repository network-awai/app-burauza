<!-- Auto-generated from osdk/ontology.mts + osdk/ontology.oac.kotoba. Do not hand-edit. -->
# network-awai/app-burauza — Palantir OSDK & Kotoba OaC

- **Ontology RID**: `ri.ontology.main.ontology.network-awai-app-burauza-v1`
- **Display Name**: Burauza Browsing Ontology
- **Verification State**: `hypothesis`
- **Canonical Interface**: `gov.DomainGovernedArtifact` (zero local interface duplication)
- **Canonical Parent Target**: `oac.SekaiShushuDomain`
- **Cross-Ontology Links (2)**: `burauzaBrowsingOntologyToRepositoryAnchor` -> `gov.RepositoryAnchor`, `burauzaBrowsingOntologyToCanonicalParent` -> `oac.SekaiShushuDomain`
- **Indexed Markdown Artifacts**: 14 (`osdk/docs-manifest.oac.kotoba`)

## Local ObjectTypes (6)
- `BrowsingSession` (PK: `sessionId`) — A single browsing session initiated by the user, containing multiple tabs and navigation history.
- `BrowserTab` (PK: `tabId`) — An individual tab within a browsing session, tracking the current URL and page state.
- `Bookmark` (PK: `bookmarkId`) — A saved bookmark entry pointing to a specific URL with metadata.
- `BookmarkFolder` (PK: `folderId`) — A folder used to organize bookmarks into hierarchical categories.
- `DownloadArtifact` (PK: `downloadId`) — A file download initiated or completed through the browser.
- `BrowsingHistoryEntry` (PK: `historyEntryId`) — A single entry in the user's browsing history recording a page visit.
