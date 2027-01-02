// The phone app: navigation, the everyday screens, typing and talking. The settings cards and the
// code that saves them are in config.html; this file decides which of them are on screen.

const el = id => document.getElementById(id);
const svg = (d, s = 24) => `<svg aria-hidden="true" width="${s}" height="${s}" viewBox="0 0 24 24" fill="none" stroke="currentColor" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"><path d="${d}"/></svg>`;
const ICON = {
  Today: 'M3 11l9-8 9 8v9a1 1 0 0 1-1 1h-5v-6H9v6H4a1 1 0 0 1-1-1z', Calendar: 'M4 6h16v14H4zM4 10h16M8 3v4M16 3v4',
  Shopping: 'M9 6h11M9 12h11M9 18h11M4 6h.01M4 12h.01M4 18h.01', Kids: 'M12 3l2.7 5.6 6.1.8-4.5 4.2 1.1 6.1L12 16.8l-5.4 2.9 1.1-6.1L3.2 9.4l6.1-.8z',
  Meals: 'M7 3v18M4 3v5a3 3 0 0 0 6 0V3M17 21V3c-3 2-3 8 0 10', Routines: 'M4 12a8 8 0 1 0 8-8M12 8v4l3 2M4 4v4h4',
  Chores: 'M9 4h6v3H9zM9 5H5v16h14V5h-4M8 14l3 3 5-6', Rewards: 'M4 11h16v10H4zM3 7h18v4H3zM12 7v14M12 7C9 7 7 6 7 4.5S10 2.5 12 7c2-4.5 5-4 5-2.5S15 7 12 7',
  Birthdays: 'M4 21h16M5 21v-9h14v9M5 16c2 2 3 2 4.7 0 1.6 2 3 2 4.6 0 1.7 2 2.7 2 4.7 0M12 12V8M12 5V3',
  History: 'M4 20V10M10 20V4M16 20v-7M21 20H3',
  Timers: 'M12 9v4l3 2M9 2h6M12 21a8 8 0 1 0 0-16 8 8 0 0 0 0 16z', More: 'M4 12h2M11 12h2M18 12h2',
  mic: 'M12 3a3 3 0 0 1 3 3v5a3 3 0 0 1-6 0V6a3 3 0 0 1 3-3zM5 11a7 7 0 0 0 14 0M12 18v3', plus: 'M12 5v14M5 12h14', tick: 'M5 12l5 5 9-10', sync: 'M20 11a8 8 0 0 0-14-4.5L4 9M4 4v5h5M4 13a8 8 0 0 0 14 4.5l2-2.5M20 20v-5h-5', on: 'M9 6l6 6-6 6', back: 'M15 6l-6 6 6 6'};

/** Every page but the main screens: its title, one line about it, and what to load for it. */
const PAGES = {
  Event: ['Event', 'New events also reach Google or Apple Calendar.'],
  Meals: ['Meals', 'What the family is eating this week.', () => loadMeals()],
  Routines: ['Routines', 'Daily habits that start fresh each morning. No stars, just ticks.', () => loadRoutines()],
  Chores: ['Chores', 'Jobs that earn stars. Set times if you want the Portal to ring.', () => loadChores()],
  Rewards: ['Rewards', 'What stars can buy. Children ask on the Portal, and you say yes or no.', () => rewardAct()],
  Birthdays: ['Birthdays', 'Shown every year, with a countdown for the last 30 days.', () => birthdayAct()],
  AlarmLog: ['Alarm log', 'What was due to ring, and what happened. It goes back two weeks.', () => loadAlarmLog()],
  History: ['History', 'What was done on time, late or missed. It goes back 30 days at most.', () => loadHistory()],
  Timers: ['Timers', 'They count down on the Portal and ring there.', () => timerAct()],
  Shop: ['Your shops', 'Each shop has its own aisles, in the order you walk them.', () => aisleAct()],
  Alarms: ['Alarms', 'The Portal rings until someone taps Stop or Snooze.', () => loadAlarm()],
  People: ['People', 'Everyone who has chores, routines or a colour on the Portal.', () => loadMembers()],
  Calendars: ['Calendars', 'What the Portal shows, and where new events are saved.'],
  Screen: ['Screen', 'How the Portal looks.'],
  Tabs: ['Portal tabs', 'Turn off what your family does not use.'],
  Lock: ['Phones and locks', 'Who can change things, on a phone and on the Portal.', () => loadPairing()],
  Backup: ['Backup', 'A locked copy in your own Google Drive.', () => loadBackup()],
  Portals: ['Other Portals', 'Keep more than one Portal in step, or move to a new one.', () => loadSync()],
  AI: ['AI and voice', 'Optional. It uses your own free Google AI key, and powers the mic.', () => loadAi()],
  Menu: ['Menu', 'Choose what the menu shows. Every phone and computer keeps its own choice.'],
  Version: ['Version', 'What this Portal runs, and the latest release.', () => loadVersion()],
  Help: ['Help', 'Tap ? on any screen for help with just that screen.'],
};
const MAIN = {Today: today, Calendar: calendar, Shopping: shopping, Kids: kids, More: more};
const CHOICES = ['Today', 'Calendar', 'Shopping', 'Kids', 'Meals', 'Chores', 'Routines', 'Rewards', 'Birthdays', 'Timers', 'History'];

const TIPS = {
  Today: ['Tap a circle when a job is done. Undo appears for a few seconds.', 'Tap + to type something, or the mic to say it.', 'When a child asks for a reward, answer Yes or No here.'],
  Calendar: ['Switch between Day, Week and Month at the top, and use the arrows to move.', 'Tap Sync to fetch changes now. Otherwise the Portal does it every 15 minutes or so. Google can be slow to pass on changes made elsewhere.', 'Tap a day to see what is on.', 'Tap an event to change or remove it. Repeating events can only be renamed.', 'No Edit button? That calendar is view-only. Connect it under More, Calendars.'],
  Shopping: ['Tap an item once it is in the trolley.', 'Choose the shop you are in to put the list in the order you walk it.', 'Something in the wrong aisle? Tap ⋯ next to it. The app remembers, for that shop.', 'Add more shops, or a photo of a store map, under Your shops.'],
  Kids: ['Chores earn stars. Routines are daily habits and earn none.', 'Tick things off here or on the Portal, whichever is nearer.', 'Tap Rewards to set what stars can buy.'],
  More: ['Everything else lives here, including all settings.', 'Choose what the menu shows under Menu.'],
  Chores: ['Pick two or more people to make them take turns.', 'Start rings when it is time to begin. Done by rings only if it is not ticked off.', 'Chore alarms also need to be on under More, Alarms.'],
  Routines: ['Morning, afternoon and evening each reset every day.', 'Fixed time gives an item its own start and end, and rings at the start.', 'Routines only show on the Portal if their tab is on, under More, Portal tabs.'],
  AlarmLog: ['Did not ring means the time came and nothing sounded. The Portal may have been off, or the calendar not running.', 'Not needed means it was ticked off, moved, deleted or switched off before its time.', 'Test alarms and timers are not listed.'],
  History: ['Late means ticked off after its Done by time. Set those under Chores, and under Alarms for routines.', 'Times are when someone tapped it, here or on the Portal, not when the job was really done.', 'Something with no Done by time is never late, only done or missed.'],
  Meals: ['Type a dish and press Enter.', 'Use the exact name of a recipe to link it.'],
  Alarms: ['If nothing rings, check that the calendar is ticked under Calendars.', 'All-day events never ring.', 'Test alarm rings the Portal at its real volume.'],
};
const HELP = [
  ['Things to type or say', ['Dentist Tuesday 3pm', 'Adds an event'], ['Swimming every Thursday 5pm', 'Adds an event that repeats'], ['Milk, eggs, bananas', 'Adds three items to the shopping'], ['Bo tidy your room Saturday', 'Gives Bo a chore'], ['Ann brush teeth morning', 'Adds a daily routine'], ['Chicken wraps on Friday', 'Plans a meal']],
  ['From any calendar app', ['groceries: milk', 'An event with this title goes to the shopping instead'], ['todo: call the plumber', 'Goes to the To-Do list'], ['chore: Bo water the plants', 'Gives Bo a chore on that day']],
  ['Common questions', ['Chore or routine?', 'Chores earn stars. Routines are daily habits.'], ['Why did it ring twice?', 'It has a start and a finish time. Tick it off to stop the second one.'], ['Added in Google but not on the Portal?', 'Google can take a few hours to pass it on. Events added here show within minutes.'], ['The mic does nothing', 'It needs AI turned on, under More, AI and voice. It also needs the secure address, which the mic button sets up.']],
];

// ----- small helpers -----
const store = { // private browsing can refuse storage
  get(k, d) { try { return JSON.parse(localStorage.getItem(k)) ?? d; } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) {} }};
const sending = new Map();
/** Asks the Portal for something, or sends it something. A second tap while it's on its way shares the first one's answer. */
function call(path, body) {
  const json = body && JSON.stringify(body), key = path + json;
  if (!body) return ask(path);
  if (!sending.has(key)) sending.set(key, ask(path, json).finally(() => sending.delete(key)));
  return sending.get(key);
}
async function ask(path, json) {
  const r = await fetch(path, json && {method: 'POST', body: json});
  const data = await r.json().catch(() => ({}));
  if (!r.ok) throw new Error(data.error || 'The Portal did not answer');
  return data;
}
const dayName = (d, style = 'long') => d.toLocaleDateString([], {weekday: style, day: 'numeric', month: style === 'long' ? 'long' : 'short'});
const time = ms => new Date(ms).toLocaleTimeString([], {hour: '2-digit', minute: '2-digit'});
const friendly = iso => { const d = noon(iso), n = new Date(); return iso === Quick.iso(n) ? 'today' : iso === Quick.iso(Quick.plus(n, 1)) ? 'tomorrow' : dayName(d); };
const dayFirst = () => new Intl.DateTimeFormat().formatToParts().find(p => /day|month/.test(p.type)).type === 'day';

let toastTimer;
/** A line at the bottom, with an optional button such as Undo. */
function toast(text, label, action) {
  clearTimeout(toastTimer);
  const t = el('toast');
  t.innerHTML = `<span>${esc(text)}</span>${label ? `<button>${esc(label)}</button>` : ''}`;
  if (label) t.querySelector('button').onclick = () => { t.hidden = true; action(); };
  t.hidden = false;
  toastTimer = setTimeout(() => { t.hidden = true; }, label ? 6000 : 4000);
}
const tickRow = (done, text, note, onclick) => `<button class="plain tick" aria-pressed="${!!done}" onclick="${onclick}"><span class="box">${svg(ICON.tick, 18)}</span><span class="what">${esc(text)}</span>${note ? `<span class="note">${esc(note)}</span>` : ''}</button>`;
const menuRow = (id, name, note) => `<button class="plain menu-row" onclick="go('${id}')"><span class="what">${esc(name)}<small>${esc(note)}</small></span>${svg(ICON.on, 20)}</button>`;

// ----- what the screens show, fetched together -----
let rewards = {rewards: [], requests: [], balances: {}, members: []}, weather = {}, birthdays = [];
const LOAD = {
  events: async () => { upcoming = await call('/api/events'); },
  calendar: async () => {
    weekStart = (await call('/api/layout')).weekStartResolved - 1;
    const dates = calDates(), from = Quick.iso(dates[0]), list = await call(`/api/events?from=${from}&days=${dates.length}`);
    if (Quick.iso(calDates()[0]) === from) onScreen = list; // or someone has moved on since
    synced = await call('/api/sync');
  },
  chores: async () => { choreStatus = await call('/api/chores'); },
  routines: async () => { routineStatus = await call('/api/routines'); },
  rewards: async () => { rewards = await call('/api/rewards'); },
  meals: async () => { mealState = await call('/api/meals'); },
  shops: async () => { shops = (await call('/api/aisles')).shops; },
  lists: async () => { pageLists = await call('/api/lists'); },
  timers: () => timerAct(), // it keeps looking while something rings
  weather: async () => { weather = await call('/api/weather'); },
  birthdays: async () => { birthdays = await call('/api/birthdays'); },
};
const NEEDS = {Today: ['events', 'chores', 'routines', 'rewards', 'meals', 'lists', 'timers', 'weather', 'birthdays'], Calendar: ['calendar'], Shopping: ['lists', 'shops'], Kids: ['chores', 'routines', 'rewards']};
let loaded = new Set();
async function refresh() {
  const p = page(), now = Quick.iso(new Date());
  if (now !== lastToday) { if (day === lastToday) day = now; lastToday = now; } // left open overnight
  if (!NEEDS[p]) return;
  const results = await Promise.allSettled(NEEDS[p].map(k => LOAD[k]()));
  const failed = results.find(r => r.status === 'rejected');
  if (!failed) loaded.add(p); else toast(failed.reason instanceof TypeError ? 'Can’t reach the Portal. Is this phone on the home Wi-Fi?' : failed.reason.message, 'Try again', refresh);
  if (page() === p) draw();
}

// ----- moving around: the address holds the page, so the phone's Back button works -----
const page = () => { const h = decodeURIComponent(location.hash.slice(1)); return MAIN[h] || PAGES[h] ? h : 'Today'; };
let tab = 'Today';
let arrive = null; // runs once, when the next page is on screen
function go(name, then) { arrive = then; if (page() === name) enter(); else location.hash = name; }
function back() { if (history.length > 1 && moved) history.back(); else go('More'); }
let moved = false;
const SIDE = matchMedia('(min-width: 720px)');
/** The pages picked for the menu: any number down the side of a wide window, up to four along the bottom of a phone. */
const picked = () => SIDE.matches ? CHOICES.filter(n => store.get('sideMenu', CHOICES).includes(n))
  : store.get('menu', ['Today', 'Calendar', 'Shopping', 'Kids']).filter(n => CHOICES.includes(n)).slice(0, 4);
let menu = picked(); // the ones that fit
function drawMenu() {
  const bar = el('bar');
  menu = picked();
  bar.innerHTML = [...menu, 'More'].map(n => `<button onclick="go('${n}')">${svg(ICON[n])}${n}</button>`).join('');
  while (SIDE.matches && menu.length > 1 && bar.scrollHeight > bar.clientHeight) bar.children[menu.pop() && menu.length].remove();
  if (menu.includes(page())) tab = page();
  bar.children[menu.includes(tab) ? menu.indexOf(tab) : menu.length].setAttribute('aria-current', 'page');
}
/** A new window size only needs a new page if other buttons fit now: More lists the rest. */
window.addEventListener('resize', () => { const was = menu.join(); drawMenu(); if (menu.join() !== was) draw(); });

function enter() {
  const p = page();
  closeSheet(); window.scrollTo(0, 0);
  if (p !== 'Event' && evEditing) editEvent(null);
  if (menu.includes(p)) tab = p;
  else if (['More', 'Alarms', 'AlarmLog', 'People', 'Calendars', 'Screen', 'Tabs', 'Lock', 'Backup', 'Portals', 'AI', 'Version', 'Menu', 'Help'].includes(p)) tab = 'More';
  document.querySelectorAll('[data-page]').forEach(c => { c.hidden = c.dataset.page !== p; });
  draw();
  if (PAGES[p]?.[2]) PAGES[p][2]();
  if (p === 'Event' && !evEditing) editEvent(null);
  const then = arrive; arrive = null; then?.();
  refresh();
}
window.addEventListener('hashchange', () => { moved = true; enter(); });

// Drawing replaces every button, so these find the one that was in use again.
const doing = e => e.getAttribute('onclick') || e.getAttribute('onchange') || e.name;
function place() {
  const a = document.activeElement, box = a?.closest('#screen, #bar');
  return box && doing(a) && {box: box.id, doing: doing(a), from: a.selectionStart, to: a.selectionEnd};
}
function returnTo(p) {
  if (!p) return;
  const e = [...el(p.box).querySelectorAll('button, input, select')].find(e => doing(e) === p.doing);
  e?.focus({preventScroll: true});
  if (e?.type === 'text') e.setSelectionRange(p.from, p.to);
}

/** Draws the page, keeping the focus and anything half typed. */
function draw() {
  const at = place(), typed = document.querySelector('#screen .said input')?.value;
  drawPage();
  const box = document.querySelector('#screen .said input');
  if (box && typed) box.value = typed;
  returnTo(at);
}
function drawPage() {
  const p = page(), main = MAIN[p], cards = [...document.querySelectorAll('.card[data-page]')].filter(c => c.offsetParent).length;
  el('cards').classList.toggle('one', cards < 2);
  el('cards').style.setProperty('--count', Math.min(3, cards) || 1);
  drawMenu();
  if (!main) {
    const [title, intro] = PAGES[p];
    el('screen').innerHTML = `<div class="head sub-page">${menu.includes(p) ? '<span style="width:4px"></span>' : `<button class="round" style="background:none;color:inherit" aria-label="Back" onclick="back()">${svg(ICON.back)}</button>`}
      <h1 style="flex:1">${title}</h1>${helpButton}</div>${cards === 1 && !['Event', 'Chores', 'Routines'].includes(p) ? '' : `<p class="sub">${intro}</p>`}${p === 'Menu' ? menuEditor() : p === 'Help' ? helpPage() : ''}`;
    return;
  }
  const waiting = NEEDS[p] && !loaded.has(p);
  const [title, sub, body] = waiting ? [p, '', '<div class="empty">Asking the Portal…</div>'] : main();
  el('screen').innerHTML = `<div class="head"><div style="flex:1"><h1>${title}</h1>${sub ? `<p>${esc(sub)}</p>` : ''}</div>${addButtons}${p === 'Calendar' ? syncButton() : ''}${helpButton}</div>${body}`;
  tickTimers();
}
const addButtons = `<div id="float"><button class="mic" aria-label="Say it" onclick="talk()">${svg(ICON.mic, 26)}</button><button aria-label="Add something" onclick="addSheet()">${svg(ICON.plus, 28)}</button></div>`;
const helpButton = '<button class="ghost round" aria-label="Help with this screen" onclick="helpSheet()">?</button>';

// ----- Today -----
/** The chores or routine items that are for today. */
const forToday = items => {
  const now = new Date(), iso = Quick.iso(now);
  return items.filter(c => c.oneTime ? c.date === iso : (c.days || []).includes(now.getDay() + 1));
};
const ofSection = (items, sec) => items.filter(c => (c.section || 'morning') === sec).sort((a, b) => (a.start || '').localeCompare(b.start || ''));
/**
 * Everyone's routines for today: each part of the day once, and on a wide screen a column for each
 * person. Nothing at all if the family has none.
 */
function routinesToday() {
  if (!routineStatus.items.length) return '';
  const known = routineStatus.members.map(m => m.id), mine = forToday(routineStatus.items), done = c => routineStatus.doneToday.includes(c.id);
  const people = [...routineStatus.members.map(m => [m.name, m.color, mine.filter(c => c.memberId === m.id)]), ['Anyone', '#8b949e', mine.filter(c => !known.includes(c.memberId))]].filter(([, , list]) => list.length);
  if (!people.length) return '<div class="card full"><h2>Routines today</h2>No routines today</div>';
  return `<div class="card full"><h2>Routines today</h2><div class="plan" style="--people:${people.length}">
    <div class="who"><span></span>${people.map(([name, color, list]) => `<div><i style="background:${esc(color)}"></i><b>${esc(name)}</b><span class="note">${list.filter(done).length} of ${list.length} done</span></div>`).join('')}</div>
    ${Object.keys(SECTION_ICON).filter(sec => ofSection(mine, sec).length).map(sec => `<section><h3>${SECTION_ICON[sec]} ${SECTION_NAME[sec]}</h3>${people.map(([name, , list]) => `<div>${ofSection(list, sec).map(c =>
      `<button class="plain tick" aria-pressed="${done(c)}" onclick="tick('routines', '${esc(c.id)}')"><span class="box">${svg(ICON.tick, 18)}</span><span class="what">${esc(c.title)}${routineTime(c) ? `<small>${esc(routineTime(c))}</small>` : ''}</span><span class="note whose">${esc(name)}</span></button>`).join('')}</div>`).join('')}</section>`).join('')}</div></div>`;
}
/** Whose birthday is next, as one of the boxes. */
function birthdayBox() {
  const b = birthdays[0];
  if (!b) return '';
  const days = Math.round((noon(b.date) - noon(Quick.iso(new Date()))) / 864e5);
  return `<button class="plain card last" onclick="go('Birthdays')"><h2>Next birthday</h2><span>🎂 ${esc(b.title)}</span><span class="note">${days < 1 ? 'Today!' : days === 1 ? 'Tomorrow' : `In ${days} days, ${noon(b.date).toLocaleDateString([], {day: 'numeric', month: 'long'})}`}</span></button>`;
}
function today() {
  const now = Date.now(), iso = Quick.iso(new Date());
  const next = upcoming.find(e => !e.allDay && e.end > now);
  const allDay = upcoming.filter(e => e.allDay && e.start <= now && e.end > now);
  const mins = next && Math.round((next.start - now) / 60000);
  const until = !next ? '' : mins <= 0 ? 'Now' : mins < 60 ? `Next, in ${mins} minute${mins === 1 ? '' : 's'}` : Quick.iso(new Date(next.start)) === iso ? 'Next today' : 'Next, ' + friendly(Quick.iso(new Date(next.start)));
  const asks = rewards.requests.filter(q => q.status === 'pending');
  const who = id => (rewards.members.find(m => m.id === id) || {name: 'Someone'}).name;
  const chores = forToday(choreStatus.chores), dinner = mealState.plan.find(m => m.date === iso && m.slot === 'dinner');
  const list = groceryList(), left = list ? list.items.filter(i => !i.done).length : 0;
  // Boxes of one size that fill their rows: up to five in one row on a computer, more in two.
  const boxes = 4 + allDay.length + asks.length + (ringing ? 1 : 0) + (timers.length ? 1 : 0) + (birthdays.length ? 1 : 0);
  return ['Today', dayName(new Date()) + (weather.summary ? ', ' + weather.summary : ''), `
    <div class="cols today${boxes % 2 ? ' odd' : ''}" style="--boxes:${boxes < 6 ? boxes : Math.ceil(boxes / 2)}">${store.get('tipSeen') ? '' : `<div class="card tip full"><strong>New here?</strong><div style="font-size:15px">Tap + and type “milk” or “dentist Tuesday 3pm”, or tap the mic and say it.</div>
      <button class="link" onclick="go('Help')">Show me how</button><button class="link" style="color:var(--muted)" onclick="store.set('tipSeen', true); draw()">Got it</button></div>`}
    ${next ? `<button class="plain card next" onclick="showDay('${Quick.iso(new Date(next.start))}')"><small>${until}</small><b>${esc(next.title)}</b><small>${time(next.start)} to ${time(next.end)}, ${esc(next.feed)}</small></button>`
      : '<div class="card next"><b>Nothing coming up</b><small>Tap + to add something</small></div>'}
    ${allDay.map(e => `<div class="card">${esc(e.title)}<span class="note">All day</span></div>`).join('')}
    ${asks.map(q => `<div class="card" style="display:flex;align-items:center;gap:8px"><div class="what"><b>${esc(who(q.memberId))} wants: ${esc(q.title)}</b><small>Costs ${q.cost} stars</small></div>
      <button class="ghost" onclick="answer('${esc(q.id)}', false)">No</button><button onclick="answer('${esc(q.id)}', true)">Yes</button></div>`).join('')}
    ${ringing ? `<div class="card" style="display:flex;align-items:center;gap:8px"><div class="what"><b>Ringing on the Portal</b></div><button onclick="stopRinging()">Stop</button></div>` : ''}
    ${timers.length ? `<div class="card"><h2>Timers</h2>${timers.map(t => `<button class="plain tick" onclick="go('Timers')"><span class="what">${esc(t.label)}</span><span class="note" data-timer="${esc(t.id)}"></span></button>`).join('')}</div>` : ''}
    <div class="card"><h2>Chores today</h2>${chores.map(c => tickRow(choreStatus.doneToday.includes(c.id), c.title, memberName(c.memberId), `tick('chores', '${esc(c.id)}')`)).join('') || 'No chores today'}</div>
    <div class="two"><button class="card" onclick="go('Meals')"><h2>Dinner</h2>${esc(dinner ? dinner.text : 'Not planned')}</button>
      <button class="card" onclick="go('Shopping')"><h2>Shopping</h2>${left ? left + ' to buy' : 'All done'}</button></div>
    ${birthdayBox()}
    ${routinesToday()}</div>`];
}
async function stopRinging() {
  try { await call('/api/eventalarm', {action: 'stop'}); } catch (e) { toast(e.message); }
  setTimeout(timerAct, 500); // it stops just after the reply
}
async function answer(requestId, ok) {
  try { rewards = await call('/api/rewards', {action: 'decide', requestId, ok}); draw(); toast(ok ? 'Said yes' : 'Said no'); }
  catch (e) { toast(e.message); refresh(); }
}
async function tick(kind, id, undoing) {
  const chores = kind === 'chores';
  try {
    const st = await call('/api/' + kind, {action: 'toggle', [chores ? 'choreId' : 'itemId']: id});
    if (chores) choreStatus = st; else routineStatus = st;
    const item = (chores ? st.chores : st.items).find(c => c.id === id);
    if (st.doneToday.includes(id) && !undoing) toast(`${item?.title ?? 'Item'} ticked off`, 'Undo', () => tick(kind, id, true));
    if (chores) LOAD.rewards().then(draw, () => {});
    draw();
  } catch (e) { toast(e.message); }
}

// ----- Calendar: a day, a week or a month -----
let day = Quick.iso(new Date()), lastToday = day, onScreen = [], weekStart = 1; // 0 is Sunday
let synced = {at: 0, problems: []}, syncing = false;
const syncButton = () => `<button class="ghost sync${syncing ? ' busy' : ''}" ${syncing ? 'aria-busy="true"' : ''} onclick="syncNow()">${svg(ICON.sync, 20)}${syncing ? 'Syncing' : 'Sync'}</button>`;
/** Has the Portal fetch its calendars now, and waits for the result. */
async function syncNow() {
  if (syncing) return;
  syncing = true;
  if (page() === 'Calendar') draw(); else toast('Syncing…');
  try {
    const {from} = await call('/api/sync', {}), end = Date.now() + 60000;
    do {
      await new Promise(r => setTimeout(r, 700));
      synced = await call('/api/sync');
    } while (synced.at < from && Date.now() < end);
    toast(synced.at < from ? 'Still syncing. Look again in a minute' : synced.problems.length ? synced.problems.join('. ') : 'Calendars are up to date');
  } catch (e) { toast(e.message); }
  syncing = false;
  if (page() === 'Calendar') await refresh();
}
const VIEWS = ['Day', 'Week', 'Month'];
const calView = () => VIEWS.includes(store.get('calView')) ? store.get('calView') : 'Day';
const noon = iso => new Date(iso + 'T12:00');
const weekOf = d => Quick.plus(d, -((d.getDay() - weekStart + 7) % 7));
function showDay(iso) { store.set('calView', 'Day'); day = iso; go('Calendar'); }

/** Every date in view: a month fills whole weeks. */
function calDates() {
  const d = noon(day);
  if (calView() !== 'Month') return [...Array(7).keys()].map(i => Quick.plus(weekOf(d), i));
  const from = weekOf(new Date(d.getFullYear(), d.getMonth(), 1)), last = new Date(d.getFullYear(), d.getMonth() + 1, 0);
  const weeks = Math.ceil((Math.round((last - from) / 864e5) + 1) / 7);
  return [...Array(weeks * 7).keys()].map(i => Quick.plus(from, i));
}
const onDay = iso => { const from = new Date(iso + 'T00:00').getTime(), to = Quick.plus(new Date(from), 1).getTime(); return onScreen.map((e, i) => [e, i]).filter(([e]) => e.start < to && Math.max(e.end, e.start + 1) > from); };
const eventCard = ([e, i]) => `<div class="card" style="display:flex;align-items:center;gap:14px"><span class="dot" style="background:${esc(e.color)}"></span>
  <span class="what"><b>${esc(e.title)}</b><small>${e.allDay ? 'All day' : time(e.start) + ' to ' + time(e.end)}, ${esc(e.feed)}${e.recurring ? ', repeats' : ''}</small></span>
  ${e.canChange ? `<button class="link" style="margin:0" aria-label="Edit ${esc(e.title)}" onclick="openEvent(${i})">Edit</button>` : ''}</div>`;
function calendar() {
  const view = calView(), month = view === 'Month', dates = calDates(), now = Quick.iso(new Date()), d = noon(day);
  const short = x => x.toLocaleDateString([], {day: 'numeric', month: 'short'});
  const title = month ? d.toLocaleDateString([], {month: 'long', year: 'numeric'}) : `${short(dates[0])} to ${short(dates[6])}`;
  const cell = (x, i) => { const iso = Quick.iso(x); return `<button class="day${iso === now ? ' now' : ''}${month && x.getMonth() !== d.getMonth() ? ' other' : ''}" aria-pressed="${iso === day}" aria-label="${esc(dayName(x))}${onDay(iso).length ? ', has events' : ''}" onclick="pickDay('${iso}')">${i < 7 ? x.toLocaleDateString([], {weekday: 'short'}) : ''}<b>${x.getDate()}</b><i style="visibility:${onDay(iso).length ? 'visible' : 'hidden'}"></i>${month ? onDay(iso).slice(0, 3).map(([e]) => `<span class="ev" style="border-color:${esc(e.color)}">${esc(e.title)}</span>`).join('') + (onDay(iso).length > 3 ? `<span class="ev">+${onDay(iso).length - 3} more</span>` : '') : ''}</button>`; };
  const section = iso => { const list = onDay(iso); return `<section><h2 class="date">${esc(dayName(noon(iso)))}${iso === now ? ', today' : ''}</h2>${list.map(eventCard).join('') || '<div class="note" style="margin-bottom:14px">Nothing planned</div>'}</section>`; };
  return ['Calendar', synced.problems.length ? synced.problems.join('. ') : synced.at ? 'Synced at ' + time(synced.at) : '', `
    <div class="views" role="group" aria-label="Show">${VIEWS.map(v => `<button aria-pressed="${v === view}" onclick="setView('${v}')">${v}</button>`).join('')}</div>
    <div class="period"><button class="ghost round" aria-label="Earlier" ${canMove(-1) ? '' : 'disabled'} onclick="moveCal(-1)">${svg(ICON.back)}</button><b>${esc(title)}</b>
      ${dates.some(x => Quick.iso(x) === now) ? '' : `<button class="ghost" onclick="pickDay('${now}')">Today</button>`}<button class="ghost round" aria-label="Later" ${canMove(1) ? '' : 'disabled'} onclick="moveCal(1)">${svg(ICON.on)}</button></div>
    ${view === 'Week' ? `<div class="week">${dates.map(x => section(Quick.iso(x))).join('')}</div>` : `<div class="${month ? 'month' : ''}"><div class="days">${dates.map(cell).join('')}</div>${section(day)}</div>`}
    <button class="ghost options" onclick="newEvent()">Add with all the options</button>`];
}
/** Shows other dates, straight away if they are already here. */
function showDates(change) {
  const before = String(calDates());
  change(); draw();
  if (String(calDates()) !== before) refresh();
}
const setView = v => showDates(() => store.set('calView', v));
const pickDay = iso => showDates(() => { day = iso; });
function otherPeriod(by) {
  const d = noon(day);
  if (calView() !== 'Month') return Quick.plus(d, by * 7);
  return new Date(d.getFullYear(), d.getMonth() + by, Math.min(d.getDate(), new Date(d.getFullYear(), d.getMonth() + by + 1, 0).getDate()));
}
// The Portal keeps five weeks back and about six months ahead.
const canMove = by => { const x = otherPeriod(by), now = new Date(); return x > Quick.plus(now, -36) && x < Quick.plus(now, 180); };
const moveCal = by => showDates(() => { day = Quick.iso(otherPeriod(by)); });
/** Arrows either side of a day, within [first] to [last]. [move] is the name of what the arrows call. */
const dayNav = (iso, first, last, move) => `<div class="period"><button class="ghost round" aria-label="Day before" ${iso > first ? '' : 'disabled'} onclick="${move}(-1)">${svg(ICON.back)}</button>
  <b>${esc(iso === Quick.iso(new Date()) ? 'Today' : dayName(noon(iso)))}</b><button class="ghost round" aria-label="Day after" ${iso < last ? '' : 'disabled'} onclick="${move}(1)">${svg(ICON.on)}</button></div>`;

// ----- what was late or missed -----
let past = null, pastDay = Quick.iso(new Date());
async function loadHistory() {
  try { past = await call('/api/history'); renderHistory(); }
  catch (e) { el('historyBox').innerHTML = `<div class="card empty">${esc(e.message)}</div>`; }
}
const movePast = by => { pastDay = Quick.iso(Quick.plus(noon(pastDay), by)); renderHistory(); };
const howItWent = t => {
  const by = t.by ? `By ${clock(t.by)}` : '', done = t.at ? 'Done ' + time(t.at) : 'Done', m = t.lateMinutes;
  return {DONE: ['good', done, by], LATE: ['late', done, `${m >= 60 ? Math.floor(m / 60) + ' h ' + m % 60 : m} min late`], MISSED: ['bad', 'Missed', by],
    OVERDUE: ['bad', 'Not done yet', by], TODO: ['', 'To do', by]}[t.state];
};
function renderHistory() {
  const today = Quick.iso(new Date()), from = Quick.iso(Quick.plus(new Date(), -6)), first = past.days[0].date;
  if (pastDay > today || pastDay < first) pastDay = today;
  const shown = past.days.find(d => d.date === pastDay), week = past.days.filter(d => d.date >= from).flatMap(d => d.tasks), known = past.members.map(m => m.id);
  const total = id => {
    const n = s => week.filter(t => (id ? t.memberId === id : !known.includes(t.memberId)) && t.state === s).length;
    return `<div class="note" style="margin-top:10px">Last 7 days: ${n('DONE') + n('LATE')} done, ${n('LATE')} of them late, ${n('MISSED')} missed</div>`;
  };
  el('historyBox').innerHTML = dayNav(pastDay, first, today, 'movePast') + `<div class="cols">${kidCards(past.members, shown ? shown.tasks : [], m => ['', total(m.id)], mine => ['chore', 'routine'].map(kind => {
    const part = mine.filter(t => t.kind === kind).sort((a, b) => (a.by || '99').localeCompare(b.by || '99'));
    return part.length ? `<h3 class="part">${kind === 'chore' ? '⭐ Chores' : '🔁 Routines'}</h3>` + part.map(t => { const [look, what, more] = howItWent(t); return `<div class="cal-row">
      <span style="font-size:20px">${esc(t.icon)}</span><div class="grow cal-name">${esc(t.title)}</div><span class="went ${look}">${esc(what)}${more ? `<small>${esc(more)}</small>` : ''}</span></div>`; }).join('') : '';
  }).join(''))}</div>`;
}
// ----- what rang -----
let rings = null, ringDay = Quick.iso(new Date());
async function loadAlarmLog() {
  try { rings = await call('/api/alarmlog'); renderAlarmLog(); }
  catch (e) { el('alarmLogBox').innerHTML = `<div class="card empty">${esc(e.message)}</div>`; }
}
const moveRings = by => { ringDay = Quick.iso(Quick.plus(noon(ringDay), by)); renderAlarmLog(); };
function renderAlarmLog() {
  const today = Quick.iso(new Date()), last = Quick.iso(Quick.plus(new Date(), 1)), on = e => Quick.iso(new Date(e.at));
  const first = rings.entries.length && on(rings.entries[0]) < today ? on(rings.entries[0]) : today;
  if (ringDay > last || ringDay < first) ringDay = today;
  const shown = rings.entries.filter(e => on(e) === ringDay), n = (...s) => shown.filter(e => s.includes(e.state)).length;
  const end = {stop: e => 'Stopped ' + time(e.ended), snooze: e => 'Snoozed ' + time(e.ended), limit: e => 'Ended by itself ' + time(e.ended), cut: () => 'Cut off, the app was closed'};
  const what = e => ({WAITING: ['', 'Waiting', ''], RINGING: ['late', 'Ringing now', ''], OFF: ['', 'Not needed', 'Since ' + time(e.off)],
    SILENT: ['bad', 'Did not ring', ''], RANG: ['good', 'Rang ' + time(e.rang), (end[e.how] || (() => ''))(e)]}[e.state]);
  el('alarmLogBox').innerHTML = (rings.enabled ? '' : '<div class="card tip">Alarms are off, so nothing will ring. Turn them on under More, Alarms.</div>') + dayNav(ringDay, first, last, 'moveRings') +
    `<div class="card"><div class="note">${n('RANG', 'RINGING')} rang, ${n('WAITING')} still to ring, ${n('SILENT')} did not ring, ${n('OFF')} not needed</div>${shown.map(e => { const [look, a, b] = what(e); return `<div class="cal-row">
      <b style="flex:none;min-width:52px">${esc(time(e.at))}</b><div class="grow"><div class="cal-name">${esc(e.title)}</div><div class="cal-url">${{CALENDAR: 'Calendar', CHORE: 'Chore', ROUTINE: 'Routine'}[e.kind] || ''}${e.snoozed ? ', after a snooze' : ''}</div></div>
      <span class="went ${look}">${esc(a)}${b ? `<small>${esc(b)}</small>` : ''}</span></div>`; }).join('') || '<div class="empty">No alarms this day</div>'}</div>`;
}
const openEvent = i => { const e = onScreen[i]; go('Event', () => editEvent(e)); };
/** The full form, filled in with what was typed, or empty for the day on screen. */
const newEvent = (q = {title: '', date: day, allDay: false}) => go('Event', () => {
  editEvent(null);
  el('evTitle').value = q.title; el('evDate').value = q.date;
  el('evAllDay').checked = q.allDay; toggleAllDay();
  if (q.time) el('evTime').value = q.time;
  el('evRepeat').value = q.repeat || '';
  const mins = q.durationMins || 60;
  if (![...el('evDur').options].some(o => +o.value === mins)) el('evDur').insertAdjacentHTML('beforeend', `<option class="own" value="${mins}">${mins} min</option>`);
  el('evDur').value = mins;
});

// ----- Shopping, and every other list -----
const groceryList = () => pageLists.find(l => /grocer|shop/i.test(l.name)) || pageLists.find(l => l.shopId);
/** The list on screen. */
const shoppingList = () => pageLists.find(l => l.id === store.get('list')) || groceryList() || pageLists[0];
function shopping() {
  const l = shoppingList();
  if (!l) return ['Shopping', '', '<div class="card empty">No lists yet. Tap + and type “milk, eggs”, and a Groceries list is made for you.</div>' + listTools()];
  const left = l.items.filter(i => !i.done), done = l.items.filter(i => i.done), groups = new Map();
  left.forEach(i => { const a = l.shopId ? i.aisle : ''; if (!groups.has(a)) groups.set(a, []); groups.get(a).push(i); });
  const row = i => `<div style="display:flex;align-items:center">${tickRow(i.done, i.text, '', `listTick('${esc(i.id)}')`)}<button class="del" aria-label="More for ${esc(i.text)}" onclick="itemSheet('${esc(i.id)}')">⋯</button></div>`;
  return [esc(l.name), `${left.length} left${l.shop ? ', in the order you walk ' + l.shop : ''}`, `
    ${pageLists.length > 1 ? `<div class="strip">${pageLists.map(x => `<button aria-pressed="${x.id === l.id}" onclick="store.set('list', '${esc(x.id)}'); draw()">${esc(x.name)}</button>`).join('')}</div>` : ''}
    <div class="tools"><label style="display:flex;align-items:center;gap:10px;font-size:15px">Shop<select style="margin:0;flex:1;min-width:0" onchange="listCall({action:'followShop', shopId: this.value})"><option value="">Any, not sorted by aisle</option>${shops.map(x => `<option value="${esc(x.id)}" ${x.id === l.shopId ? 'selected' : ''}>${esc(x.name)}</option>`).join('')}</select></label>
    <form class="said" onsubmit="event.preventDefault(); addToList(this.item)"><input type="text" name="item" aria-label="Add to ${esc(l.name)}" placeholder="Add milk, eggs…" autocomplete="off"><button>Add</button></form></div>
    <div class="cols">${[...groups].map(([a, items]) => `<div class="card">${a ? `<h2>${esc(a)}</h2>` : ''}${items.map(row).join('')}</div>`).join('') || '<div class="card empty">Nothing to get</div>'}
    ${done.length ? `<div class="card"><h2>Done</h2>${done.map(row).join('')}<button class="ghost" style="width:100%;margin-top:8px" onclick="listCall({action:'clearDone'})">Clear done</button></div>` : ''}${listTools(l)}</div>`];
}
const listTools = l => `<div class="card">${l ? `${menuRow('Shop', 'Your shops', 'Aisles for each shop, and photos of store maps')}` : ''}
    <button class="plain menu-row" onclick="newList()"><span class="what">New list</span></button>
    ${l && writers.google?.connected ? `<button class="plain menu-row" onclick="gtasks(${!l.gtasksId})"><span class="what">${l.gtasksId ? 'Stop syncing with Google Tasks' : 'Sync with Google Tasks'}</span></button>` : ''}
    ${l ? `<button class="plain menu-row" style="color:var(--accent)" onclick="deleteList()"><span class="what">Delete this list</span></button>` : ''}</div>`;
async function listCall(action) {
  try { pageLists = await call('/api/lists', {listId: shoppingList()?.id, ...action}); if (page() === 'Shopping') draw(); return true; }
  catch (e) { toast(e.message); }
}
async function listTick(itemId) {
  const item = shoppingList().items.find(i => i.id === itemId);
  if (await listCall({action: 'toggleItem', itemId}) && !item.done) toast(item.text + ' ticked off', 'Undo', () => listCall({action: 'toggleItem', itemId}));
}
async function addToList(input) {
  const items = Quick.parse('Shopping', input.value).items, listId = shoppingList().id;
  if (!items.length) return;
  input.value = '';
  while (items.length && await listCall({action: 'addItem', listId, text: items[0]})) items.shift();
  const box = document.querySelector('#screen .said input');
  if (!box) return;
  if (items.length) box.value = [...items, box.value].filter(Boolean).join(', '); // these weren't added
  box.focus();
}
async function newList() { const name = prompt('What should the list be called?'); if (name?.trim() && await listCall({action: 'addList', name: name.trim()})) { store.set('list', pageLists[pageLists.length - 1].id); draw(); } }
async function deleteList() { if (confirm(`Delete “${shoppingList().name}” and everything on it?`)) listCall({action: 'deleteList'}); }
async function gtasks(link) { try { pageLists = await call('/api/gtasks/' + (link ? 'link' : 'unlink'), {listId: shoppingList().id}); draw(); toast(link ? 'Syncing with Google Tasks' : 'Sync is off'); } catch (e) { toast(e.message); } }
async function itemSheet(id) {
  const l = shoppingList(), item = l.items.find(i => i.id === id);
  let options = '';
  if (l.shopId) try { options = (await call('/api/aisles')).shops.find(x => x.id === l.shopId).aisles.map(a => `<option ${a.name === item.aisle ? 'selected' : ''}>${esc(a.name)}</option>`).join(''); } catch (e) {}
  sheet(`<h2>${esc(item.text)}</h2>${options ? `<label>Aisle in ${esc(l.shop)}<select id="itAisle">${item.aisle === 'Other' ? '<option value="" selected disabled>Not known yet</option>' : ''}${options}</select></label><button class="wide" id="itMove">Always put it there</button>` : ''}
    <button class="ghost wide" id="itDelete">Remove from the list</button>`);
  if (options) el('itMove').onclick = async () => { const aisle = el('itAisle').value; if (!aisle) return el('itAisle').focus(); closeSheet(); try { await call('/api/aisles', {action: 'move', shopId: l.shopId, text: item.text, aisle}); await refresh(); toast(`${item.text} now goes in ${aisle}`); } catch (e) { toast(e.message); } };
  el('itDelete').onclick = () => { closeSheet(); listCall({action: 'deleteItem', itemId: id}); };
}

// ----- Kids -----
function kids() {
  const members = choreStatus.members, chores = forToday(choreStatus.chores), routines = forToday(routineStatus.items);
  return ['Kids', 'Today’s chores and routines', `
    <div class="cols">${members.map(m => {
      const mine = chores.filter(c => c.memberId === m.id), habits = routines.filter(c => c.memberId === m.id), stars = choreStatus.stars[m.id] || 0, goal = choreStatus.goals[m.id] || 10;
      return `<div class="card"><div style="display:flex;align-items:center;gap:12px"><span class="face" style="background:${esc(m.color)};color:${textOn(m.color, 'auto')}" aria-hidden="true">${esc([...m.name][0] || '')}</span>
        <span class="what"><b style="font-size:19px">${esc(m.name)}</b><small>${rewards.rewards.length ? `${rewards.balances[m.id] || 0} stars to spend` : 'This week'}</small></span><span style="text-align:right"><b style="font-size:19px">${stars} / ${goal}</b><span class="note">stars</span></span></div>
        <div class="meter"><div style="background:${esc(m.color)};width:${Math.min(100, stars / goal * 100)}%"></div></div>
        ${mine.map(c => tickRow(choreStatus.doneToday.includes(c.id), `${c.icon || '⭐'} ${c.title}`, '', `tick('chores', '${esc(c.id)}')`)).join('')}
        ${Object.keys(SECTION_ICON).map(sec => { const part = ofSection(habits, sec); return part.length ? `<h3 class="part">${SECTION_ICON[sec]} ${SECTION_NAME[sec]}</h3>` +
          part.map(c => tickRow(routineStatus.doneToday.includes(c.id), (c.icon && c.icon !== '✅' ? c.icon + ' ' : '') + c.title, routineTime(c), `tick('routines', '${esc(c.id)}')`)).join('') : ''; }).join('')}
        ${mine.length + habits.length ? '' : '<div class="note" style="margin-top:8px">Nothing to do today</div>'}</div>`; }).join('') || '<div class="card empty">Add your family first, under More, People.</div>'}</div>
    <div class="btnrow">${['Chores', 'Routines', 'Rewards'].map(n => `<button class="ghost" style="padding:12px 6px" onclick="go('${n}')">${n}</button>`).join('')}</div>`];
}

// ----- More, the bottom menu and help -----
function more() {
  const ready = aiState.enabled && aiState.hasKey, cals = feeds.length;
  const group = (name, rows) => `<div class="card" style="padding-bottom:4px"><h2>${name}</h2>${rows.map(([id, note]) => menuRow(id, MAIN[id] ? id : PAGES[id][0], note)).join('')}</div>`;
  const hidden = ['Calendar', 'Shopping', 'Kids', 'Today'].filter(n => !menu.includes(n));
  const plan = [['Meals', 'This week, and your recipes'], ['Routines', 'Morning, afternoon and evening habits'], ['Chores', 'Jobs, days and alarm times'], ['Rewards', 'What stars can buy'], ['Birthdays', 'With ages and a countdown'], ['Timers', 'Homework, cooking, screen time'], ['History', 'What was late or missed']].filter(([n]) => !menu.includes(n));
  return ['More', '', '<div class="cols">' + (hidden.length ? group('Not in your menu', hidden.map(n => [n, ''])) : '') +
    (plan.length ? group('Plan', plan) : '') +
    group('Settings', [['Alarms', el('alarmToggle').checked ? 'On' : 'Off'], ['AlarmLog', 'What rang, and what is next'], ['People', 'Names, colours and PINs'], ['Calendars', cals ? `${cals} calendar${cals === 1 ? '' : 's'}, and two-way sync` : 'Add your first calendar'], ['Screen', 'Theme, size, weather, idle screen'], ['Tabs', 'What the Portal shows'], ['Lock', 'Paired phones and kid lock'], ['Backup', 'Google Drive, or a file'], ['Portals', 'Sync, or move to a new one'], ['AI', ready ? 'On' : 'Off. The mic needs this']]) +
    group('About', [['Version', !version ? 'What this Portal runs' : version.compared < 0 ? `${version.version}, and ${version.latest} is out` : version.version]]) +
    group('This device', [['Menu', menu.join(', ')], ['Help', 'How everything works, with examples']]) + '</div>'];
}
const menuEditor = () => { const now = picked(), side = SIDE.matches; return `<div class="card"><h2>${side ? 'Tick what the menu shows. The rest is under More.' : 'Pick up to 4. The rest is under More.'}</h2>${CHOICES.map(n => { const on = now.includes(n), full = !side && !on && now.length >= 4;
  const note = on && side ? (menu.includes(n) ? '' : 'No room in this window, so it is under More') : on ? 'Button ' + (now.indexOf(n) + 1) : full ? 'Turn another off first' : '';
  return `<label class="tick" style="font-size:17px;color:var(--ink)"><span class="what">${n}<small>${note}</small></span><input type="checkbox" name="menu${n}" style="width:24px;height:24px" ${on ? 'checked' : ''} ${full || (on && now.length === 1) ? 'disabled' : ''} onchange="setMenu('${n}', this.checked)"></label>`; }).join('')}</div>`; };
function setMenu(name, on) { store.set(SIDE.matches ? 'sideMenu' : 'menu', on ? [...picked(), name] : picked().filter(n => n !== name)); draw(); }
const helpPage = () => '<div class="cols">' + HELP.map(([name, ...rows]) => `<div class="card"><h2>${name}</h2>${rows.map(([a, b]) => `<div class="what" style="padding:8px 0">${a}<small>${b}</small></div>`).join('')}</div>`).join('') + '</div>';
function helpSheet() {
  const p = page();
  sheet(`<h2>${MAIN[p] ? p : PAGES[p][0]}</h2><div class="tips">${(TIPS[p] || [PAGES[p][1], 'Changes show on the Portal within seconds.']).map(t => `<p>${t}</p>`).join('')}</div>
    <button class="wide" onclick="closeSheet()">Got it</button>${p === 'Help' ? '' : `<button class="ghost wide" onclick="closeSheet(); go('Help')">See all help</button>`}`);
}

// ----- the panel that slides up -----
let lastFocus;
const behind = off => ['screen', 'cards', 'bar'].forEach(id => { el(id).inert = off; });
function sheet(html) {
  if (el('sheet').hidden) lastFocus = place();
  behind(true);
  el('toast').hidden = true; // it would cover the buttons
  el('sheet').firstElementChild.innerHTML = html; el('sheet').hidden = false;
  el('sheet').firstElementChild.focus();
}
function closeSheet() { if (el('sheet').hidden) return; talks++; stopRecording(true); el('sheet').hidden = true; behind(false); returnTo(lastFocus); }
el('sheet').addEventListener('click', e => { if (e.target === el('sheet')) closeSheet(); });
document.addEventListener('keydown', e => { if (e.key === 'Escape') closeSheet(); });

// ----- typing something in -----
const KINDS = {
  Event: ['What and when?', 'Dentist Tuesday 3pm', 'Write the day and time as you would say them. Add “every week” to repeat it.'],
  Shopping: ['What do you need?', 'Milk, eggs, bananas', 'Put commas between items.'],
  Chore: ['What needs doing, and who by?', 'Bo tidy your room Saturday', 'Start with a name. Finished chores earn stars.'],
  Routine: ['Which habit, and who for?', 'Ann brush teeth morning', 'Comes back every day and earns no stars. Say morning, afternoon or evening.'],
  Meal: ['What are you eating?', 'Chicken wraps on Friday', 'It goes in as dinner unless you say breakfast, lunch or snack.'],
  Birthday: ['Whose birthday?', 'Ann 12 January 2018', 'Leave out the year to hide their age.']};
let kind = 'Event';
function addSheet(typed = '') {
  const [ask, example, hint] = KINDS[kind];
  sheet(`<h2>Add something</h2><div class="kinds">${Object.keys(KINDS).map(k => `<button aria-pressed="${k === kind}" onclick="kind = '${k}'; addSheet(el('typed').value)">${k}</button>`).join('')}</div>
    <form onsubmit="event.preventDefault(); understand()"><label for="typed">${ask}</label><div class="said"><input type="text" id="typed" placeholder="${example}" autocomplete="off" enterkeyhint="next"><button type="button" class="ghost round" aria-label="Say it instead" onclick="talk()">${svg(ICON.mic)}</button></div>
    <div class="note" style="min-height:42px">${hint}</div><div id="typedMsg" class="msgline"></div><button class="wide">${kind === 'Shopping' ? 'Add' : 'Next'}</button></form>`);
  el('typed').value = typed;
  el('typed').focus();
}
const DAY_WORDS = days => days.length === 7 ? 'every day' : days.length === 5 && !days.includes(1) && !days.includes(7) ? 'on weekdays' : days.length === 2 && days.includes(1) && days.includes(7) ? 'at weekends' : 'every ' + days.map(d => ['Sunday', 'Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday'][d - 1]).join(' and ');
async function understand() {
  const text = el('typed').value.trim();
  if (!text) return show('typedMsg', 'Type something first', false);
  let members = [];
  if (kind === 'Chore' || kind === 'Routine') try { members = await call('/api/members'); } catch (e) { return show('typedMsg', e.message, false); }
  const q = Quick.parse(kind, text, {members, dayFirst: dayFirst()});
  if (kind === 'Shopping') return saveTyped(q);
  if (q.badDate) return show('typedMsg', 'That date doesn’t exist', false);
  if (!q.title) return show('typedMsg', 'What is it called?', false);
  if (kind === 'Birthday' && !q.date) return show('typedMsg', 'Add the date, such as 12 January 2018', false);
  if (q.memberId !== undefined && !members.length) return show('typedMsg', 'Add your family first, under More, People', false);
  const line = {
    Event: () => `${dayName(noon(q.date))}${q.allDay ? ', all day' : `, ${q.time}, ${q.durationMins % 60 ? q.durationMins + ' minutes' : q.durationMins / 60 + ' hour' + (q.durationMins === 60 ? '' : 's')}`}${q.repeat ? ', repeats ' + q.repeat : ''}`,
    Chore: () => q.days ? DAY_WORDS(q.days) : friendly(q.date),
    Routine: () => `${q.section === 'anytime' ? 'any time' : q.section}, ${DAY_WORDS(q.days)}`,
    Meal: () => `${q.slot}, ${friendly(q.date)}`,
    Birthday: () => noon(q.date).toLocaleDateString([], {day: 'numeric', month: 'long', ...(q.showAge ? {year: 'numeric'} : {})})}[kind]();
  sheet(`<h2>${esc(q.title)}</h2><div style="font-size:17px;margin-bottom:12px">${esc(line[0].toUpperCase() + line.slice(1))}</div>
    ${q.memberId === undefined ? '' : `<label>Who<select id="who">${q.memberId ? '' : '<option value="">Choose someone</option>'}${members.map(m => `<option value="${esc(m.id)}" ${m.id === q.memberId ? 'selected' : ''}>${esc(m.name)}</option>`).join('')}</select></label>`}
    <div id="typedMsg" class="msgline"></div><button class="wide" id="tyAdd">Add it</button>
    ${kind === 'Event' ? '<button class="ghost wide" id="tyMore">Change the details</button>' : ''}<button class="ghost wide" id="tyBack">Back</button>`);
  el('tyAdd').onclick = async () => {
    if (el('who')) { if (!el('who').value) return show('typedMsg', 'Choose who it is for', false); q.memberId = el('who').value; }
    el('tyAdd').disabled = true;
    try { await saveTyped(q); } finally { if (el('tyAdd')) el('tyAdd').disabled = false; }
  };
  el('tyBack').onclick = () => addSheet(text);
  if (el('tyMore')) el('tyMore').onclick = () => { closeSheet(); newEvent(q); };
}
async function saveTyped(q) {
  const {title, date, days} = q, memberIds = [q.memberId], what = kind; // they may tap another kind while this is saving
  let list;
  try {
    if (what === 'Shopping') {
      await LOAD.lists();
      list = page() === 'Shopping' ? shoppingList() : groceryList();
      if (!list) { pageLists = await call('/api/lists', {action: 'addList', name: 'Groceries'}); list = groceryList(); }
      while (q.items.length) { pageLists = await call('/api/lists', {action: 'addItem', listId: list.id, text: q.items[0]}); q.items.shift(); }
    } else await ({
      Event: () => call('/api/event', q),
      Chore: () => call('/api/chores', {action: 'addChore', title, memberIds, ...(days ? {days} : {oneTime: true, date})}),
      Routine: () => call('/api/routines', {action: 'addItem', title, memberIds, days, section: q.section}),
      Meal: async () => { await LOAD.meals(); const r = mealState.recipes.find(r => r.title.toLowerCase() === title.toLowerCase()); return call('/api/meals', {action: 'setMeal', date, slot: q.slot, text: title, recipeId: r ? r.id : ''}); },
      Birthday: () => call('/api/birthdays', {action: 'add', name: title, date, showAge: q.showAge})}[what]());
    closeSheet(); enter();
    toast(what === 'Shopping' ? `Added to ${list.name}` : what === 'Event' ? 'Added. It shows on the Portal within minutes' : 'Added');
    if (what === 'Event') setTimeout(refresh, 8000);
  } catch (e) {
    if (what === 'Shopping' && el('typed')) el('typed').value = q.items.join(', '); // the ones still to add
    show('typedMsg', e.message, false);
  }
}

// ----- talking: the Portal's AI voice commands, with this phone's mic -----
let recording = null;
let talks = 0; // goes up when a new one starts or the panel closes, so an older one knows to stop
function stopRecording(cancel) { const r = recording; recording = null; if (r) r.stop(cancel); }

/** Records until the talking stops, like the Portal does, and gives 16 kHz mono WAV bytes. */
async function record(onLevel, over) {
  const Audio = window.AudioContext || window.webkitAudioContext, ctx = new Audio(); // made in the tap, or iPhones keep it silent
  const stream = await navigator.mediaDevices.getUserMedia({audio: {echoCancellation: true, noiseSuppression: true}}).catch(e => { ctx.close(); throw e; });
  const left = () => over() && (stream.getTracks().forEach(t => t.stop()), ctx.close(), true);
  if (left()) return;
  await ctx.resume();
  if (left()) return;
  const node = ctx.createScriptProcessor(4096, 1, 1), source = ctx.createMediaStreamSource(stream), chunks = [];
  let heard = 0, quiet = 0, total = 0;
  return new Promise(done => {
    const stop = cancel => {
      node.onaudioprocess = null; source.disconnect(); node.disconnect(); stream.getTracks().forEach(t => t.stop()); const rate = ctx.sampleRate; ctx.close();
      done(cancel ? undefined : heard < 0.3 ? null : wav(chunks, rate));
    };
    recording = {stop};
    node.onaudioprocess = e => {
      const data = new Float32Array(e.inputBuffer.getChannelData(0)), secs = data.length / ctx.sampleRate;
      let peak = 0; for (const v of data) peak = Math.max(peak, Math.abs(v));
      chunks.push(data); total += secs; onLevel(Math.min(1, peak * 3));
      if (peak > 0.05) { heard += secs; quiet = 0; } else if (heard > 0.3) quiet += secs;
      if (quiet > 1.8 || total > 12) stopRecording();
    };
    source.connect(node); node.connect(ctx.destination);
  });
}
function wav(chunks, rate) {
  const all = new Float32Array(chunks.reduce((n, c) => n + c.length, 0)); let at = 0;
  for (const c of chunks) { all.set(c, at); at += c.length; }
  const step = Math.max(1, rate / 16000), n = Math.floor(all.length / step), out = rate / step, v = new DataView(new ArrayBuffer(44 + n * 2));
  const put = (o, s) => [...s].forEach((c, i) => v.setUint8(o + i, c.charCodeAt(0)));
  put(0, 'RIFF'); v.setUint32(4, 36 + n * 2, true); put(8, 'WAVEfmt '); v.setUint32(16, 16, true); v.setUint16(20, 1, true); v.setUint16(22, 1, true);
  v.setUint32(24, out, true); v.setUint32(28, out * 2, true); v.setUint16(32, 2, true); v.setUint16(34, 16, true); put(36, 'data'); v.setUint32(40, n * 2, true);
  for (let i = 0; i < n; i++) { // average each group, so high sounds don't turn into noise
    const from = Math.floor(i * step), to = Math.max(from + 1, Math.floor((i + 1) * step)); let sum = 0;
    for (let j = from; j < to; j++) sum += all[j];
    v.setInt16(44 + i * 2, Math.max(-1, Math.min(1, sum / (to - from))) * 32767, true);
  }
  let s = ''; const b = new Uint8Array(v.buffer);
  for (let i = 0; i < b.length; i += 8192) s += String.fromCharCode(...b.subarray(i, i + 8192));
  return btoa(s);
}

async function talk() {
  if (!(aiState.enabled && aiState.hasKey)) return sheet(`<h2>Talking needs AI</h2><p style="font-size:17px">Turn it on with a free Google AI key. Until then, tap + and type, or use the mic on your phone’s keyboard.</p>
    <button class="wide" onclick="closeSheet(); go('AI')">Set up AI</button><button class="ghost wide" onclick="addSheet()">Type instead</button>`);
  if (!navigator.mediaDevices?.getUserMedia) return secureSheet();
  sheet(`<h2 style="text-align:center;margin:0">Listening</h2><div class="orb" id="orb">${svg(ICON.mic, 44)}</div><h3 style="font-size:15px;color:var(--muted);margin:0">Try saying</h3>
    <div style="font-size:17px;line-height:1.7">“Add milk to groceries”<br>“Dentist on Tuesday at 3”<br>“Tell Bo to tidy up tomorrow”</div><button class="wide" onclick="stopRecording()">Done talking</button>`);
  const mine = ++talks, over = () => mine !== talks;
  let audio;
  try { audio = await record(x => el('orb')?.style.setProperty('--level', x), over); }
  catch (e) { return over() || sheet(`<h2>The mic is blocked</h2><p style="font-size:17px">Allow the microphone for this page in your browser, then try again.</p><button class="wide" onclick="talk()">Try again</button><button class="ghost wide" onclick="addSheet()">Type instead</button>`); }
  if (over() || audio === undefined) return; // closed
  if (!audio) return heardNothing();
  sheet('<h2>Thinking…</h2><p style="font-size:17px">This takes a few seconds.</p>');
  try {
    const got = await call('/api/ai/voice', {audio});
    if (!over()) got.transcript ? confirmSpoken(got) : heardNothing();
  } catch (e) { if (!over()) sheet(`<h2>That didn’t work</h2><p style="font-size:17px">${esc(e.message)}</p><button class="wide" onclick="talk()">Try again</button><button class="ghost wide" onclick="addSheet()">Type instead</button>`); }
}
function heardNothing() { sheet('<h2>I didn’t catch that</h2><p style="font-size:17px">Hold the phone a little closer and try again.</p><button class="wide" onclick="talk()">Try again</button><button class="ghost wide" onclick="addSheet()">Type instead</button>'); }
function confirmSpoken(got) {
  const rows = [
    ...got.events.map(e => ['events', e, e.title, friendly(e.date) + (e.time && !e.allDay ? ', ' + e.time : ', all day')]),
    ...got.listItems.map(i => ['listItems', i, i.text, 'On ' + (i.list || 'To-Do')]),
    ...got.chores.map(c => ['chores', c, c.title, `Chore for ${c.member || 'anyone'}, ${c.date ? friendly(c.date) : 'today'}`])];
  const heard = `<p style="margin:0 0 10px;color:var(--muted)">I heard: “${esc(got.transcript)}”</p>`;
  if (!rows.length) return sheet(`${heard}<p style="font-size:19px">${esc(got.reply || 'Nothing to add.')}</p><button class="wide" onclick="closeSheet()">Close</button><button class="ghost wide" onclick="talk()">Say something else</button>`);
  sheet(`${heard}${rows.map(([, , a, b], i) => `<label class="tick" style="color:var(--ink)"><input type="checkbox" checked data-said="${i}" style="width:24px;height:24px"><span class="what">${esc(a)}<small>${esc(b)}</small></span></label>`).join('')}
    <div id="typedMsg" class="msgline"></div><button class="wide" id="sayAdd">Add ${rows.length === 1 ? 'it' : 'them'}</button><button class="ghost wide" onclick="talk()">Try again</button>`);
  el('sayAdd').onclick = async () => {
    const picked = {events: [], listItems: [], chores: []};
    document.querySelectorAll('[data-said]:checked').forEach(c => { const [k, o] = rows[c.dataset.said]; picked[k].push(o); });
    el('sayAdd').disabled = true;
    try {
      const r = await call('/api/ai/apply', picked);
      closeSheet(); enter();
      toast(r.errors.length ? 'Not added: ' + r.errors[0] : 'Added');
      if (picked.events.length) setTimeout(refresh, 8000);
    } catch (e) { el('sayAdd').disabled = false; show('typedMsg', e.message, false); }
  };
}
/** Browsers only allow the mic on https pages, so the Portal has a second, secure address. */
async function secureSheet() {
  let port = 0; try { port = (await call('/api/secure')).port; } catch (e) {}
  if (location.protocol === 'https:' || !port) return sheet(`<h2>This browser has no mic</h2><p style="font-size:17px">Tap + and use the mic on your phone’s keyboard instead.</p><button class="wide" onclick="addSheet()">Type instead</button>`);
  sheet(`<h2>One step, once per phone</h2><p style="font-size:17px">Browsers only allow the mic on a secure address. The Portal has one, but it made the certificate itself, so your browser will warn you.</p>
    <p style="font-size:17px">On the warning, tap <b>Advanced</b> or <b>Show details</b>, then carry on to the site. Use the new address from then on.</p>
    <button class="wide" id="toSecure">Open the secure address</button><button class="ghost wide" onclick="addSheet()">Type instead</button>`);
  el('toSecure').onclick = () => { location.href = `https://${location.hostname}:${port}/#${page()}`; };
}

// ----- start -----
document.addEventListener('visibilitychange', () => { if (!document.hidden) refresh(); });
setInterval(() => { if (!document.hidden && el('sheet').hidden && !document.activeElement?.matches('#screen input, #screen select')) refresh(); }, 60000);
loadAll();
maybeStartWizard();
enter();
