## v6.2.40 (Version Code 68)
- Restored independent RecyclerView scrolling for the channel list.
- Added an expandable/collapsible editing-tools panel.
- Removed outer NestedScrollView paging so RecyclerView can recycle rows in a bounded viewport.
- Kept the existing APK download and Android package-installer flow.

# SAT Studio v6.2.39 — 2027-01-01

- Fixed large-list freeze using incremental 80-channel batches within the single page scroll.
- Updated Android version to 6.2.39 (versionCode 67).

# Changelog

## v6.2.37 (versionCode 65)
- Reworked channel cards into a responsive two-level layout so Arabic channel names receive more width on phones.
- Moved channel actions into a dedicated row to prevent controls from squeezing or splitting channel names.
- Improved RTL text alignment and adaptive typography for narrow phones, regular phones, and tablets.
- Reduced the editing-tool grid density on phones while keeping all tools available.
- Preserved the existing DB15/DB15S and M3U/M3U8 processing logic.

## 6.2.36 (versionCode 64)
- Temporary visible product name: SAT Studio.
- Preserved application ID `com.sunplus.editor`.
- Kept M3U/M3U8 editor source unchanged.
- Retained existing in-app update checks and installer flow.
- Added a direct-source GitHub Actions signed Release workflow.
- Added Arabic and English project documentation.

## 6.2.35 (versionCode 63)
- Existing M3U8 icon and playlist editor improvements.
- Batched playlist rendering fix is present in the current repository history.

## v6.2.38 (versionCode 66)
- Unified mobile scrolling so the full editor page, satellite selector, and channel list move together.
