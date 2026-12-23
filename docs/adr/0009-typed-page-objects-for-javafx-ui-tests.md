# Typed Page Object Models for JavaFX UI tests

Status: accepted

Fintrax's rendered JavaFX UI tests use test-only, typed Page Object Models (POMs), not a separate ViewObject layer: screen POMs compose reusable region and control POMs, while POMs own scoped lookup, JavaFX-thread access, bounded explicit waits, and fluent UI interactions. This favors typed APIs over one generic element wrapper; tests retain domain assertions and fixtures. For each new UI requirement, first plan how it fits or extends the POMs; promote control-generic behavior after demonstrated reuse, and document any direct TestFX exception when a typed capability is not yet justified.

## Decisions

### Package layout
Framework classes live under `ui/src/test/java/org/fintrax/uitest/pom`. Every POM class uses the `POM` suffix (e.g., `CategoryTreePOM`, `ClassificationsScreenPOM`). The package name coexists with `UiTestConfiguration` in the parent `uitest` package — acceptable because POMs are distinct from application configuration.

### Lookup scoping
Every POM receives the controller's FXML root node (`rootPane` or equivalent) as its top-level scope. Element resolution uses `Parent.lookup("#fx:id")` on that root. Child POMs receive their own sub-root via the parent passing `parentRoot.lookup("#childFxId")`. No global TestFX stage/scene traversal for controlled elements.

No new `fx:id` values are added unless a required control lacks one. Existing FXML IDs (from `@FXML` fields) are used directly.

### Type safety
POM methods return strongly-typed JavaFX types (`TreeView<Category>`, `TreeItem<Category>`, etc.). Start without a raw-Node escape hatch — if a typed operation is needed, add a new wrapper class rather than returning `Node` and casting in tests. Promote control-generic behavior only after demonstrated reuse across multiple screens/tests.

### Threading
All POM actions (`click()`, `setText()`, `select()`) auto-dispatch to the JavaFX application thread. Tests never call `interact(() -> ...)` around POM calls. If already on the FX thread, operations execute directly.

### Waits
POMs implement polling-based waits with a 5-second configurable default timeout. No fixed sleeps. Each action implicitly polls for the precondition (element exists, enabled, visible) before proceeding. Individual calls can override the timeout. Soaplab follows the same pattern: method calls retry until Selenide conditions are met, then return for chaining.

### Assertions
- **POM-side preconditions:** Actions assert their own preconditions and throw on failure (e.g., `shouldBeVisible()`, `shouldNotBeDisabled()`). Read-only getters return values or booleans (e.g., `isVisible()`, `getText()`).
- **Test-side domain assertions:** JUnit tests assert business outcomes (row counts, transaction amounts, field values) using `assertEquals`, `assertTrue`, etc.
- Tests also assert post-condition DOM state when POM-side checks don't cover it (e.g., "the table shows exactly these two transactions").

### API style
Fluent, chainable API following the Soaplab convention:
```java
pom.click();                    // action — returns this
pom.shouldBeVisible();          // precondition check — throws on failure, returns this
boolean value = pom.isVisible(); // read-only — returns boolean
String text = pom.getText();     // read-only getter
```

### Composition and lifecycle
Child region/control POMs are lazily constructed by the screen POM factory. Each child receives its scoped sub-root reference at construction time. The factory caches instances so repeated accessor calls return the same object.

```java
// Screen POM exposes typed children
public TransactionTablePOM table() {
    if (workspace == null) {
        workspace = new TransactionTablePOM(root.lookup("#transactionWorkspace"));
    }
    return workspace;
}
```

Tests construct the top-level screen POM from the loaded controller root in their `start(Stage)` override:
```java
private ClassificationsScreenPOM pom;

@Override
public void start(Stage stage) throws Exception {
    Parent root = applicationContext.getBean(ViewLoader.class).load("classifications");
    pom = ClassificationsScreenPOM.of(root);
    stage.setScene(createTestScene(root));
    stage.show();
}
```

Per-test changes are minimal: one POM field, one factory call in `start()`, replace manual `lookup`/`interact`/`WaitForAsyncUtils` calls with POM methods. All existing Spring loading, data creation, and teardown stays unchanged.

### Expected initial POM classes

| Screen/screen-specific | Reusable/shared |
|---|---|
| `ClassificationsScreenPOM` | `CategoryTreePOM` — TreeView + selection + expansion |
| `TransactionsScreenPOM` | `TransactionTablePOM` — TableView + cell access + scroll |
| `SettingsScreenPOM` | `DetailPanelPOM` — detail display fields |
| _(new screens)_ | `FilterPanelPOM` — search + date pickers + toggle |
| | `AppMenuPOM` — navigation between views |
| | `SearchFieldPOM` — typed search input with clear |
| | `LabelChipPOM` — category/label chip rendering |

Extract further shared classes only after demonstrating reuse across multiple screens or test files.

### Migration approach
Start with core framework classes (base POM, threading, waits). Migrate `ClassificationsControllerTest.selectingCategoryShowsTransactionsFromItsSubtree` as the first proof-of-concept. Continue incrementally — one test per commit — until all rendered-view interaction tests use POMs. Keep pure unit tests, resource tests, screenshot extensions, and lifecycle tests unchanged. Routine UI interaction uses POMs; documented direct TestFX usage is acceptable when a typed capability does not exist after reasonable effort to extend the framework.

### Future extensibility
When later UI requirements demand new framework capabilities, evaluate how they fit the established patterns first. Document the gap before writing one-off abstractions. Consider: custom control wrappers, multi-window/dialog support, keyboard simulation, drag-and-drop, chart rendering verification. Feature-specific behavior belongs in the corresponding screen/region POM, not the base framework class.
