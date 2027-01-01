# Good first issues

Small and real. Most can be done in an evening. Say in an issue that you are on it, so two people don't do the same one.

### 1. Comparing a long month with a short one counts a day too many
Looking back at a finished 31-day month, the app compares it with the first 31 days from the start of the month before. When that month has 30 or 28 days, a day or more of the next one is counted with it. Stop at the end of the earlier cycle.
**Where:** `prevSame` in `ui/Screens.kt`, `cycleBounds` in `data/Store.kt`. Move the sum somewhere a test can reach it.

### 2. Teach the parser a word
`mutton 300`, `swiggy` or `vet 500`: type what you would really type, and see where it lands. Add the words that end up in Other, and a line in the test for each.
**Where:** `keywordCats` in `util/Categories.kt`, `ParseTest`.

### 3. A screen reader can reach behind "Add transaction"
With TalkBack on, you can swipe from the Add transaction page to the buttons of the page underneath. Hide the page below from it while the editor is open.
**Where:** `MainActivity.kt`, where `TxnEditor` is shown over the tabs, `ui/TxnEditor.kt`.

### 4. Another currency, ready to pick
Only `INR`, `USD` and `EUR` are in the list. Add yours with its sign, its words and its grouping, and a test with amounts as people write them.
**Where:** `util/Currency.kt`, `ParseTest`.
