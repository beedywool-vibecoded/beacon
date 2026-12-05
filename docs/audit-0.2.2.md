# Audit 0.2.2: what a tag does, chosen from the tag's page

Checked like [audit-0.2.1.md](audit-0.2.1.md): `tools/screenshots-automations.mjs` against the built
app with the fake bridge, into `screenshots/0.2.2/web/`. The spacing below is read from computed
styles.

## The Tag page: "What this tag does"

A new first card on the tag's page (`views/TagView.vue`, `lib/link.ts`, `components/LinkPicker.vue`).

| State                      | What it shows                                                                                                                                                                                                                                                                                        |
| -------------------------- | ---------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------- |
| Linked                     | The automation's or chore's icon in its chip, the name, "Automation" or "Chore". **Edit** opens it in its own editor (`/automations?edit=<id>`, `/chores?edit=<id>`). **Change** opens the picker. One written by another phone says "From another phone" and has no Edit.                           |
| Nothing written            | One line: "It does nothing by itself until an automation or chore is written on it." Then **Choose**.                                                                                                                                                                                                |
| A plain link or text on it | "What it holds opens in other apps. It runs nothing in Beacon until an automation or chore is written on it." (Android hands a tag to Beacon only when it carries Beacon's record.)                                                                                                                  |
| Picker                     | `M3Dialog sheet` "What this tag does": Automations and Chores, each one `.linked` list (icon chip, name, steps or schedule), then **New automation**. New automation opens the gallery and the editor, then comes back to the tag with the new one chosen (saved or not, it comes back).             |
| Chosen                     | The choice with "not written yet", **Write to this tag** (filled) and Cancel. The write is one hold-the-tag step on this very tag: another tag keeps the wait going with the usual wrong-tag line. A tag holding a link or text asks "Write over what's on it?" first. A read-only tag can't choose. |

Where the link comes from: the tag as read in this session (its Beacon record), else the library.
Every write, whether from a tag's page or from the Automations and Chores menus, goes through
`writeLink` and records the link in the library. Chore links are kept too (`SavedTag.chore`, now in
the backup).

**Automations page**: each card names its tags ("On Bedside, Hall", or "On Bedside and 2 more").
Before, it gave a count.

| Rule           | Result | What                                                                                                  |
| -------------- | ------ | ----------------------------------------------------------------------------------------------------- |
| One clear path | Pass   | Choose, then Write to this tag: the only filled button in the card at each step.                      |
| §4 linked rows | Pass   | The picker's lists: 20 / 6 corners, 2 apart (measured below).                                         |
| §5 gaps        | Pass   | The card's body is a flex column (gap 12, like the page's other cards), its buttons a row with gap 8. |
| §13 icons      | Pass   | 40 px chip for the linked item (as in step rows), 18 px in buttons, `bolt` for the card.              |
| §14 writing    | Pass   | Short lines, the reason in one sentence, no jargon ("record" is never shown).                         |

| Shot              | Measured (computed styles, px)                                                                                                                                                                                                                                                                                                                                                                         |
| ----------------- | ------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------------ |
| `tag-linked-360`  | main column padding 16 16 96<br>`.page` gap 16<br>`.cols` gap 16 (stacked under 900 px: 16), `.col` gap 16<br>3 cards, padding 20 22, card head gap 12, 12 below<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>foot gap 8<br>margins: button.icon-btn.back.st margin 1.8 0 0 -8; div.acts margin 0 -8 0 0; div.card-head margin 0 0 12 0 [kit]                 |
| `tag-chore-1200`  | main column padding 24 32 48<br>`.page` gap 16<br>`.cols` gap 16 (stacked under 900 px: 16), `.col` gap 16<br>3 cards, padding 20 22, card head gap 12, 12 below<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>foot gap 8<br>margins: button.icon-btn.back.st margin 1.8 0 0 -8; div.acts margin 0 -8 0 0; div.card-head margin 0 0 12 0 [kit]                 |
| `tag-blank-360`   | main column padding 16 16 96<br>`.page` gap 16<br>`.cols` gap 16 (stacked under 900 px: 16), `.col` gap 16<br>4 cards, padding 20 22, card head gap 12, 12 below<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>margins: button.icon-btn.back.st margin 1.8 0 0 -8; div.card-head margin 0 0 12 0 [kit]; button.icon-btn.st.end margin -6 -8 -6 0               |
| `tag-picker-360`  | dialog floating, 336 wide, radius 28: padding 0, body 20, body gap 16, header gap 12<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>linked list corners 20 20 20 20<br>margins: header margin -20 -20 0 -20 [kit]; div.sec-label margin 2 0 -4 0 [kit]                                                       |
| `tag-chosen-360`  | main column padding 16 16 96<br>`.page` gap 16<br>`.cols` gap 16 (stacked under 900 px: 16), `.col` gap 16<br>4 cards, padding 20 22, card head gap 12, 12 below<br>linked list corners 20 20 6 6 / 6 6 6 6 gap 2 / 6 6 6 6 gap 2 / 6 6 20 20 gap 2<br>foot gap 8<br>margins: button.icon-btn.back.st margin 1.8 0 0 -8; div.card-head margin 0 0 12 0 [kit]; button.icon-btn.st.end margin -6 -8 -6 0 |
| `automations-360` | main column padding 16 16 96<br>`.page` gap 16<br>`.card-grid` gap 12<br>3 cards, padding 20 22, card head gap 12, 12 below<br>margins: div.acts margin auto (pushed to the end); div.card-head margin 0 0 12 0 [kit]                                                                                                                                                                                  |

The negative margins on the Tag page (the back button, the title row's edit button, the Scan again
button) only pull an icon button's 44 px target onto the edge so its icon lines up. They date from
0.1 and are noted in audit-0.1.1 ("Remaining margins pull an icon onto an edge only"). The new card
adds none.

Shots: `screenshots/0.2.2/web/32-tag-linked-360.png` to `37-tag-chosen-360.png`.
