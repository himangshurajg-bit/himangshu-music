# RajTune Design Guidelines

RajTune follows a **custom, modern aesthetic** that blends some Material Design principles with unique, iOS-inspired patterns.

This document is the definitive guide for designing and implementing UI in the RajTune codebase. All new UI work and refactors must follow these custom principles rather than strictly adhering to Google's Material Design 3 spec.

---

## 1. Color System & Theming

We use a dynamic color system, but apply it in a custom way to achieve a unique look.

### Dynamic Color & Seed
*   **Dynamic First:** Colors must come from `MaterialTheme.colorScheme`. For devices running Android 12+, dynamic system colors are extracted. On older devices, the default theme seed `0xFFED5564` is used to generate the palette using `materialKolor`.
*   **Translucency:** A core part of the RajTune look is translucent surfaces. For example, cards often use `surfaceVariant.copy(alpha = 0.3f)` rather than solid M3 container colors.

### Semantic Color Roles
Use the correct semantic color roles as defined by our theme:
*   **Primary (`primary` / `onPrimary`):** Used for the most prominent components across the app, active states, and filled buttons.
*   **Surface (`surface` / `onSurface`):** Backgrounds for the app and solid menus.
*   **Translucent Surfaces:** Custom translucent backgrounds (like `surfaceVariant.copy(alpha = 0.3f)`) are heavily used for cards, segmented buttons, and grouped lists to create a softer, layered aesthetic.

---

## 2. Glass + Glow System

Glass is a design system, not per-screen decoration. Two renderers, one set of tokens, one glow budget.

### 2.1 `glassSurface` - the default

`Modifier.glassSurface(level, shape, carriesText, glowColor, tint)` in
`ui/component/glass/GlassSurface.kt` paints a soft glass surface: a translucent fill lit at the top, a
hairline border that fades away from the light, a specular wash that doubles as the inner highlight,
and a soft outer shadow. It is fill-only - no RenderEffect, no offscreen layer - so it is safe on
every tile in a grid or a pager. Tokens live in `ui/theme/GlassTokens.kt` and are provided by
`echomusicTheme`, so a screen never passes raw colours.

Tiers (`GlassLevel`): `Tile` (small, no text), `Card` (text), `Pill` (chips, controls), `Frosted`
(denser fill meant to sit over artwork). `carriesText = true` raises the fill to the text-safe floor
(`textSafeAlpha`, 0.74 dark / 0.80 light), so the surface - not the backdrop - decides text contrast.
`tint` forces a fill for a surface over artwork, which must stay dark glass on a light theme too.

`GlassCard` adds press and focus light instead of a ripple; `GlassPill` is the chip/small-control
variant. Prefer them over hand-rolled backgrounds.

### 2.2 Text on glass

Never put `onSurface` on a glass surface. Use `rajGlass().content` / `contentMuted`, which are checked
against the composited fill with `readableOn`. Below the text-safe floor a bright album cover wins the
contrast fight and the label fails AA.

### 2.3 Glow budget

Glow is additive light: it can only raise luminance, never lower it. The budget is fixed:

* **One screen-wide ambient glow** (`GlassAmbientGlow`), drawn once behind the feed, never animated.
* **One accent glow on the active or featured element** (`accentGlow`), e.g. the hero card, the playing
  tile, the player artwork. Never one per tile: a dozen glows read as a muddy wash, not a dozen lights.
* **Never under text.** Accent glow spills outside the surface bounds on purpose. Glow behind a label
  lowers its contrast.
* Press and focus light comes from `pressGlow` on glass controls, biased to the bottom edge of a card
  so the label above it keeps its contrast.

### 2.4 Blur

Blur is the expensive part and is capped deliberately. `liquidGlass()` (backdrop sampling, API 31+)
stays where it was: floating navigation bar, mini player, full-screen player, behind its existing
global switch. `glassFrost()` (blur of an element's own content) is the seam for a frosted hero or
player layer; it is a no-op below API 31 and on low-RAM devices (`glassBlurAvailable`). Home tiles do
not blur: a scrolling grid of blurred surfaces re-records and re-blurs every tile as it moves, the
worst case on a mid-range phone. Fill-only glass is the fallback and it is the same design, just not
frosted.

### 2.5 Legacy renderer

`Modifier.liquidGlass()` and its tuning controls in `ui/component/GlassEffect.kt` and
`ui/screens/settings/GlassEffectSettings.kt` are unchanged and keep their per-component switches. Do
not add new placements to them; new surfaces use `glassSurface`.

## 3. Components in Detail

Do NOT strictly force Material 3 components if they break the app's custom aesthetic. Match the existing components found in the app.

### Buttons & Controls
*   **Segmented Controls:** We frequently use custom segmented buttons (e.g., Row with rounded buttons) rather than M3 standard tabs or segmented buttons.
*   **Rounded Shapes:** Elements heavily lean towards large corner radii (`RoundedCornerShape(24.dp)` or `CircleShape`), providing a friendlier, softer UI.
*   **Settings Groups:** We use a grouped-list style (similar to iOS Settings) by encapsulating lists within a `surfaceContainerHighest` card with `24.dp` corners, rather than separate pill cards.

### Cards & Surfaces
*   **Custom Cards:** Unlike standard M3 cards (which use solid `surfaceContainer` colors), RajTune cards typically use:
    *   *Container:* `surfaceVariant.copy(alpha = 0.3f)`
    *   *Shape:* `RoundedCornerShape(24.dp)` or `28.dp`
    *   *Elevation:* 0.dp (flat, translucent look).
*   Grouped items within cards are a common pattern.

### Navigation & Headers
*   **Top App Bars:** We often use custom implementations or standard `TopAppBar` rather than `LargeTopAppBar`. Headers are sometimes manually placed over scrolling content with custom fade-in animations rather than using standard M3 `Scaffold` scroll behaviors.
*   **Bottom Navigation Bar:** Custom floating tab bars (`ui/component/floatingtabbar/`) are preferred over the standard M3 `NavigationBar`.

### Settings Live Previews
*   **Show, don't describe:** Settings that change how the player or the Liquid Glass surfaces look get a small live preview card at the top of their page (`PlayerLivePreviewCard`, `GlassLivePreviewCard`) that redraws as values change, including slider drafts while dragging.
*   **Tap to setting:** Each preview part is tappable; it gets a primary ring and the matching row is highlighted and scrolled into view below the preview. Parts carry an accessible name and a "Go to …" click label.
*   **Pinning:** The preview stays pinned on top of the list on normal phones and scrolls with the list on short windows (landscape, split screen).

---

## 4. Typography & Iconography

*   **Typography:** Always use `MaterialTheme.typography` but respect the app's established font weights and sizes. RajTune leans towards bold, expressive headers and softer, highly legible body text.
*   **Iconography:** We use a mix of Material Symbols/Icons Extended (`androidx.compose.material.material-icons-extended`) and custom SVG drawables. Check `scripts/compose_svg_drawable.py` and existing drawables before importing new vector assets to avoid duplication.
*   **Action icons:** Song action icons in the bottom-sheet action grids use 28dp (`Modifier.size(28.dp)`) so Share, Start radio and Add line up.

---

## 5. Extending the Design System

Before adding a brand new UI component, always check `ui/component/` to see if an existing one already implements our conventions.

**Key Rule:** When working on UI, **look at the existing screens** (like the original Listen Together or Settings screens) and copy their specific visual style, spacing, and modifier chains. Do NOT refactor existing screens to match standard Material 3 unless explicitly requested. Our custom aesthetic takes precedence over M3 guidelines.


## Music Flow

Vertical swipe discovery, laid out like a Resso-style "For You" page (interaction pattern only — no copied assets).

*   **Full-bleed artwork:** Black base, the artwork blurred (`blur(80.dp)` on API 31+) as a tinted backdrop, and the sharp artwork as a centred square with 24dp side padding and 24dp rounded corners. A page-wide scrim darkens the top (0.45) and bottom (0.8 → 0.95) for text contrast. Muted Canvas replaces the square on the active playing page only.
*   **Lyrics first:** Under the transparent top bar, the current synced line in `headlineMedium` ExtraBold white, the next line in `titleLarge` at 45% white. The pair advances at the next lyric timestamp with a 280ms upward slide/fade (24dp incoming travel, 12dp outgoing travel, 180ms outgoing fade) and smooth height changes; backward seeks reverse the slide. Reduced motion disables transitions. Position is sampled every 50ms, including paused seeks, with the saved per-song timing offset applied. Intros and timestamped instrumental gaps keep the upcoming line dimmed until its timestamp. Hidden when no synced lyrics exist.
*   **Metadata:** Bottom-left title (`headlineSmall`, bold), artist (`titleMedium`, 75% white) followed by an outlined "View artist" pill (1dp 40% white border, 24dp radius).
*   **Action row:** Icon-only 48dp touch targets with spoken labels — like, lyrics, share on the left; download, add to playlist, more on the right. No counts (we have no real numbers to show). Disabled actions drop to 35% alpha.
*   **Playback:** A 56dp play glyph at 65% white appears centered inside the album artwork only while playback is paused, with a transparent 72dp touch target and no filled button background. The glyph hides while playing; tapping the target toggles the shared player. The 2dp progress line with an 8dp white thumb stays at the bottom, with 16dp bottom spacing. Tapping anywhere on the page also toggles playback; double-tap likes; long-press opens `YouTubeSongMenu`.
*   **Chrome:** Top bar is just back, "Music Flow" and an overflow (Previous/Next for people who cannot swipe, Open player, Restore previous queue, feedback, Settings). Previous/Next are also TalkBack custom actions on the pager. A translucent status pill (`White 14%`, 24dp radius) reports loading, casting/Listen Together blocks and "playing elsewhere".
*   **Home entry:** `MusicFlowEntryCard` follows the card rule above — `surfaceVariant.copy(alpha = 0.3f)`, 24dp corners, flat — with an inverted (onSurface) circular icon.

## Ambient Mode Canvas

Ambient Mode may layer muted Canvas video artwork inside the existing album-art square. Keep the original square size, rounded clipping, and interaction surface unchanged; Canvas is a non-interactive visual layer above the normal album art and follows playback state. Do not add an album-art ambient-glow background layer.

## Echo Wrapped Story

Full-screen tap/swipe vertical story (`WrappedScreen`) with indigo-cyan brand anchor and adaptive per-slide `AuroraBackground` gradients tinted by `Palette` artwork extraction. Top 18-segment progress bar supports left/right tap navigation, hold-to-pause, horizontal swipe, swipe-down to dismiss, reduced motion (`ANIMATOR_DURATION_SCALE == 0f`), interactive cards (`AlbumCrate3D`, `BookCover3D`, `ArtistTradingCardView`, Genre tap-to-sample, Listening Age guess-before-reveal, and in-story `ListeningReceiptSheet`), plus 9:16 individual slide and summary poster export.


## In-App Always-On Player

The in-app AOD screen uses a near-black canvas and deliberately subdued grey artwork, text and controls. Keep album artwork square and rounded, expose playback progress and elapsed/total time, and reuse shared-player controls and inline lyrics. The screen may dim the window and keep it awake only while open; restore the prior brightness, screen-on flag and system-bar state on exit. This is an in-app playback display, not an operating-system AOD surface.


## Android System Music Screensaver

Keep the system DreamService independent from the in-app dimmed player. It should use the existing Media3 session, prefer embedded artwork but fall back to the session's artwork URI, keep album text/progress/controls readable on dark screens, and surface synced lyrics when metadata provides them. Explain that activation is managed in Android's Screen saver settings.

## Cyberpunk Theme

Selectable app-wide visual theme (Settings → Appearance), ported from Echo Music: neon-bordered components (`CyberpunkComponents`, e.g. `cyberpunkNeonBorder`, theme button/card shapes) and its token set (`CyberpunkTokens`). It is one theme option among the existing themes — it must not replace RajTune's glass/glow defaults or remove existing effects. When a component supports both, modifiers compose (e.g. Cyberpunk border shapes plus `liquidBounceFeedback`) rather than replacing each other.

## Launch Intro

Optional full-screen intro video over the app on fresh start (`LaunchIntro`, `res/raw/launch_intro.mp4`), **off by default**. Tapping, back, leaving the app, a playback error, or an 8s timeout ends it; startup dialogs wait until it finishes. The bundled clip is currently the upstream Echo Music intro — before enabling by default, replace it with a RajTune-branded clip whose edges fade into the intro background (`0xFF050407` in `LaunchIntro.kt`).
