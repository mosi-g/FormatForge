# FormatForge design

A forge identity: hot metal on charcoal. One warm accent, quiet
surfaces, no gradients, no decoration that does not carry information.
The screen is a real sequence — pick, choose, convert — so the step
numbers are information, not ornament.

## Tokens

| Token | Dark | Light | Role |
|---|---|---|---|
| primary | `#FFB25E` | `#9A4A00` | accent, step titles, convert action |
| primaryContainer | `#5A3405` | `#FFDDB3` | forge mark |
| background | `#161311` | `#FBF7F2` | app background |
| surface | `#201C19` | `#FFFFFF` | cards |
| surfaceVariant | `#2C2622` | `#F0E6DA` | file / status cards |
| onBackground | `#F2ECE6` | `#211A14` | primary text |
| onSurfaceVariant | `#D9CCC0` | `#4A3D31` | secondary text |
| errorContainer | `#7A271C` | `#F9DEDC` | error status |

Implemented in `Theme.kt`; the launcher icon uses the same amber
diamond over a dark anvil bar on charcoal.

## Type and shape

- System sans, deliberate scale: 28 bold title, 17 semibold section,
  16/14/12.5 body. No display face — this is a tool.
- Corner radii: 10 small, 14 medium, 20 large, 28 extra large.
- Pick and Convert are the bold actions: full width, 52/56dp, large
  radius. Everything else is chips, one switch, and plain text.
- Step numbers render as filled badges beside their headings; the
  picked-file card is a quiet surface with a hairline outline, and
  the status card is amber for success, error-container for failure.

## Rules

- Persian and English come from string resources (`values-fa`,
  `values`); the UI follows the device language and layout direction.
- The file-access row stays simple, like other apps: one row, one
  short sentence, one button.
- Progress is honest: a percentage only when the duration is known,
  indeterminate otherwise.
- Errors say what happened and what to do next, in the interface's
  voice; file paths never appear in messages.
