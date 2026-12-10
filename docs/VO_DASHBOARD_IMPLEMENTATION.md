# Dumindu Bookshop – VO Reference Dashboard Update

## Reference used
The supplied `VO UI.zip` contains a Next.js admin workspace with a dark vertical sidebar, workspace selector, top bar, dashboard heading, four KPI cards, a monthly sales chart, stock-by-category chart, and recent-sales table. This update translates that information architecture into native JavaFX FXML; it does not embed or copy the web application.

## Dumindu brand palette retained
- Burgundy: `#570A14`, `#5A1018`, `#690F1B`
- Cream: `#F7EBDD`, `#FFF7EA`, `#FFFAF1`
- Gold: `#D8B777`, `#F5D58C`, `#B98743`

## Implemented in the JavaFX staff workspace
- VO-inspired vertical sidebar with workspace label and navigation order.
- Top bar with Dumindu Bookshop brand, signed-in user and logout.
- A real Dashboard tab is now the default workspace view; primary tab headers are hidden so the left navigation drives navigation, as in the reference.
- Four existing KPI values remain bound to the live dashboard DAO.
- Native JavaFX `BarChart` for monthly sales, populated from the current-year sales/refund totals.
- Native JavaFX `PieChart` for active stock quantities grouped by category.
- Recent-sales table populated from the database for users with `SALES_READ` permission.
- Existing Products, POS, Categories, Suppliers and Operations & Reports tabs and their controller actions are preserved.
- Shared theme CSS is linked from every FXML root so Scene Builder can preview the Burgundy / Cream / Gold styling while each control remains editable.
- Application scene default changed to 1280 × 800 for a laptop-sized desktop canvas.

## Verification
- All five FXML files parse as XML.
- All staff-dashboard `fx:id` values are unique.
- Every staff-dashboard FXML `onAction` handler resolves to a controller method.
- Every FXML stylesheet reference resolves to `src/main/resources/css/theme.css`.
- ZIP integrity check performed after packaging.

## Not verified in this environment
- Live Scene Builder rendering on macOS.
- JavaFX application launch/build on JDK 25. This environment has JDK 21 and no Maven executable.
- Database chart queries against the user's local MySQL database.
