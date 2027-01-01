# Feature map | خريطة وظائف التطبيق

| Area | Main source | Responsibility |
|---|---|---|
| Home and navigation | `HomeActivity.kt` | Main screen, editor entry points, status/update checks |
| Sunplus editor UI | `MainActivity.kt` | File selection, channel operations, save review |
| DB15 codec | `SunplusCodec.kt` | DB15 parsing, channel edits, validation and serialization |
| Arabic handling | `ArabicShaper.kt` | Arabic byte decoding and display shaping |
| Channel rows | `ChannelAdapter.kt` | Channel list presentation |
| Fast scrolling | `FastScrollerView.kt` | Fast list navigation |
| M3U/M3U8 UI | `M3uEditorActivity.kt` | Playlist editing screen |
| M3U/M3U8 engine | `M3uEngine.kt` | Playlist parsing and output |
| Public service client | `EshraPublicServiceApi.kt` | Existing status, messages and update requests |
| Messages and updates | `MessagesUpdatesActivity.kt` | Update/message presentation |
| APK installer handoff | `UpdateInstaller.kt` | DownloadManager and Android package installer |

## Supported formats

- Sunplus DB15 channel database in supported BIN/ABS files.
- M3U and M3U8 playlists.
- DB15S editing is not enabled for safe writes in the current application UI.

This map describes the source layout; it is not a guarantee that every receiver firmware variant or every playlist dialect is supported.
