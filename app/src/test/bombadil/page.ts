// What must always hold on the setup page, whatever anyone taps or types. Run with run.sh, on a
// Portal or emulator whose data may be wrecked: this presses everything, Delete included.
import { always, eventually, now } from "@antithesishq/bombadil";
import { actions, extract, registerCustomAction, weighted } from "@antithesishq/bombadil/browser";
import { clicks, inputs, navigation, scroll, viewports } from "@antithesishq/bombadil/browser/defaults/actions";
export { noUncaughtExceptions, noUnhandledPromiseRejections } from "@antithesishq/bombadil/browser/defaults/properties";

const PAGES = ["Today", "Calendar", "Shopping", "Kids", "More", "Event", "Meals", "Chores", "Routines", "Rewards", "Birthdays", "Timers", "History", "AlarmLog",
  "Shop", "Alarms", "People", "Calendars", "Screen", "Tabs", "Lock", "Backup", "Portals", "AI", "Version", "Menu", "Help"];
// Markup that would leave a mark if the page ever ran it, quotes that would end an onclick, and the long or empty.
const WORDS = ["<img src=x onerror=document.body.dataset.ran=1>", "'),(document.body.dataset.ran=1)//", "\"><b class=ran>x</b>", "O'Brien & \"Co\" \\",
  "Milk, eggs, , milk", "   ", "0", "-5", "\u{1F9B7}\u{1F468}\u200D\u{1F469}\u200D\u{1F467}", "W".repeat(300), "swim every Tuesday 25:99", "31 February", "constructor", "مرحبا",
  "https://example.com/a.ics", "1234", "longenough", "Soup"];
// What people type after tapping +, good and bad, for each kind.
const SAID: [string, string][] = [["Event", "Dentist Tuesday 3pm"], ["Event", "Swimming every Friday 16:00 for 90 minutes"], ["Event", "Party 31 February"], ["Event", "Holiday 24 December"],
  ["Shopping", "Milk, eggs, , milk"], ["Shopping", "<b class=ran>x</b>"], ["Chore", "Bo tidy up Saturday"], ["Chore", "Ann sweep every weekday"], ["Chore", "sweep"],
  ["Routine", "Ann brush teeth morning"], ["Routine", "stretch evening"], ["Meal", "Soup on Friday"], ["Meal", "Toast for breakfast tomorrow"], ["Birthday", "Zoe 12 January 2018"], ["Birthday", "Zoe 30 February"], ["Birthday", "Zoe"]];

// ----- what the page shows -----
const shown = (e: Element) => e.checkVisibility({ visibilityProperty: true });
const view = extract(({ document: d, window: w }) => {
  const all = (q: string) => [...d.querySelectorAll<HTMLElement>(q)].filter(shown), sheet = d.getElementById("sheet")!;
  const wizard = all("#wizard, .wizard").length > 0, hash = decodeURIComponent(w.location.hash.slice(1)) || "Today";
  return {
    ready: !!d.querySelector("#screen h1"), wizard, hash, sheet: !sheet.hidden,
    sideways: d.documentElement.scrollWidth <= w.innerWidth ? [] : [`page ${d.documentElement.scrollWidth}, window ${w.innerWidth}`,
      ...all("body *").filter(e => e.getBoundingClientRect().right > w.innerWidth + 1 || (e.scrollWidth > e.clientWidth + 1 && w.getComputedStyle(e).overflowX === "visible")).slice(-4).map(e => e.outerHTML.slice(0, 150))],
    current: d.querySelectorAll("#bar [aria-current]").length,
    inert: ["screen", "cards", "bar"].filter(id => d.getElementById(id)!.inert).length,
    wrongCards: all("[data-page]").map(c => c.dataset.page!).filter(p => p !== hash),
    nameless: all("button").filter(b => !(b.innerText.trim() || b.getAttribute("aria-label") || b.title)).map(b => b.outerHTML.slice(0, 120)),
    nonsense: (d.body.innerText.match(/.{0,30}(\bundefined\b|\bNaN\b|\[object |Invalid Date|Exception\b|No value for|JSON|at character|\bnull\b).{0,40}/) ?? [""])[0],
    ran: !!d.body.dataset.ran || !!d.querySelector(".ran"),
    waiting: d.getElementById("screen")!.innerText.includes("Asking the Portal"),
  };
});
// `let` at the top of a page script isn't on window, but a global eval sees it.
const data = extract(({ window: w }) => {
  const get = (code: string) => { try { return (w as any).eval(code) ?? null; } catch { return null; } };
  const status: any = get("choreStatus"), routines: any[] = get("routineStatus")?.items ?? [], lists: any[] = get("pageLists") ?? [], rewards: any = get("rewards");
  const ids = [...(status?.chores ?? []), ...routines, ...lists, ...lists.flatMap(l => l.items)].map((x: any) => x.id);
  return {
    backwards: routines.filter(r => r.section === "fixed" && !(r.start < r.end)).length,
    blank: [...(status?.chores ?? []), ...routines].filter((x: any) => !x.title?.trim()).length + lists.filter(l => !l.name?.trim()).length,
    twice: ids.length - new Set(ids).size,
    debts: [...Object.values(status?.stars ?? {}), ...Object.values(rewards?.balances ?? {})].filter((n: any) => !(n >= 0)).length,
  };
});

export const noSidewaysScroll = always(() => view.current.sideways.length === 0);
export const oneMenuButtonIsCurrent = always(() => !view.current.ready || view.current.current === 1);
export const panelBlocksThePageBehindIt = always(() => view.current.inert === (view.current.sheet ? 3 : 0));
// Going back changes the address a moment before the page follows.
export const onlyThisPagesCards = always(eventually(() => view.current.wrongCards.length === 0).within(2, "seconds"));
export const buttonsHaveNames = always(() => view.current.nameless.length === 0);
export const noNonsenseText = always(() => view.current.nonsense === "");
export const typedTextNeverRuns = always(() => !view.current.ran);
export const loadingEnds = always(now(() => view.current.waiting).implies(eventually(() => !view.current.waiting).within(15, "seconds")));
export const savedDataMakesSense = always(() => Object.values(data.current).every(n => n === 0));

// ----- what someone might do -----
const open = registerCustomAction("open", async (_d, w, page: string) => { w.location.hash = page; });
/** Fills a field the way a person does, including dates, times and lists, which random typing can't. */
const fill = registerCustomAction("fill", async (d, _w, nth: number, text: string, pick: number) => {
  const fields = [...d.querySelectorAll<HTMLInputElement | HTMLSelectElement>("input, select, textarea")].filter(e => shown(e) && !e.disabled && !["checkbox", "radio", "file", "range", "color"].includes(e.type) && !(e instanceof HTMLSelectElement && !e.options.length));
  const e = fields[nth % fields.length];
  if (!e) return;
  e.focus();
  e.value = e instanceof HTMLSelectElement ? e.options[pick % e.options.length]?.value ?? ""
    : e.type === "time" ? ["", "00:00", "07:30", "16:00", "23:59"][pick % 5]
    : e.type === "date" ? ["", "1999-12-31", "2027-01-01", "2028-02-29", "2099-01-01"][pick % 5]
    : e.type === "number" ? ["", "0", "-1", "7", "1e9"][pick % 5] : text;
  for (const t of ["input", "change"]) e.dispatchEvent(new Event(t, { bubbles: true }));
});

// Every choice is listed, rather than drawn here, so that a failing run can be repeated.
const say = registerCustomAction("say", async (d, _w, kind: string, text: string) => {
  if (d.getElementById("sheet")!.hidden) d.querySelector<HTMLElement>("#float [aria-label='Add something']")?.click();
  const sheet = d.getElementById("sheet")!, typed = () => d.getElementById("typed") as HTMLInputElement | null;
  [...sheet.querySelectorAll("button")].find(b => b.textContent === kind)?.click();
  if (!typed()) return;
  typed()!.value = text;
  typed()!.form!.requestSubmit();
});
const upload = registerCustomAction("upload", async (d, w, nth: number, good: boolean) => {
  const fields = d.querySelectorAll<HTMLInputElement>("input[type=file]"), e = fields[nth % fields.length], files = new (w as any).DataTransfer();
  const c = d.createElement("canvas"); c.width = c.height = 20;
  const photo = await new Promise<Blob | null>(done => c.toBlob(done, "image/jpeg"));
  files.items.add(new (w as any).File([good ? photo : "not a photo"], "a.jpg", { type: "image/jpeg" }));
  e.files = files.files;
  e.dispatchEvent(new Event("change", { bubbles: true }));
});

export const person = weighted([
  [60, clicks],
  [25, actions(() => WORDS.flatMap((text, i) => Array.from({ length: 12 }, (_, nth) => fill(nth, text, i))))],
  [12, actions(() => PAGES.map(p => open(p)))],
  [6, actions(() => SAID.map(s => say(...s)))], [2, actions(() => [0, 1, 2, 3].flatMap(n => [upload(n, true), upload(n, false)]))],
  [8, inputs], [5, navigation], [5, scroll], [3, viewports],
]);
