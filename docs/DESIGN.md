# Design of WorkTrack

How WorkTrack looks, why, and how a new page gets the same look without new CSS.

## The idea

Work is a line with stations. It enters in the backlog, moves from stop to stop, and a blocked item waits on a siding. That line is the sign of the product: in the logo, on the sign-in page, at the top of the start page, on every project and on every work item.

Three rules follow from it:

1. **The page is calm, the work has colour.** Menus, lines and buttons stay quiet, so that what needs attention is seen first.
2. **One colour, one meaning.** A colour of a status or an urgency is never used as decoration.
3. **The most important sentence is the headline.** "4 projects need attention", not "Dashboard".

## Colours

| Role | Variable | Use |
|------|----------|-----|
| Petrol | `--brand` | What you can press, and where you are |
| Marigold | `--signal` | What is new or comes next. One thing per view |
| Red | `--danger` | Only what went wrong: overdue, blocked, destructive |
| Deep petrol | `--deep` | One panel per page that carries the most important fact |
| Mist to white | `--canvas`, `--sheet`, `--surface`, `--raised` | Four levels, from the back to the front |

- Status: `.tone-backlog`, `.tone-ready`, `.tone-in_progress`, `.tone-in_review`, `.tone-blocked`, `.tone-completed`. The word always stands beside the colour.
- Urgency of a card: `.heat-calm` to `.heat-burning`, calculated in `src/work/heat.ts`.
- People and projects: one of eight calm hues, chosen from the name (`src/work/hue.ts`), so that a face or a project is found again quickly.

Every colour exists for light and for dark in one `light-dark()` value. Never write a colour in a page.

### Why these

- Blue is the most common colour in technology, and project tools crowd around blue and violet. Petrol keeps the calm of blue and is not mistaken for one of them. [1][2]
- Research links hue and saturation to how competent or exciting a brand seems. It does not name one right colour for project software, so this is a reasoned choice and not a proven one. [3]
- People judge a page within 17 to 50 milliseconds, and prefer simple and familiar layouts. So the structure is familiar (menu left, content right) and the character sits in the line, the type and the colour. [4]
- A menu on the left that folds gives the work more room, as Atlassian found. Fewer lines, smaller icons and a dimmer menu keep the structure felt and not seen, as Linear describes. [5][6]

## Type

Schibsted Grotesk, one family, made for a news group: sturdy in small sizes, with character in large ones, and with a different I, l and 1, which matters for keys such as `PAY-11`. Headlines are large and tight. Everything else uses four sizes: `--text-xs`, `--text-s`, `--text-m`, `--text-l`.

## Parts to reuse

| Need | Use |
|------|-----|
| Top of a page | `Hero`, or `.wide.page` with `.title-row` |
| A surface | `.aside` beside the content, `.panel` on the start page |
| Rows | `.item-list` with `.item-row`. Projects: `ProjectRows` |
| Status | `<span className="status tone-…">` |
| Progress | `.bar` for a share, `Track` for work by status, `Journey` for one item |
| Person, project | `Avatar`, `ProjectMark` |
| Buttons | Plain is the one main action, `.button-quiet` the others, `.button-danger` destroys |
| Views, filters | `.views` switches the view, `.chips` the list in a panel, `.filters` holds fields |
| Form in a dialog | `Dialog` with `Field` and `.actions`. The buttons stay visible while it scrolls |
| Waiting, empty | `Loading`, `.empty-state` |

CSS files in `src/styles/`: `tokens` (values), `base` (elements, fields, dialogs), `shell` (menu, page, sign-in), `parts` (shared parts), then `home`, `work`, `organisation`.

## Movement

Movement tells that something moves: a light runs along stretches that hold work, a card lifts when you take it, bars grow once. `--quick` is for answers to the pointer, `--calm` for changes of place. People who ask their device for less motion get none.

## Words

Short. A label names, a sentence says what to do next. No text explains what the page already shows.

## Check before it is done

- Light and dark, 360, 1280 and 1920 pixels wide, and no page scrolls sideways.
- Keyboard only: the focus is always visible.
- `npm run e2e`: `pages.spec.ts` tests every page for WCAG 2.2 AA in both themes. Add a new page to its list.

## Sources

1. Neil Patel, [Website colour preferences by industry](https://neilpatel.com/marketing-stats/website-color-preferences-by-industry/)
2. Kalungi, [Choosing branding colours for a B2B SaaS company](https://www.kalungi.com/blog/choosing-branding-colors-for-your-b2b-saas-company)
3. Labrecque and Milne, 2012, [Exciting red and competent blue](https://link.springer.com/doi/10.1007/s11747-010-0245-y) (only the abstract was read)
4. Google Research, [Users love simple and familiar designs](https://research.google/blog/users-love-simple-and-familiar-designs-why-websites-need-to-make-a-great-first-impression/)
5. Atlassian, [Introducing the new navigation](https://www.atlassian.com/blog/announcements/introducing-new-navigation)
6. Linear, [How we redesigned the Linear UI](https://linear.app/now/how-we-redesigned-the-linear-ui) and [Behind the latest design refresh](https://linear.app/now/behind-the-latest-design-refresh)
