# Layout guidelines

Use these rules for application views, panels, dialogs, popups, and actions. Keep layouts clear, resizable, and consistent across light and dark themes.

## Glossary

These terms appear across UI code and design documents. Use them precisely to avoid ambiguity.

| Term                                              | Definition                                                                                                                                                                                     | Mapping to JavaFX                                                            |
| ------------------------------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- | ---------------------------------------------------------------------------- |
| **Window**                                        | The OS window frame with title bar, border, and minimize/maximize/close controls; colloquially, the "app window".                    | `javafx.stage.Stage`                                                        |
| **Scene**                                         | Viewport inside Window containing one root node plus CSS theme. Created with a width and height.                                                                                               | `javafx.scene.Scene`                                                         |
| **Application shell**                             | Layout _inside_ the Scene that splits left menu sidebar from right content. One per application; each screen replaces its root in the content area.                                            | `BorderPane` (`main.fxml`)                                                   |
| **Sidebar / Application menu / Navigation panel** | Left-region navigation panel. Shows icon+text when expanded, icons only when collapsed. Each button loads a screen into the content area.                                                      | `VBox` (`#sidebar`)                                                          |
| **Screen / View / Page**                          | One business page loaded into the shell's content area. Contains a header, view content area, optional footer.                                                                                 | Root of an included FXML (`classifications.fxml`, `transactions.fxml`, …)    |
| **Header**                                        | View title, optional short context, actions aligned at the trailing edge. 16–24 px vertical rhythm depending on hierarchy level.                                                               | Top child inside a screen root                                               |
| **Panel**                                         | Grouped sub-section of a screen's work area. Optional heading and actions, content, optional footer. Nested under a screen root via containers or included FXML.                               | Any layout container (`VBox`, `SplitPane`, etc.) within a screen             |
| **Dialog**                                        | Modal overlay for focused decisions, forms, or reviews. Separate FXML shown as a new Stage. Compact prompts target 420 px wide (350 px min); forms target 560 px; cap at viewport minus 48 px. | Root of `ruleEditor.fxml`, `addAccountDialog.fxml`, `editAccountDialog.fxml` |
| **Popup**                                         | Short action anchored to its source item. Shown near the trigger control.                                                                                                                      | `javafx.stage.Popup`                                                         |
| **Tooltip**                                       | Supplemental help shown near a control on hover or keyboard focus. Not for actions or essential instructions.                                                                                    | `javafx.scene.control.Tooltip`                                               |
| **Empty state**                                   | Content shown when no data matches filters or the tree is unselected. Explains the next action instead of leaving whitespace.                                                                  | Placeholder content inside a screen's work area                              |
| **Loading state**                                 | Indication that data is being fetched or computed. Keeps users from triggering duplicate requests.                                                                                             | Progress indicator in table areas while a query runs                         |
| **Error state**                                   | Displays what failed and how to recover, without technical stack traces. Usually has an actionable control ("retry", "clear filters").                                                         | Error banner or message card in a screen's work area                         |

No standalone "page" class exists — every loaded FXML maps to one screen/root. Reusable parts within a screen are panels or included FXML snippets.

## Foundations

### Spacing

Use a 4 px base. Choose from this scale; do not add one-off values.

| Spacing | Use |
| ---: | --- |
| 4 px | Tight inline separation |
| 8 px | Related controls |
| 12 px | Form rows and grouped controls |
| 16 px | Sections within a panel |
| 20 px | Panel inset |
| 24 px | View inset |
| 40 px | Empty-state breathing room |

### Type and surfaces

- Type sizes: 12 px supporting text, 13 px body, 16 px section heading, 24 px screen title. Use weight and size for hierarchy; keep essential instructions at body size or larger.
- Corner radii: 4 px for compact controls, 8 px for panels, full rounding only for badges/chips. Use thin borders to define surfaces; reserve soft shadows for raised surfaces.
- Surface roles: default for the screen, subtle for panels, default for controls. Text roles: default, muted, emphasis. Keep muted text for secondary content.

### Color roles

Use semantic theme colors, never fixed colors for interface meaning.

| Role | Use |
| --- | --- |
| Default / subtle surface | View / grouped panel backgrounds |
| Default / muted / emphasis text | Main content / secondary copy / titles and primary values |
| Default border | Panel edges, separators, control boundaries |
| Accent emphasis / subtle / muted | Primary action / selected state / hover or divider emphasis |
| Success / warning / danger | Status, validation, and destructive actions |
| Selection background / foreground | Selected row or item / high-contrast selected text |
| Neutral hover / focus / soft shadow | Hover feedback / keyboard focus / raised surfaces |

Use subtle status fills with matching status text. Pair status colors with text or an icon; keep selection and keyboard focus distinguishable in both themes.

## Component rules

### Views and panels

- Let the primary work area take remaining space. Keep header and footer content stable while the body grows or scrolls.
- Use side-by-side panels only when both are useful together. At constrained widths, collapse secondary content before shrinking primary controls or labels.
- Add scrolling only to content that can exceed its region. Prefer vertical scrolling; wrap text before requiring horizontal scrolling.
- Tables: give predictable, short-value columns (such as selection, date, and count) fixed widths; do not let them grow when the window widens. Let descriptive/text columns share the remaining space and expand with the window. Protect essential columns, and provide column hiding or a way to inspect truncated values. Table-cell tooltips should close once the pointer moves 5 px on either axis, and show only one tooltip at a time. In transaction tables, future booking dates use muted row styling and no saldo; base this presentation on booking date, not booked/pending status.

### Search and filters

- Every search field and filter group offers a clear/reset action. Clearing search restores all results; resetting filters returns controls to defaults and removes filtering.
- Keep reset actions near their controls. Give icon-only reset actions an accessible name.
- Searchable dropdowns open at their source and focus the search field. For single-select categories, preselect the current assignment on open (fall back to the first result when unassigned); after the query changes, preselect the first filtered result. Up/Down move the preselection; Enter applies and closes. In multi-select dropdowns, Space toggles the focused option and Enter applies the selection. Escape cancels without applying changes and returns focus to the opener.
- In classification tables, show only the category name in its cell; preserve parent paths in category dropdown options. Leave unassigned category and label cells blank apart from their dropdown affordance.

### Sorting

- Default to natural, locale-aware order for sorted values across the application, including tables, lists, and dropdown options. Compare digit runs numerically (for example, “Item 2” before “Item 10”) and ignore case for names unless the task requires a different domain order.

### Dialogs and popups

- Use a dialog for a focused decision, form, or review. Use an anchored popup for a short action on its source item; use a tooltip only for supplemental help.
- Size dialogs by content: compact prompts/pickers target 420 px wide (350 px minimum); forms target 560 px; wide reviews use available width. Cap all widths at viewport minus 48 px.
- Give dialog content the default surface, 16 px inset, and 12 px between sections. Use 8 px between related controls and 4 px for tight inline spacing; avoid per-dialog spacing or padding overrides.
- Limit dialog height to viewport minus 48 px. Keep title and actions visible; scroll the body when content exceeds the limit. Make advanced or dense dialogs (such as Apply Rules review) resizable.
- Keep the dialog connected to the screen that opened it. Block the task only when a decision is required before continuing.
- Order content as title/context, task controls, then actions. Put cancel/secondary actions before the primary action; keep destructive actions separate.
- Start focus at the first useful control. Enter must not trigger an unsafe action; Escape cancels only when safe. Return focus to the opener on close.

### Buttons and actions

- Button height: at least 36 px; icon-only actions use a 36 × 36 px hit area. Let text buttons grow for labels and translation.
- Use one primary action per region. Put it at the trailing edge; order secondary/cancel before it. Separate destructive actions from the primary action.
- Use text labels where space allows. Icon-only actions need an accessible name and, when useful, a tooltip. Never rely on color or icon alone.
- Show unavailable actions as disabled rather than removing them. Preserve visible keyboard-focus and hover feedback.
- Localize labels and allow them to grow; do not clip or truncate action names.

## Viewport support

- Design and verify layouts at 1024 × 768 or wider. This is the supported desktop minimum.
- Below 1024 px, desktop layouts are unsupported. Do not compress controls to simulate support.
- At the minimum size, keep primary actions and content reachable; collapse secondary panels and allow optional table columns to be hidden.
