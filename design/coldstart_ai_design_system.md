---
name: "ColdStart AI"
description: "Dark-mode winter vehicle cold-start diagnostics and OBD2 telemetry companion app with icy cyan and warm amber accents."
---

## Overview

ColdStart AI is a dark-mode companion for winter vehicle diagnostics, live OBD2 telemetry, Cold Simulator testing, and AI-assisted emergency dispatch.

The interface pairs a pure OLED black canvas (`#000000`) with elevated dark-gray cards (`#1C1C1E`), subtle `1px` hairline borders (`#2C2C2E`), thin tabular numerals, and a translucent 5-item bottom dock.

## Colors

Pure OLED black (`#000000`) eliminates glare in freezing dawn conditions while `#1C1C1E` cards create depth with `#2C2C2E` borders. **Ice Blue (`#0A84FF`)** drives primary actions, **Amber (`#FF9F0A`)** signals cold-risk warnings and `SIMULATED` badges, **Signal Red (`#FF453A`)** powers SOS triggers, and **Green (`#30D158`)** marks confirmed/Nova status.

```yaml
colors:
  oled-black: "#000000"
  ice-blue: "#0A84FF"
  on-ice-blue: "#001429"
  warm-amber: "#FF9F0A"
  on-warm-amber: "#1F1200"
  sos-red: "#FF453A"
  on-sos-red: "#290000"
  background: "#000000"
  on-background: "#FFFFFF"
  surface: "#000000"
  on-surface: "#FFFFFF"
  surface-container-lowest: "#000000"
  surface-container-low: "#121214"
  surface-container: "#1C1C1E"
  surface-container-high: "#2C2C2E"
  surface-container-highest: "#3A3A3C"
  on-surface-variant: "#8E8E93"
  primary: "#0A84FF"
  on-primary: "#001429"
  primary-container: "#0A84FF"
  on-primary-container: "#001429"
  secondary: "#FF9F0A"
  on-secondary: "#1F1200"
  secondary-container: "#FF9F0A"
  on-secondary-container: "#1F1200"
  success: "#30D158"
  on-success: "#002109"
  error: "#FF453A"
  on-error: "#290000"
  error-container: "#FF453A"
  on-error-container: "#290000"
  outline: "#8E8E93"
  outline-variant: "#2C2C2E"
```

## Typography

ColdStart AI uses **Inter** (Google Fonts substitute for Apple SF Pro) with light, thin tabular numerals for large gauge readouts (`11.3V`, `4°C`) and crisp geometric hierarchy for diagnostic cards. **Source Code Pro** is used for OBD2 fault codes (`P0562`) and live sensor figures.

```yaml
typography:
  display-lg:
    fontFamily: "Inter"
    fontSize: 40px
    fontWeight: 300
    lineHeight: 44px
    letterSpacing: -0.5px
  display-lg-mobile:
    fontFamily: "Inter"
    fontSize: 32px
    fontWeight: 300
    lineHeight: 36px
    letterSpacing: -0.25px
  headline-lg:
    fontFamily: "Inter"
    fontSize: 28px
    fontWeight: 600
    lineHeight: 34px
    letterSpacing: -0.25px
  headline-md:
    fontFamily: "Inter"
    fontSize: 22px
    fontWeight: 600
    lineHeight: 28px
    letterSpacing: -0.2px
  title-md:
    fontFamily: "Inter"
    fontSize: 16px
    fontWeight: 600
    lineHeight: 22px
    letterSpacing: -0.1px
  body-md:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 400
    lineHeight: 21px
    letterSpacing: 0px
  body-sm:
    fontFamily: "Inter"
    fontSize: 12px
    fontWeight: 400
    lineHeight: 18px
    letterSpacing: 0px
  label-lg:
    fontFamily: "Inter"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
  label-sm:
    fontFamily: "Inter"
    fontSize: 11px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0.2px
  mono-md:
    fontFamily: "Source Code Pro"
    fontSize: 14px
    fontWeight: 600
    lineHeight: 20px
    letterSpacing: 0px
  mono-sm:
    fontFamily: "Source Code Pro"
    fontSize: 12px
    fontWeight: 500
    lineHeight: 16px
    letterSpacing: 0px
```

## Layout & Spacing

Mobile-first single-column layout sized for `390px` viewport with generous `16px` horizontal margins, `12px`–`16px` card spacing, and a floating frosted-glass bottom dock.

```yaml
spacing:
  gutter-xs: 4px
  gutter-sm: 8px
  gutter-md: 12px
  gutter-lg: 16px
  gutter-xl: 24px
  section: 20px
  page-margin: 16px
```

## Elevation & Depth

Hierarchy relies on **Frosted Glass & Tonal Layers** (`#000000` OLED canvas -> `#1C1C1E` elevated cards with `backdrop-blur-xl` and `1px` `#2C2C2E` hairline borders).

## Shapes

All primary cards, gauges, and floating docks use smooth `20px` squircle rounded corners (`rounded-lg`), with `9999px` pills for toggles and status chips.

```yaml
rounded:
  sm: 8px
  DEFAULT: 12px
  md: 16px
  lg: 20px
  xl: 24px
  full: 9999px
```

## Motion & Micro-interaction

Interactions feel crisp and mechanical, matching automotive instrumentation. Toggle switches and button presses respond within `120ms`, while gauge arcs and panel transitions settle smoothly in `240ms`.

```yaml
motion:
  state-change:
    duration: 120ms
    delay: 0ms
    timingFunction: ease-out
  surface-enter:
    duration: 240ms
    delay: 0ms
    timingFunction: cubic-bezier(0.2, 0, 0, 1)
```

## Voice & Content Strategy

- **Tone of voice**: Calm, precise, and mechanic-smart—never alarmist or jargon-heavy. Explain *why* cold weather causes a symptom in plain terms (e.g., "Cold ambient temperatures increase oil viscosity and reduce lead-acid cranking amps").
- **Capitalisation**: Title Case for screen titles and card headers; Sentence case for diagnostic explanations and checklist steps.
- **Numbers & units**: Always use `tabular-nums` for voltages (`11.3V`), temperatures (`4°C`), percentages (`78%`), and timestamps.

## Components

Component implementations live as individual HTML sticker sheet files in
`components/`. Each file contains the canonical, styled HTML components with
`<!-- COMPONENT: name -->` comment markers. Read each file before use.

- **Badge** → `@components/badge.html` — `badge-numeric`, `badge-dot`
- **Button** → `@components/button.html` — `button-primary`, `button-icon`, `button-with-icon`
- **Card** → `@components/card.html` — `card-elevated`, `card-action`, `card-interactive`, `card-interactive-2`
- **Typography** → `@components/typography.html` — `typography-display`, `typography-body`, `typography-label`
