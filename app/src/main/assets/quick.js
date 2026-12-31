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
    take(pattern) {
      const m = this.text.match(new RegExp(`\\s(?:${pattern})(?=[\\s,.!?])`, 'i'));
      if (m) this.text = this.text.slice(0, m.index) + ' ' + this.text.slice(m.index + m[0].length);
      return m;
    }
    title() {
      const t = this.text.replace(/\s+/g, ' ').replace(/^[\s,.:-]+|[\s,.:!-]+$/g, '').replace(/\s+(on|at|from|for|by|every)$/i, '');
      return t.charAt(0).toUpperCase() + t.slice(1);
    }
  }

  function real(y, m, d) { const x = new Date(y, m, d); return x.getMonth() === m && x.getDate() === d ? x : null; }

  /** A date without a year is the next one to come, unless [past] (birthdays). */
  function takeDate(w, now, dayFirst, past) {
    const today = plus(now, 0);
    let m;
    const dated = (day, month, year) => {
      if (past && !year) return real(2000, month, +day); // a leap year, so it can hold any day
      if (year) return real(year.length === 2 ? 2000 + +year : +year, month, +day);
      const d = real(today.getFullYear(), month, +day);
      return d && d < today ? real(today.getFullYear() + 1, month, +day) : d;
    };
    if ((m = w.take(`(?:on )?(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? ${MONTH}(?:,? (\\d{4}))?`)))
      return {date: dated(m[1], index(MONTHS, m[2]), m[3]), year: !!m[3]};
    if ((m = w.take(`(?:on )?${MONTH} (\\d{1,2})(?:st|nd|rd|th)?(?:,? (\\d{4}))?`)))
      return {date: dated(m[2], index(MONTHS, m[1]), m[3]), year: !!m[3]};
    if ((m = w.take('(?:on )?(\\d{4})-(\\d{2})-(\\d{2})'))) return {date: dated(m[3], m[2] - 1, m[1]), year: true};
    if ((m = w.take('(?:on )?(\\d{1,2})/(\\d{1,2})(?:/(\\d{4}|\\d{2}))?')))
      return {date: dayFirst ? dated(m[1], m[2] - 1, m[3]) : dated(m[2], m[1] - 1, m[3]), year: !!m[3]};
    if (w.take('today|tonight')) return {date: today};
    if (w.take('tomorrow')) return {date: plus(today, 1)};
    if ((m = w.take(`(?:on )?(?:this |next )?${DAY}`)))
      return {date: plus(today, ((index(DAYS, m[1]) - today.getDay() + 6) % 7) + 1)}; // never today
    return {date: null};
  }

  function clock(h, min, half) {
    h = +h; min = +(min || 0);
    if (half) h = h % 12 + (/p/i.test(half) ? 12 : 0);
    return h < 24 && min < 60 ? h * 60 + min : null;
  }
  const hhmm = mins => pad(Math.floor(mins / 60) % 24) + ':' + pad(mins % 60);

  function takeTime(w) {
    const T = '(\\d{1,2})(?:[:.](\\d{2}))? ?(am|pm|a\\.m\\.|p\\.m\\.)?';
    let m, start = null, mins = 60;
    if ((m = w.take(`(?:from |at )?${T} ?(?:-|–|to|until) ?${T}`)) && (m[2] || m[3] || m[5] || m[6])) {
      const end = clock(m[4], m[5], m[6]);
      start = clock(m[1], m[2], m[3] || m[6]);
      if (!m[3] && m[6] && start > end) start = clock(m[1], m[2], 'am'); // "11 to 1pm"
      if (start !== null && end > start) mins = end - start;
    } else if ((m = w.take('(?:at )?(noon|midday|midnight)'))) start = /midnight/i.test(m[1]) ? 0 : 720;
    else if ((m = w.take('(?:at )?(\\d{1,2})(?:[:.](\\d{2}))? ?(am|pm|a\\.m\\.|p\\.m\\.)')) || (m = w.take('(?:at )?(\\d{1,2}):(\\d{2})')))
      start = clock(m[1], m[2], m[3]);
    else if ((m = w.take('at (\\d{1,2})'))) start = clock(m[1], 0, +m[1] >= 1 && +m[1] <= 7 ? 'pm' : ''); // "at 3" is the afternoon
    if ((m = w.take('for (an|\\d+(?:\\.5)?) ?(hours?|hrs?|h|minutes?|mins?)')))
      mins = Math.round((m[1] === 'an' ? 1 : +m[1]) * (/^h/i.test(m[2]) ? 60 : 1));
    return start === null ? null : {time: hhmm(start), mins};
  }

  function takeMember(w, members) {
    // "Tell Bo to…", "Bo's", "for Bo" and plain "Bo" all mean Bo. Longest names first.
    for (const m of [...members].sort((a, b) => b.name.length - a.name.length)) {
      const name = m.name.trim().replace(/[.*+?^${}()|[\]\\]/g, '\\$&');
      if (name && w.take(`(?:tell |remind |ask )?(?:for )?${name}(?:['’]s)?(?: to)?`)) return m;
    }
    return null;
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
    let {date} = takeDate(w, o.now, o.dayFirst);
    if (every !== null) date = plus(o.now, (every - o.now.getDay() + 7) % 7);
    return {title: w.title(), date: iso(date || o.now), dated: !!date, time: t ? t.time : '', allDay: !t, durationMins: t ? t.mins : 60, repeat};
  }

  function chore(w, o) {
    const member = takeMember(w, o.members);
    let days = null, m;
    if (w.take('every day|daily|each day')) days = ALL;
    else if (w.take('(?:every |on )?(?:weekdays?|school days?)')) days = [2, 3, 4, 5, 6];
    else if (w.take('(?:every |at |on )?(?:the )?weekends?')) days = [1, 7];
    else if ((m = w.take(`(?:every|each) ${DAY}`))) days = [index(DAYS, m[1]) + 1];
    const {date} = days ? {} : takeDate(w, o.now, o.dayFirst);
    return {title: w.title(), memberId: member ? member.id : '', days, date: days ? '' : iso(date || o.now)};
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
    const {date} = takeDate(w, o.now, o.dayFirst);
    const slot = m ? m[1].toLowerCase() : 'dinner';
    return {title: w.title(), date: iso(date || o.now), slot: /tea|supper/.test(slot) ? 'dinner' : slot};
  }

  function birthday(w, o) {
    const {date, year} = takeDate(w, o.now, o.dayFirst, true);
    w.take('(?:was )?born|birthday|bday');
    return {title: w.title().replace(/['’]s$/, ''), date: date ? iso(date) : '', showAge: !!year};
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
