---
version: alpha
name: QueueLens AI
description: Proposed Android Views design for checking nearby waits and counting people with the on-device Scanner.
colors:
  primary: "#1D4ED8"
  on-primary: "#FFFFFF"
  primary-container: "#DBEAFE"
  on-primary-container: "#1E3A8A"
  background: "#F5F8FC"
  surface: "#FFFFFF"
  on-surface: "#0F172A"
  on-surface-variant: "#475569"
  outline: "#64748B"
  outline-variant: "#DFE7F1"
  scanner-background: "#080F1D"
  scanner-surface: "#111E33"
  scanner-on-surface: "#F8FAFC"
  scanner-secondary: "#CBD5E1"
  scanner-accent: "#93C5FD"
  error: "#B91C1C"
---

# QueueLens AI · Android design proposal

**Clear Blue approved · Coffee Cream under review · Implementation paused** · `feat/ui-redesign` at `7a97413` · Kotlin, Views, XML, Material Components

**Recommendation for review · Direction C, Coffee Cream Minimalism.** Keep Clear Blue’s emphasis on waiting time and freshness. Use warm neutrals for everyday tasks and reserve Mint for people detected in the dark Scanner. Section 2 compares the two directions and sketches four screens. The approved Clear Blue palette remains in the front matter until a decision is made.

This document proposes future UI work only. All values, layouts and examples below are proposals unless identified as observations. The examples use illustrative data. Approval covers the visual direction and implementation sequence separately from any product or data-policy change.

## 1. Checkpoint audit

Reviewed the manifest, day and night themes, layout variants, selectors, navigation, window inset helpers, screen bindings, result paths and existing tests. Prior Pixel 7 captures in `app/build/` helped check the visual hierarchy across forms, OTP, Gallery, Nearby, Profile and the landscape result. These are earlier captures, some using fixtures. They do not establish the current runtime state. When a capture and source differ, the checkpoint code takes precedence. No app was built, installed or run during this review.

| Area | Evidence at the checkpoint | Proposed priority |
| --- | --- | --- |
| Theme | The manifest selects `Theme.Material3.DayNight.NoActionBar` directly. The project theme shells are unused, `values/colors.xml` contains black and white, and the 16 layout files including landscape contain 136 literal hex color occurrences. Two app blues coexist with default purple controls. | High · connect the app theme and replace literals by role, one surface at a time. |
| Authentication | Login and Register use raised white cards and blue actions. Recovery and reset/OTP use a different form composition and default Material tint. Provider action outlines, field rhythm and headings vary. | Medium · one scrollable form structure with consistent actions and error placement. |
| Navigation | All items use the same icon tint and the same label color in `activity_main.xml`. The default active indicator supplies much of the visual distinction. | High · use checked-state selectors, a tonal brand indicator and an accessible selected state. |
| Nearby | The location name is 17sp, the wait just 15sp. Service speed competes with the current observation. The history action has little visual signposting. The initial empty list and transient errors can resemble a genuine empty search. | High · put wait and freshness together, then supporting facts. Distinguish loading, empty and failed requests. |
| Crowd level | `FormatUtils.kt` supplies literal foregrounds. On white the current green `#16A34A` and amber `#D97706` give approximately 3.30∶1 and 3.19∶1. | High · switch small labels to stronger text on a tinted surface and retain a text description. |
| Scanner | Dark preview, multiple rows of utilities, pale Material controls, inference text and a bright white count panel compete with the image. The existing source switch, separate counts and landscape side controls are useful. | High · make the image and confirmed count dominant. Keep the controls reachable and the preview transform intact. |
| Results | The live confirmation sheet uses a prominent green action and several equally weighted facts. The active wait dialog, history and photo estimate use different hierarchies. | High · show the result type, time, counter and confirmed count in a predictable order. Reserve green for a status. |
| Profile | Summary, statistics, technical server/model information and a red outlined logout action have similar emphasis. | Medium · put identity first and keep technical information and sign-out secondary. |
| System UI | `ScreenInsets.kt`, `MainActivity.configureTabInsets` and Scanner already divide inset responsibilities. The tab icon appearance assumes light non-Scanner surfaces. A new dark palette or a second padding listener could break this. | High · preserve ownership and test actual surface contrast at each transition. |

**Keep the improvements already present.** Stale reports are suppressed in the adapter, zero-sample averages are hidden, Gallery has an explicit no-report message, and an unmatched embedding leads directly to manual counter selection. The previous status-bar defects are regression scenarios. This audit does not assert they are still reproducible.

### How the references informed this proposal

The following materials were read locally. No third-party scripts or generators were run.

| Local source | Decision for QueueLens |
| --- | --- |
| `.agents/skills/ui-ux-pro-max/SKILL.md` and its app interface guidance, plus `ui-ux-pro-max-skill/src/ui-ux-pro-max/data/stacks/jetpack-compose.csv` | Use Android-sized touch areas, explicit UI states and predictable focus. Apply these principles to the existing Views stack. |
| `.agents/skills/design-system/SKILL.md` and `references/token-architecture.md` | Map palette values to semantic roles, then to widget styles. A single role can change across light and dark contexts. |
| `design.md/docs/spec.md` | Keep a compact machine-readable color summary plus human decisions. Android dimensions remain in dp and sp below. |
| `awesome-design-md/design-md/wise/DESIGN.md`, `uber/DESIGN.md` and `linear.app/DESIGN.md` | Borrow the number hierarchy, restrained primary action and closely spaced dark surface tones respectively. Keep QueueLens branding and native navigation. |
| `taste-skill/skills/taste-skill/SKILL.md` | Align gutters and lead with actual product information. Omit decorative hero images, glass effects and hover-dependent interactions. |

The four reference repositories are under `D:\QueueLensProject\QueueLens-Design-Skills`. The local skill paths are relative to the shared repository root.

## 2. Three design directions

### A · Clear Blue — approved baseline

A pale blue-gray canvas, separate white cards and a single strong blue action. A large wait number anchors each fresh card. Its age sits in the same group. On Scanner, deep navy surfaces frame the image and a light blue selection identifies the source. Forms are calm and spacious. The app uses the same type scale throughout.

```text
Hàng chờ lân cận
  1 km    3 km    [5 km]    10 km

┌──────────────────────────────────┐
│ Quầy A                         › │
│ Điểm dịch vụ · Cách 350 m        │
│                                  │
│ 6 phút                  Vừa phải │
│ 5 người · Cập nhật 2 phút trước  │
│ Xem lịch sử                      │
└──────────────────────────────────┘
┌──────────────────────────────────┐
│ Quầy B                         › │
│ Dữ liệu đã cũ                    │
│ Lần cuối 141 phút trước          │
└──────────────────────────────────┘
```

**Strength** · Clear reading order for first-time visitors, long Vietnamese names and varying data quality. **Cost** · Fewer counters fit in the first viewport. Keep secondary details compact and avoid nested cards.

### B · Compact List

A white directory with shared column alignment, fine dividers and right-aligned time values. Blue marks the active filter and selection. A compact navy Scanner toolbar and a horizontal count strip prioritize the image. Profile uses settings rows. Forms use flat, left-aligned headings. Results favor a short summary table.

```text
Hàng chờ lân cận             5 km ▾
Quầy A                       6 phút
350 m · 5 người          2 phút trước
────────────────────────────────────
Quầy B                   Dữ liệu cũ
600 m                  141 phút trước
────────────────────────────────────
Quầy C                      12 phút
850 m · 9 người          Vừa cập nhật
```

**Strength** · More locations per viewport and faster cross-row comparison for frequent users. **Cost** · Long labels, stale explanations and large fonts force frequent column breaks. A compact count strip leaves less space for correction controls. Retain the same filters and actions if this direction is chosen.

### C · Coffee Cream Minimalism — recommended for review

Warm Cream frames the app. White marks the places where people read a result or enter information. Espresso draws the eye to the wait, the selected destination and the next action. On Scanner, a dark surround recedes behind the image and Mint traces each detected person. The warmth comes from color, type and space. Keep the QueueLens name and simple service, location, clock and camera icons. Leave out cups, beans, hand lettering, textures and café-specific language.

#### Clear Blue and Coffee Cream compared

| Decision | A · Clear Blue | C · Coffee Cream Minimalism |
| --- | --- | --- |
| First impression | Familiar blue-and-white service app, close to today’s branding | Warmer identity shared by public services, retail and campus counters |
| Finding a wait | A blue action stands apart from dark numbers on cool white cards | A large Espresso duration anchors the card. A smaller underlined history link and chevron distinguish interaction from data. |
| Trust and freshness | Blue selection is visually separate from amber crowd labels | Espresso selection stays distinct if Caramel is kept away from status messages. A clock and explicit wording identify stale information. |
| Scanner | Navy controls with pale blue selection | Dark Roast controls with a cream selection. Mint is reserved for detections, so active tools and results are easy to distinguish. |
| Forms and account | A raised white panel groups fields | A quieter cream page groups fields by spacing. White inputs and one solid Espresso action carry the hierarchy. |
| Accessibility risk | Pale outlines need darker functional states | White and Cream are only 1.07∶1 apart. Essential controls require stronger boundaries. Caramel is too light for small text on either surface. |
| Adoption cost | More existing blue assets can be reused | Same Kotlin/XML structure. Requires a warm night palette and checks for leftover blue tints, provider marks and overlay visibility. |

**Recommendation.** I would choose C for QueueLens AI. It keeps the strongest part of A, a prominent wait next to its age, and gives the app a recognizable identity across very different services. On Scanner, reserving Mint for detected people should help users distinguish boxes from the selected mode and scan region. A remains the lower-risk choice for continuity with the current branding. The preference for C is a design judgment pending a side-by-side review.

#### Four proposed layouts

The sketches show content order with illustrative data. Square brackets represent controls. All four use the shared type scale and system inset rules in sections 3 and 4.

**Nearby · Hàng chờ lân cận**

```text
Hàng chờ lân cận                    2 quầy
  1 km     3 km     [✓ 5 km]     10 km

  Quầy tiếp nhận hồ sơ                   ›
  Dịch vụ hành chính · Cách 350 m

  6 phút                          Vừa phải
  5 người · Cập nhật 2 phút trước
  Xem lịch sử

  Quầy thanh toán                        ›
  Cách 600 m
  ◷ Dữ liệu đã cũ
  Lần cuối 141 phút trước
  Xem lịch sử
```

Use separate white cards with a 1dp Oat border, 16dp padding and no elevation. The name starts the reading order. Set “6 phút” in 32/40sp bold Espresso, then place the count and age 4dp below in 14/20sp secondary text. Reserve the tinted badge for a fresh crowd label. When data is stale, replace the metric group with a clock and text, leaving the card tappable. Let the badge move below long waits at large font scales. The checked radius uses white on Espresso. Loading and retry use the same content column.

**Scanner · Camera trực tiếp**

```text
[✓ Camera trực tiếp]  [ Phân tích ảnh ]
[ Vùng quét ]   [ Ngưỡng 0.15 ]   [ Đặt lại ]

             ┌ Người 86% ──┐
             │             │
             └─────────────┘

 AI phát hiện             Đã xác nhận
      5                    [−] 5 [+]
                            [Theo AI]
 [ Chốt & Dự đoán thời gian chờ ]
```

Use Dark Roast behind the toolbar, count panel and navigation, with the image left in its original colors. Select the source with a Cream fill, Dark Roast text and a check. Use Cream for the primary action. A solid Mint box with a dark outer stroke and a Mint-on-Roast confidence label stays distinguishable on bright and dark scenes. Use a dashed Cream ROI with dark edging and square handles to separate it from person boxes. Keep overlays aligned with the existing image transform. In landscape, keep the scrollable side controls. In photo mode, use the Gallery layout in section 4 with the same colors, visible no-report notice and photo-only actions.

**Profile · Tài khoản cá nhân**

```text
Tài khoản cá nhân

 (QL)   Nguyễn An
        Email và ngày tham gia

 Đóng góp của bạn
  12                    3
  Lượt quét đã gửi      Phản hồi thực tế

 Cấu hình hệ thống
 Mô hình AI                     …
 Máy chủ API                    …

 [ Đăng xuất ]
```

Set the identity directly on Cream, with Espresso initials on an Oat circle. Place the two real contribution values in one white panel with a single Oat divider. Stack the values on narrow screens. Keep configuration in plain rows below, allowing long values to wrap. Keep logout separate in the error color. Display the existing user data in the app and use placeholders for review captures.

**Login · Đăng nhập**

```text
 QueueLens AI

 Đăng nhập
 Xem hàng chờ và thời gian chờ dự kiến.

 [ Email                              ]
 [ Mật khẩu                       ◉   ]
                         Quên mật khẩu?
 [             Đăng nhập              ]

 [       Đăng nhập với Google         ]
 [       Đăng nhập với Facebook       ]

 Chưa có tài khoản?  Đăng ký ngay
```

Use a compact Espresso wordmark and a left-aligned title on Cream. White fields have persistent labels, a dark outline and an Espresso focus stroke. Keep 16dp between inputs and 24dp before the provider group. Use white text on the filled Espresso button. Preserve official provider marks, labels and order. Keep the recovery and registration links underlined. Center the form column up to 440dp and let it scroll with the keyboard open. Apply the same structure to Register, recovery and OTP.

#### How to decide before rollout

At the first approved prototype review, use identical content, screen sizes and font scales for A and C. Ask readers to identify the freshest wait, distinguish a person box from the ROI, and explain what happens after correcting a photo count. Include a public-service counter and a retail counter. Check whether the visual identity suggests either venue is unsupported. Favor C if both designs communicate freshness and photo safety equally well and the warm styling works for both venues. Keep A if the warm palette makes actions or statuses harder to distinguish.

## 3. Visual system

### Direction C · Palette and contrast

The nine requested colors map to the following roles. Keep the approved Clear Blue values in the front matter as the baseline until a new direction is approved. For implementation, map the chosen palette to the same Material attributes and XML widget styles in section 5. No parallel layout tree or Kotlin theme switch is needed.

| Color | Role and measured contrast | Component guidance |
| --- | --- | --- |
| Warm Cream `#FAF7F2` | App background · 14.71∶1 with primary text | Main pages and light system bar backdrop. Use dark bar icons. |
| Pure White `#FFFFFF` | Card and input surface · 15.72∶1 with primary text | Results, grouped metrics, fields and light navigation. Keep shadows minimal. |
| Oat Beige `#E8DED4` | Borders and dividers · 1.33∶1 on White | Decorative rules and card outlines only. Use Espresso text on an Oat navigation indicator, 7.60∶1. |
| Espresso Brown `#5B3A29` | Brand primary · 10.09∶1 with White and 9.44∶1 with Cream | Wait value, filled actions, checked filters, underlined links and focus rings. |
| Caramel `#A67C52` | Secondary accent · 3.73∶1 on White and 3.49∶1 on Cream | Occasional decorative accents or supporting icons on those light surfaces. Avoid small labels, white button text, Oat backgrounds and queue warnings. |
| Primary text `#2B211B` | Main text · 15.72∶1 on White | Titles, names, form values and body copy. |
| Secondary text `#6B6259` | Supporting text · 5.97∶1 on White and 5.59∶1 on Cream | Age, distance, secondary navigation labels and functional outlines. |
| Dark Roast `#211A17` | Scanner surround · 16.04∶1 with Cream | Persistent dark control surfaces, system bar scrim and label backing. Use light bar icons over Roast. |
| Mint `#78DFC1` | Person detection · 10.72∶1 on Dark Roast, only 1.60∶1 on White | Use a dark outer stroke around Mint lines and solid Dark Roast label backing. Test against changing imagery. |

**Status meanings.** Retain the green, amber and red text/background pairs in the Clear Blue table below for both directions in light mode. Use the existing crowd labels and reserve the neutral clock plus secondary text for stale data. Pair missing data with an explicit explanation. Keep Mint exclusive to detections and Caramel out of crowd badges. Use a distinct error message and recovery action for a failed request.

**Typography and spacing.** Keep the shared Android sans scale below with natural letter spacing for Vietnamese. Let the 32sp bold duration and 24sp title establish the hierarchy. Use 20dp page gutters, 16dp on compact widths, 12dp card gaps and 24dp section breaks. Prefer a single white group for related facts. Use flat rows for secondary settings and history.

**Night and system UI.** Use Dark Roast as the night canvas, `#2B211B` as a raised surface, Cream for primary text and Oat for supporting text. Invert the main action to Cream with Dark Roast text. Keep each status label readable on its own opaque tint. Use a Cream indicator with dark selected text on dark navigation. Re-evaluate icon brightness at the top and bottom independently when changing tabs. Follow section 4’s single inset owner per surface, 8–12dp additional top gap, cutout clearance and keyboard handling. Retain 48dp targets and scroll before compressing text.

### Direction A · Clear Blue baseline

The front matter records Direction A. XML resources will become the implementation source of truth after approval. Avoid applying runtime wallpaper colors to the brand or model overlays.

| Role | Foreground on background | Use |
| --- | --- | --- |
| Primary | White on `#1D4ED8` · 6.70∶1 | Principal action, focused field stroke, selected controls |
| Selected | `#1E3A8A` on `#DBEAFE` | Navigation indicator, selected filter, tonal secondary emphasis |
| Content | `#0F172A` and `#475569` on white | Titles, values and supporting text. Secondary text gives 7.58∶1. |
| Boundaries | `#64748B` for essential outlines, `#DFE7F1` for decorative dividers | Distinguish input boundaries from decorative separators |
| Low / moderate / high crowd | `#166534` on `#DCFCE7`, `#92400E` on `#FEF3C7`, `#991B1B` on `#FEE2E2` | Text and tint together. Each pair exceeds 6∶1. Preserve the existing crowd labels and classifications. |
| Unknown / stale | `#475569` on `#F1F5F9` | Neutral explanation with a timestamp when available |
| Scanner | `#F8FAFC` and `#CBD5E1` on `#111E33` over a `#080F1D` backdrop | Toolbar, count controls, solid label backing and image letterboxing |
| Scanner selection | `#0F172A` on `#93C5FD` · 9.90∶1 | Active source and primary Scanner action |
| Error / destructive | `#B91C1C` on white | Error text, field guidance and logout text. Use separate wording and icons for each. |

Ratios above are computed for solid color pairs. Recheck rendered states, alpha overlays and disabled controls on device. Target at least 4.5∶1 for normal text, 3∶1 for large text and 3∶1 for meaningful controls and graphics. Use opaque backing for labels over photos. No state relies on color alone.

Keep DayNight support. Light is the blue-and-white reference. In night mode use the navy background and surface roles, light text, pale blue primary with dark foreground, and dark blue selected surfaces with pale labels. Define explicit night roles for outlines, errors and badges. Scanner stays dark in both modes. Resolve bar icon appearance from the surface touching each bar, including the navigation surface below Scanner.

### Shared type, spacing and shape

Use the Android system sans family with Vietnamese coverage and native font scaling. Use medium weight for labels, bold for key values, regular for body text. Keep diacritics visible. Values and units travel together. Use tabular numbers when supported for changing counts and timers.

| Proposed TextAppearance | Size / line height | Application |
| --- | --- | --- |
| `QueueLens.Metric` | 32 / 40sp bold | Wait, confirmed count, elapsed time |
| `QueueLens.ScreenTitle` | 24 / 32sp bold | Screen and form titles |
| `QueueLens.SectionTitle` | 18 / 26sp medium | Counter names, sheet titles, section headers |
| `QueueLens.Body` | 16 / 24sp regular | Form input and explanations |
| `QueueLens.Action` | 14 / 20sp medium | Buttons, filters, source selector |
| `QueueLens.Supporting` | 14 / 20sp regular | Distance, freshness, AI count caption |
| `QueueLens.Caption` | 12 / 16sp medium | Navigation labels and compact image annotations only |

- Build from 4dp increments. Use 8dp between related elements, 12dp between cards, 16dp internal padding, 20dp normal outer gutters and 24dp between sections. Use 16dp outer gutters on compact widths. Center forms up to 440dp wide. Keep the Scanner canvas full width.
- Use 16dp card corners, 12dp fields and buttons, 24dp sheet top corners. Use one thin border or low elevation for separation. Avoid stacked shadows, extra containers and visual effects over photos.
- Use a 52dp minimum primary button height, 48dp minimum interactive area and 8dp separation between independent adjacent targets. Let content grow. A 24dp icon sits inside a larger target. Provide meaningful descriptions for icon-only actions. Keep provider marks intact.
- Give each task one filled primary action, outlined or tonal alternatives and text actions for cancellation or reset. Provide pressed, focused, checked, disabled, in-progress and error states where applicable. Keep dimensions stable during loading.
- Prefer native ripple and short fades for state changes, respecting disabled animations. Never animate detection coordinates or delay a camera result for decoration. Keep TalkBack announcements to meaningful state changes and manual actions.

## 4. Screen specifications

### Main navigation and system bars

Keep the current start destination and order **Quét hàng chờ · Lân cận · Cá nhân**. Use the existing three vectors with consistent 24dp optical weight, checked icon and label selectors, a tonal indicator and an always-visible label. Preserve item IDs, reselection behavior and the transition to Nearby after a live workflow. Test the longest label at compact widths before considering any copy change.

| Surface | Sole inset owner and expected result |
| --- | --- |
| Nearby and Profile | Keep `configureTabInsets` applying `applyScreenInsets(aboveBottomBar = true)` to the fragment root. Add a single 8–12dp design gap before the title inside that root. No second top inset on the activity container or header. |
| Scanner | Draw the preview and overlay edge to edge in their existing shared viewport. Apply status bar and cutout safety to `safeControls` only, including left and right in landscape. Use a dark backdrop behind light status icons and 8–12dp before the source switch. |
| Bottom navigation | Keep the Material navigation view responsible for its system bottom inset. Size the fragment above it. Match system navigation icons to the actual bar surface. Avoid another gesture inset inside the fragment. |
| Standalone auth forms | Retain `setFormContent`, the original padding, scrollable viewport and `adjustResize`. The host uses the greater of the keyboard and safe bottom insets. Keep the focused field, error and next action reachable by scrolling. Preserve current orientation declarations. |
| Sheets and dialogs | Check their own window and Material behavior first. Apply only missing protection to the sheet content. Keep the last action reachable above the navigation bar and keyboard. Allow short screens to scroll. |

Read insets from `WindowInsetsCompat` system bars and display cutouts, with IME handled separately. Never assume a device-specific bar height. Reapplying insets must start from original padding. Verify icon contrast after returning from the picker, switching tabs, changing theme and rotating. In night mode replace hardcoded light-surface assumptions with surface-aware icon choices during the theme phase.

### Nearby and history

1. Keep **Hàng chờ lân cận**, the result count and the 1, 3, 5 and 10 km single-choice radius filters. Keep 5 km as the default. Scroll the filter row horizontally if necessary. Expose its checked state.
2. Each card opens the existing history sheet. Use a full-width name, then category and distance. Pair the dominant wait with the crowd label. Place people and freshness immediately below. Give the entire card one accessible click action named “Xem lịch sử” with the counter name. Avoid duplicate focus stops for the chevron.
3. Present service speed as secondary information only when `sampleCount > 0`. Keep long names and timestamps readable by stacking rows before clipping. Do not display a map pin or distance as proof of counter identity.
4. In history, lead with the counter name, list timestamped observations in the existing order, align count and wait, and keep older observations visibly historical. Show a dedicated empty history state.

| Existing response state | Display | Suppress |
| --- | --- | --- |
| Fresh with valid age | Formatted wait, people, crowd level, “Vừa cập nhật” or “Cập nhật 2 phút trước” | No invented greater-than-zero minimum. A genuine fresh zero may say “Không cần chờ”. |
| `latest_status.is_stale = true` | “Dữ liệu đã cũ” and “Lần cuối 141 phút trước” when age is available | Current wait, people and crowd badge |
| Missing freshness flag or invalid age on an otherwise available report | “Chưa có dữ liệu mới” | All current metrics |
| No report | “Chưa có dữ liệu quét tại quầy này” and history access | All current metrics |

Keep the server’s freshness decision and the current Kotlin handling in `NearbyLocationAdapter.kt`. No new timer or client-side threshold. A previously fetched list during a failed refresh needs a visible refresh warning. Keep server-reported ages tied to that last successful fetch. The emulator’s location is a search origin, never independent evidence that a counter is verified.

### Scanner and photo analysis

```text
[ Camera trực tiếp ] [ Phân tích ảnh ✓ ]
Ảnh tĩnh · Không gửi báo cáo       Đổi ảnh
Toàn ảnh       Ngưỡng 0.15       Đặt lại

              image / ROI
         ┌─ Người 61% ───┐
         │               │
         └───────────────┘

AI phát hiện             Đã xác nhận
     5                    [−] 4 [+]
                           Theo AI
[ Phân tích quầy ]
[ Xem dự đoán tham khảo ]
```

The illustration shows an intentional manual correction. The selected control uses a tonal fill and selected semantics. In Camera mode the lower actions are replaced by the existing live action. In Gallery, emphasize the reference estimate when available and keep counter analysis secondary. Neither path should require a successful model match for manual selection.

- **Top** · Keep two large source targets in a dedicated row. Visually group image replacement, threshold, whole-image/ROI mode and reset below. Maintain access to all current threshold choices and the default 0.15. De-emphasize timing diagnostics. Show region count versus total when a region is active. Explain what reset affects.
- **Image** · Keep the existing CameraX crop and photo fit transforms. Draw labels such as “Người 61%” with a strong outline or opaque backing, clamp them to the visible image and avoid repeated overlapping labels. Preserve the same score, boxes and ROI inclusion rule. A person label makes no claim of queue membership.
- **Count controls** · Place the quieter AI value beside the larger confirmed value on a dark surface. Expose “Giảm số người”, “Tăng số người” and “Theo AI” with clear enabled states. Disable decrement at zero. Preserve corrections through dialogs, canceled replacement and supported rotation, until the image, ROI or analysis session changes. Do not overwrite a correction when an asynchronous result arrives.
- **Short screens** · Retain the landscape scrolling side panel. On narrow portrait screens stack count groups or action labels as needed. Keep controls outside the usable ROI interaction area. Verify image bounds, drag handles and labels after every resize. Provide an accessible whole-image/reset alternative to a precise drag.
- **Trust boundary** · A selected photo replaces the camera scene. “Ảnh tĩnh · Không gửi báo cáo” stays visible. Only a fresh live frame may enable live submission after switching back. Ignore stale callbacks from a previous source. Camera permission denial leaves photo selection accessible.

**Counter identification.** A successful embedding alone gives no identity or confidence. Keep “Chưa xác định được quầy” and the explanation “Ảnh đã được phân tích thành công. Chưa có ảnh tham chiếu phù hợp để nhận diện quầy.” Offer “Đóng” and “Chọn quầy”. The latter goes straight to “Chọn đúng quầy trong ảnh” with distance labels, no default selection and an initially disabled “Xác nhận quầy”. GPS finds nearby candidates only. Preserve the selected photo and confirmed count through cancellation, permission handling and selection. A failed extraction has its own retry guidance. Show a match or score only if supported by real reference data.

### Results and waiting

| Context | Hierarchy and actions |
| --- | --- |
| Live confirmation sheet | Counter and matching basis, “Thời gian chờ dự kiến”, prominent duration, confirmed people and crowd level. Keep the existing explicit confirmation/start action, secondary change-or-create controls and close action. Retain all existing side-effect timing. |
| Photo reference | “Dự đoán tham khảo”, duration, selected counter, confirmed count and calculation basis. Explain that this is a photo estimate and no report was sent. Use the existing local calculation only with valid service data. Offer dismissal. Exclude live confirmation, counter creation, timer, enrollment and feedback actions. |
| Active wait | Counter, elapsed timer, estimate and initial count in descending emphasis. Distinguish running and paused in words. Make the finish-and-send action explicit. Keep pause/resume and cancel separate, including at large font sizes. |
| Missing data or error | Explain what is missing and allow a safe retry or return. Never fill missing service information with a sample wait. |

### Login, Register, recovery and Profile

- Give all four forms the same centered, width-limited scroll container, compact QueueLens identity, left-aligned title, one supporting sentence where useful, outlined fields with persistent labels and a full-width primary action. On small screens remove redundant outer card padding before reducing field spacing.
- Preserve the order of existing sign-in options, provider branding, password visibility, autofill, keyboard actions and validation. Keep the recovery link discoverable. In reset, keep the current single OTP field, new password and confirmation together. Preserve paste, resend timing, back actions and current error handling. Do not change authentication behavior or provider resources.
- On **Tài khoản cá nhân**, lead with initials, name, email and join date. Wrap long names and email addresses. Pair the two contribution metrics with descriptive labels, stacking at narrow widths. Keep model and server details in a lower-emphasis section, preserving current visibility. Place a restrained destructive logout action at the end with a full-size target. Keep pull-to-refresh.

### Loading, empty and recovery states

| Trigger | Visible response | User action |
| ---| --- | --- |
| Nearby first request / refresh | Show “Đang tìm quầy…” with progress. On refresh retain prior results and the existing refresh indicator. Avoid a misleading zero count before success. | Change radius if appropriate. A late response must not displace the active filter. |
| Successful empty search | “Không tìm thấy quầy trong bán kính này” | Select a larger available radius or refresh at the maximum radius. |
| Location unavailable / request failed | Explain permission, GPS or connection failure separately when known. Use a persistent message with an action for blocking failures. | Existing permission flow, settings where applicable, or “Thử lại” |
| Picker canceled / unreadable photo | Cancellation restores the prior usable view. Decode failure explains “Không thể mở ảnh này”. | Retain the previous valid result when possible and offer “Đổi ảnh”. |
| Analysis pending / zero / model error | Separate “Đang đếm người…”, “Không phát hiện người” and “Không thể phân tích ảnh”. Pending and failure have no valid count. | Preserve legitimate zero correction, retry or select a different source. Prevent submission on failure. |
| Auth or Profile request | Show progress without shifting fields. Keep entered values on recoverable errors and avoid flashing false zero statistics. | Focus the first invalid field or show a retry action. Keep sensitive values out of messages. |
| History unavailable | Distinguish a successful empty history from a failed fetch. | Retry a failed request or close the sheet. |

Move user-facing copy into Vietnamese string resources as each view is touched. Use format arguments for dynamic counts, ages and units. Preserve server meanings. Announce important asynchronous results once. Do not repeatedly announce per-frame values.

## 5. Reusable components and impact map

All files below are **future candidates**. Paths are under `app/src/main/`. Prefer Material widget styles and existing includes. Introduce a new layout only for repeated structure. Keep existing IDs, binding types, fragment destinations and event handlers stable.

| Component | Files and proposed changes |
| --- | --- |
| App theme and typography | Point `AndroidManifest.xml` at `Theme.QueueLensAI` after checking base roles. Fill `res/values/themes.xml`, `res/values-night/themes.xml` and `res/values/colors.xml`. Add `res/values-night/colors.xml`, `res/values/dimens.xml` and `res/values/styles.xml` for color roles, spacing, text appearances, buttons, fields, cards, dialogs and sheets. Scope Scanner colors with a theme overlay. |
| Screen title, supporting text and actions | Use shared TextAppearances and MaterialButton styles across layouts. Reuse `res/values/strings.xml` and `res/values/strings_password_recovery.xml`. Leave provider configuration strings intact. |
| Bottom navigation | `res/layout/activity_main.xml`, new checked-state lists in `res/color/` and a Material active indicator style. Review `res/menu/bottom_nav_menu.xml` and `res/drawable/ic_nav_scanner.xml`, `ic_nav_nearby.xml`, `ic_nav_profile.xml`. Reuse the assets and item IDs. Verify `MainActivity.kt` and `ScreenInsets.kt` for icon contrast. |
| Form fields and provider actions | `res/layout/activity_login.xml`, `activity_register.xml`, `activity_forgot_password.xml` and `activity_reset_password.xml`. Apply shared field, progress, heading and action styles. Keep the auth controllers untouched. |
| Counter card, crowd badge and history row | `res/layout/fragment_nearby.xml`, `item_nearby_location.xml`, `bottom_sheet_location_history.xml` and `item_location_history.xml`. Reuse crowd roles in live results. Review presentation bindings in `NearbyFragment.kt`, `NearbyLocationAdapter.kt`, `LocationHistoryBottomSheet.kt` and the color mapping in `FormatUtils.kt`. Preserve formatter logic and freshness decisions. |
| Loading, empty and retry panel | Where repeated, add `res/layout/view_content_state.xml` with progress, title, description and optional retry. Bind from existing state. If the initial list and a completed empty response cannot be distinguished, expose a small presentation state in `NearbyViewModel.kt` without changing the data contract. |
| Scanner source switch, tools and count stepper | Reuse `res/layout/scanner_header.xml` and `scanner_count_card.xml` in `res/layout/fragment_scanner.xml` and `res/layout-land/fragment_scanner.xml`. Align `res/color/scanner_source.xml`, `scanner_tool_text.xml`, `res/values/scanner_spacing.xml` and `res/values-land/scanner_spacing.xml`. Limit `ScannerFragment.kt` and `OverlayView.kt` changes to presentation if needed. |
| Result summary, picker and timer | `res/layout/bottom_sheet_confirm_location.xml`, `dialog_active_wait.xml` and the existing dialog builders in `ScannerFragment.kt` and `ReferenceEstimate.kt`. Review `ConfirmLocationBottomSheet.kt` and `ActiveWaitDialog.kt` for visual bindings only. Share typography and spacing, keep live and photo actions separate. |
| Profile summary and statistics | `res/layout/fragment_profile.xml` and existing `ProfileFragment.kt` display bindings. Reuse the screen title, metric, supporting and destructive action styles. |

**Excluded from redesign.** Camera lifecycle, image decoding and coordinate math, filtering, inference, tracking, preprocessing, thresholds, model files, TFLite configuration, session safety, Firebase, provider SDKs, OTP logic, repositories, API contracts, server freshness rules, databases and backend code. Keep EfficientDet-Lite2 INT8 at its existing 0.15 default and MobileNetV3-Small Float32 at 1024 L2-normalized dimensions. No Compose migration, new font download, new endpoint or additional analytics is required.

## 6. Delivery sequence after approval

Each step should be reviewable independently. Compare screenshots with the previous gate and roll back the affected resource or style if a protected behavior changes.

| Phase | Scope | Exit evidence |
| --- | --- | --- |
| 0 · Baseline | Capture the checkpoint with deterministic UI fixtures and an approved local test photo. Record screen size, theme, font scale, keyboard and navigation mode. | Baseline images for every destination, both Scanner modes, dialogs and key error states. Record AI and manually confirmed counts separately. |
| 1 · Foundation | Introduce semantic resources, app theme, system icon contrast and navigation. Keep component overrides scoped while older screens still use literals. | Day and night comparisons on every screen, no purple default selection, no doubled insets or third-party sign-in regressions. |
| 2 · Nearby and history | Build the wait-first card and explicit content states. Verify service averages and recycled rows. | Fresh zero, fresh busy, stale 141 minutes, absent metadata, missing report, zero samples, failed refresh and empty search all render distinctly. |
| 3 · Forms and Profile | Apply the shared form structure, identity, contributions and actions. | Keyboard, autofill, OTP paste, resend, errors, long names, pull-to-refresh and logout navigation checked without changing auth logic. |
| 4 · Scanner | Apply dark controls and count panel to both orientations. Test source selection before adjusting annotation styling. | Same detections and ROI results on identical input, no occluded controls, corrections persist, Camera resumes safely, Gallery has no live controls or writes. |
| 5 · Results and final audit | Align live results, photo reference, history and timer surfaces. Exercise the complete routes with fixtures. | Signed-off screenshot comparisons, accessibility pass, unit and connected test reports, documented device limits and outstanding defects. |

### Verification gates

**Build safety.** These commands are for a future approved implementation phase. Run from `android/`. Keep the HTTPS property on every Gradle invocation.

```powershell
.\gradlew.bat :app:assembleDebug :app:testDebugUnitTest :app:assembleDebugAndroidTest "-PQUEUELENS_API_BASE_URL=https://10.0.2.2:3443/api/"
```

Before any install or run, inspect generated debug `BuildConfig` and confirm the exact URL `https://10.0.2.2:3443/api/`. Stop if it is missing or different. Verify the active emulator backend uses `queuelens_scan_test` before any networked test. If a local test server is needed, use process-scoped `DB_NAME=queuelens_scan_test` and `PORT=3443` with configured TLS. Never install an HTTP fallback. Use isolated fixtures or intercepted requests for write paths. Leave production records untouched.

```powershell
.\gradlew.bat :app:connectedDebugAndroidTest "-PQUEUELENS_API_BASE_URL=https://10.0.2.2:3443/api/"
```

| Check | Required evidence |
| --- | --- |
| Automated baseline | Run `GalleryAnalysisTest`, `ReportFreshnessTest`, `ScannerApiContractTest` and `CounterEmbeddingTest` in the unit suite. Include `ScreenUiTest`, `GalleryInstrumentedTest` and `CounterEmbedderInstrumentedTest` on device. Extend missing UI assertions for state transitions and inset bounds. Record actual pass, fail and skipped totals. |
| Android 16 | Inspect a connected Pixel 7 emulator in portrait and landscape where supported. Add a 320dp-wide configuration and a short landscape viewport. Check gesture and three-button navigation, display cutouts, light and dark themes, and font scales 1.0, 1.3 and 2.0. Confirm no clipped text, double padding, blocked targets or unreachable final actions. |
| Forms and accessibility | Show the keyboard on the last field and trigger an error. Check TalkBack reading order, selected states, focus restoration, image count adjustments, touch areas, long Vietnamese copy and color contrast. Preserve existing orientation restrictions. |
| Nearby | Exercise initial load, radius change, pull-to-refresh, permission denial, empty and retry. Bind a fresh row, then reuse it for a stale row. Verify old wait, badge and count disappear. Check history still opens. |
| Scanner | Verify real Photo Picker open, cancel, replacement, rotation/EXIF, large and corrupt files, no people, overlap, ROI edges and reset. Compare the same approved five-person fixture at 0.15 before and after, then change 5 to 4, rotate and open/cancel the picker for a counter. Confirm photo and 4 persist. Check “Theo AI” restores the model count. |
| Source and report safety | Deny Camera access and open Gallery. Switch rapidly during inference, then return to Camera. Verify a new live frame is required. Confirm no photo upload, live report, wait update, enrollment, timer feedback or counter creation from Gallery with request assertions. Exercise live confirmation, override and feedback with intercepted writes. |
| Recognition and results | Check extraction failure, successful extraction without a reference, manual confirmation, unavailable service data and valid local estimate using the confirmed count. Verify GPS fallback and that the photo path cannot show the live sheet. Test timer pause/resume, cancel and finish with fixture data. |

Keep private photos, identities, OTPs, tokens and raw embeddings out of screenshots shared for review, test logs and source control. Use consented fixtures or redacted captures. Record device and configuration with each comparison.

**Decision requested** · Adopt C, Coffee Cream Minimalism, or retain A, Clear Blue. Implementation remains paused until approval. The proposed first review covers the shared theme and navigation, fresh and stale Nearby cards, and Scanner overlays on light and dark imagery.
