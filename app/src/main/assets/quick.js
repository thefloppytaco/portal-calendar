/**
 * Turns "Dentist Tuesday 3pm" into an event, "Bo tidy your room Saturday" into a chore, and so
 * on. Plain rules that run on the phone, so typing works without AI. No page code in here, so it
 * can be tested with node (see app/src/test/js/quick.test.js).
 */
const Quick = (() => {
  const DAYS = ['sunday', 'monday', 'tuesday', 'wednesday', 'thursday', 'friday', 'saturday'];
  const MONTHS = ['january', 'february', 'march', 'april', 'may', 'june', 'july', 'august', 'september', 'october', 'november', 'december'];
  const DAY = '(' + DAYS.map(d => `${d}s?|${d.slice(0, 3)}|${d.slice(0, 4)}`).join('|') + '|thurs)';
  const MONTH = '(' + MONTHS.map(m => `${m}|${m.slice(0, 3)}`).join('|') + '|sept)';
  const ALL = [1, 2, 3, 4, 5, 6, 7], pad = n => String(n).padStart(2, '0');
  const iso = d => `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`;
  const plus = (d, n) => new Date(d.getFullYear(), d.getMonth(), d.getDate() + n);
  const index = (names, word) => names.findIndex(n => n.startsWith(word.toLowerCase().slice(0, 3)));

  /** Text that is used up piece by piece; whatever is left becomes the title. */
  class Words {
    constructor(text) { this.text = ` ${text.trim().replace(/\s+/g, ' ')} `; }
    all(pattern) { return [...this.text.matchAll(new RegExp(`\\s(?:${pattern})(?=[\\s,.!?])`, 'gi'))]; }
    before(m) { return this.text.slice(0, m.index); }
    after(m) { return this.text.slice(m.index + m[0].length); }
    cut(m) { this.text = this.before(m) + ' ' + this.after(m); return m; }
    take(pattern) { const [m] = this.all(pattern); return m && this.cut(m); }
    title() {
      const t = this.text.replace(/\s+/g, ' ').replace(/^[\s,.:-]+|[\s,.:!-]+$/g, '').replace(/\s+(on|at|from|for|by|every)$/i, '');
      return t.charAt(0).toUpperCase() + t.slice(1);
    }
  }

  function real(y, m, d) { const x = new Date(y, m, d); return x.getMonth() === m && x.getDate() === d ? x : null; }

  /** The last day named, so "Sunday roast on Friday" is on Friday. One with "on" or "next" beats a plain one. */
  function takeDay(w) {
    const all = w.all(`((?:on )?(?:this |next )?)${DAY}`).filter(m => m[1] || !/^(sun|sat|wed)$/i.test(m[2]) // sun cream, sat nav
      || /^( (morning|afternoon|evening|night)\b|[\s,.!?]*$)/i.test(w.after(m)));
    const m = all.filter(m => m[1]).pop() || all.pop();
    return m && index(DAYS, w.cut(m)[2]);
  }

  /** A date without a year is the next one to come, unless [past] (birthdays). [bad] is a date that doesn't exist. */
  function takeDate(w, now, dayFirst, past) {
    const today = plus(now, 0);
    let m;
    const dated = (day, month, year) => {
      if (past && !year) return real(2000, month, +day); // a leap year, so it can hold any day
      if (year) return real(year.length === 2 ? 2000 + +year : +year, month, +day);
      const d = real(today.getFullYear(), month, +day);
      return d && d < today ? real(today.getFullYear() + 1, month, +day) : d;
    };
    const found = (day, month, year) => { const date = dated(day, month, year); return {date, year: !!year, bad: !date}; };
    const TH = '(?:st|nd|rd|th)?', TO = `${TH} ?(?:-|–|to|until) ?\\d{1,2}`;
    // "24-28 July" goes on its first day. An event here can't last several days, so the title keeps the dates.
    if ((m = w.all(`(\\d{1,2})${TO}${TH} ${MONTH}(?:,? (\\d{4}))?`)[0])) return found(m[1], index(MONTHS, m[2]), m[3]);
    if ((m = w.all(`${MONTH} (\\d{1,2})${TO}${TH}(?:,? (\\d{4}))?`)[0])) return found(m[2], index(MONTHS, m[1]), m[3]);
    if ((m = w.take(`(?:on )?(?:the )?(\\d{1,2})${TH}(?: of)? ${MONTH}(?:,? (\\d{4}))?`))) return found(m[1], index(MONTHS, m[2]), m[3]);
    if ((m = w.take(`(?:on )?${MONTH} (\\d{1,2})${TH}(?:,? (\\d{4}))?`))) return found(m[2], index(MONTHS, m[1]), m[3]);
    if ((m = w.take('(?:on )?(\\d{4})-(\\d{2})-(\\d{2})'))) return found(m[3], m[2] - 1, m[1]);
    if ((m = w.take('(?:on )?(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}|\\d{2}))?')))
      return dayFirst ? found(m[1], m[2] - 1, m[3]) : found(m[2], m[1] - 1, m[3]);
    if (w.take('today|tonight')) return {date: today};
    if (w.take('tomorrow')) return {date: plus(today, 1)};
    const d = takeDay(w);
    return {date: d === undefined ? null : plus(today, ((d - today.getDay() + 6) % 7) + 1)}; // never today
  }

  /** Without am or pm, 1 to 7 is the afternoon: "at 3" and "3:30", but not "03:30". */
  function clock(h, min, half) {
    if (!half && /^[1-7]$/.test(h)) half = 'pm';
    h = +h; min = +(min || 0);
    if (half) h = h % 12 + (/p/i.test(half) ? 12 : 0);
    return h < 24 && min < 60 ? h * 60 + min : null;
  }
  const hhmm = mins => pad(Math.floor(mins / 60) % 24) + ':' + pad(mins % 60);

  /** "4-5" could be anything, so without am, pm or a colon it's a time only at the end or before a day. */
  function isTimes(w, m) {
    if (m[3] || m[6] || m[0].includes(':')) return true;
    return +m[1] <= 12 && +m[4] <= 12 && new RegExp(`^(?:[\\s,.!?]*$|,? (?:on|this|next|every|today|tonight|tomorrow|${DAY})\\b)`, 'i').test(w.after(m))
      && !/\b(pages?|ages?|aged|years?|class|classes|chapters?|weeks?|rooms?|grades?|units?|questions?|exercises?|numbers?|sizes?)$/i.test(w.before(m));
  }

  /** Start and length in minutes, or null. */
  function range(m) {
    let start = clock(m[1], m[2], m[3] || m[6]), end = clock(m[4], m[5], m[6]);
    if (start === null || end === null) return null;
    if (!m[3] && m[6] && start > end) start = clock(m[1], m[2], /p/i.test(m[6]) ? 'am' : 'pm'); // "11 to 1pm", "10 to 2am"
    while (end <= start) end += m[6] ? 1440 : 720; // "9pm to 1am", "7 to 9"
    return [start, end - start];
  }

  function takeTime(w) {
    const HALF = '(am|pm|a\\.m\\.|p\\.m\\.)', T = `(\\d{1,2})(?:[:.](\\d{2}))? ?${HALF}?`;
    let start = null, mins = 60;
    const times = w.all(`(?:from |at )?${T} ?(?:-|–|to|until) ?${T}`).find(m => isTimes(w, m) && range(m));
    if (times) [start, mins] = range(w.cut(times));
    else for (const one of ['(?:at )?(noon|midday|midnight)', `(?:at )?(\\d{1,2})(?:[:.](\\d{2}))? ?${HALF}`,
      '(?:at )?(\\d{1,2}):(\\d{2})', 'at (\\d{1,2})(?:\\.(\\d{2}))?']) {
      const m = w.all(one)[0];
      if (!m) continue;
      start = /^\D/.test(m[1]) ? (/midnight/i.test(m[1]) ? 0 : 720) : clock(m[1], m[2], m[3]);
      if (start === null) continue; // "at 25 High Street"
      w.cut(m);
      break;
    }
    if (start === null) return null;
    const m = w.take('for (an|\\d+(?:\\.5)?) ?(hours?|hrs?|h|minutes?|mins?)');
    if (m) mins = Math.round((m[1].toLowerCase() === 'an' ? 1 : +m[1]) * (/^h/i.test(m[2]) ? 60 : 1));
    return {time: hhmm(start), mins};
  }

  function takeMember(w, members) {
    // "Tell Bo to…", "Bo's", "for Bo" and plain "Bo" all mean Bo. The first one named does it,
    // and longer names go first so "Bo Jr" isn't Bo.
    let first = null;
    for (const member of [...members].sort((a, b) => b.name.length - a.name.length)) {
      const name = member.name.trim().replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
      const m = name && w.all(`(?:tell |remind |ask )?(?:for )?${name}(?:['’]s)?(?: to)?`)[0];
      if (m && (!first || m.index < first.m.index)) first = {m, member};
    }
    if (first) w.cut(first.m);
    return first && first.member;
  }

  function event(w, o) {
    let repeat = '', every = null, m;
    if (w.take('every day|daily|each day')) repeat = 'daily';
    else if (w.take('every (?:2|two|other) weeks?|fortnightly|every fortnight')) repeat = 'fortnightly';
    else if (w.take('every week|weekly|each week')) repeat = 'weekly';
    else if (w.take('every month|monthly|each month')) repeat = 'monthly';
    else if (w.take('every year|yearly|annually|each year')) repeat = 'yearly';
    else if ((m = w.take(`(?:every|each) ${DAY}`))) { repeat = 'weekly'; every = index(DAYS, m[1]); }
    const t = takeTime(w);
    let {date, bad} = takeDate(w, o.now, o.dayFirst);
    if (every !== null) date = plus(o.now, (every - o.now.getDay() + 7) % 7);
    return {title: w.title(), date: iso(date || o.now), dated: !!date, badDate: !!bad, time: t ? t.time : '', allDay: !t, durationMins: t ? t.mins : 60, repeat};
  }

  function chore(w, o) {
    const member = takeMember(w, o.members);
    let days = null, m;
    if (w.take('every day|daily|each day')) days = ALL;
    else if (w.take('(?:every |on )?(?:weekdays?|school days?)')) days = [2, 3, 4, 5, 6];
    else if (w.take('(?:every |at |on )?(?:the )?weekends?')) days = [1, 7];
    else if ((m = w.take(`(?:every|each) ${DAY}`))) days = [index(DAYS, m[1]) + 1];
    const {date, bad} = days ? {} : takeDate(w, o.now, o.dayFirst);
    return {title: w.title(), memberId: member ? member.id : '', days, date: days ? '' : iso(date || o.now), badDate: !!bad};
  }

  function routine(w, o) {
    const member = takeMember(w, o.members);
    const m = w.take('(?:in the |every |each )?(morning|afternoon|evening|bedtime|night)s?');
    const weekdays = w.take('(?:every |on )?(?:weekdays?|school days?)');
    w.take('every day|daily|each day');
    const part = m ? m[1].toLowerCase() : 'anytime';
    return {title: w.title(), memberId: member ? member.id : '', days: weekdays ? [2, 3, 4, 5, 6] : ALL,
      section: /bedtime|night/.test(part) ? 'evening' : part};
  }

  function meal(w, o) {
    const m = w.take('(?:for )?(breakfast|lunch|dinner|tea|supper|snack)');
    const {date, bad} = takeDate(w, o.now, o.dayFirst);
    const slot = m ? m[1].toLowerCase() : 'dinner';
    return {title: w.title(), date: iso(date || o.now), badDate: !!bad, slot: /tea|supper/.test(slot) ? 'dinner' : slot};
  }

  function birthday(w, o) {
    const {date, year, bad} = takeDate(w, o.now, o.dayFirst, true);
    w.take('(?:was )?born|birthday|bday');
    return {title: w.title().replace(/['’]s$/, ''), date: date ? iso(date) : '', badDate: !!bad, showAge: !!year};
  }

  const shopping = text => text.split(/[,\n;]+/).map(t => t.trim().replace(/^and /i, '')).filter(Boolean)
    .map(t => t.charAt(0).toUpperCase() + t.slice(1));

  function parse(kind, text, options = {}) {
    if (kind === 'Shopping') return {items: shopping(text)};
    const o = {now: new Date(), members: [], dayFirst: true, ...options};
    return {Event: event, Chore: chore, Routine: routine, Meal: meal, Birthday: birthday}[kind](new Words(text), o);
  }
  return {parse, iso, plus};
})();
if (typeof module !== 'undefined') module.exports = Quick;
