// node --test app/src/test/js/
const test = require('node:test'), assert = require('node:assert');
const Quick = require('../../main/assets/quick.js');
const now = new Date(2026, 11, 31, 14, 0); // a Thursday
const members = [{id: 'a', name: 'Ann'}, {id: 'b', name: 'Bo'}, {id: 'j', name: 'Bo Jr'}];
const p = (kind, text, more) => Quick.parse(kind, text, {now, members, ...more});
const has = (got, want) => { for (const k in want) assert.deepStrictEqual(got[k], want[k], `${k} of ${JSON.stringify(got)}`); };

test('events', () => {
  has(p('Event', 'Dentist Tuesday 3pm'), {title: 'Dentist', date: '2027-01-05', time: '15:00', allDay: false, durationMins: 60, repeat: ''});
  has(p('Event', 'dentist on tuesday at 3'), {title: 'Dentist', time: '15:00'});
  has(p('Event', 'School play 14 January 6:30pm for 2 hours'), {title: 'School play', date: '2027-01-14', time: '18:30', durationMins: 120});
  has(p('Event', 'Football 4-5.30pm tomorrow'), {title: 'Football', date: '2027-01-01', time: '16:00', durationMins: 90});
  has(p('Event', 'Lunch 11 to 1pm today'), {title: 'Lunch', date: '2026-12-31', time: '11:00', durationMins: 120});
  has(p('Event', 'Swimming every Thursday 17:00'), {title: 'Swimming', date: '2026-12-31', time: '17:00', repeat: 'weekly'});
  has(p('Event', 'Bins out every week Friday'), {title: 'Bins out', date: '2027-01-01', allDay: true, repeat: 'weekly'});
  has(p('Event', 'Holiday 5/2'), {date: '2027-02-05'});
  has(p('Event', 'Holiday 5/2', {dayFirst: false}), {date: '2027-05-02'});
  has(p('Event', 'Party'), {title: 'Party', date: '2026-12-31', dated: false, allDay: true});
});
test('words that only look like dates stay in the title', () => {
  has(p('Event', 'Marching band Friday'), {title: 'Marching band', date: '2027-01-01'});
  has(p('Event', 'Pick up 3 parcels tomorrow'), {title: 'Pick up 3 parcels', allDay: true});
  has(p('Event', 'Watch Apollo 13 on Saturday at 7'), {title: 'Watch Apollo 13', time: '19:00', date: '2027-01-02'});
});
test('times said the everyday way', () => {
  for (const t of ['at 3:30', '3:30', 'at 3.30', '3.30pm']) has(p('Event', `Dentist tomorrow ${t}`), {title: 'Dentist', time: '15:30'});
  has(p('Event', 'Dentist 9:15'), {title: 'Dentist', time: '09:15'});
  has(p('Event', 'Film at 19:30'), {title: 'Film', time: '19:30'});
  has(p('Event', 'Taxi 03:30'), {title: 'Taxi', time: '03:30'});
  has(p('Event', 'Run 7:15am'), {title: 'Run', time: '07:15'});
  has(p('Event', 'Party 9pm to 1am tomorrow'), {title: 'Party', date: '2027-01-01', time: '21:00', durationMins: 240});
  has(p('Event', 'Party 10-2am'), {title: 'Party', time: '22:00', durationMins: 240});
  has(p('Event', 'Swimming 4-5 tomorrow'), {title: 'Swimming', date: '2027-01-01', time: '16:00', durationMins: 60});
  has(p('Event', 'Swimming from 4 to 5 on Tuesday'), {title: 'Swimming', time: '16:00', durationMins: 60});
  has(p('Event', 'Club 7 to 9'), {title: 'Club', time: '19:00', durationMins: 120});
  has(p('Event', 'Dentist at 2 for 45 minutes'), {title: 'Dentist', time: '14:00', durationMins: 45});
});
test('numbers that are not times stay in the title', () => {
  for (const t of ['Homework pages 10-12', 'Buy 4-5 apples', 'Walk for 2 hours', 'Party at 25 High Street'])
    has(p('Event', t + ' tomorrow'), {title: t, date: '2027-01-01', allDay: true});
});
test('several days go on the first one and stay in the title', () => {
  has(p('Event', 'Party 24-28 July'), {title: 'Party 24-28 July', date: '2027-07-24', allDay: true});
  has(p('Event', 'Holiday 5 to 7 January'), {title: 'Holiday 5 to 7 January', date: '2027-01-05', allDay: true});
  has(p('Event', 'Holiday July 24-28'), {title: 'Holiday July 24-28', date: '2027-07-24'});
});
test('dates that do not exist are reported', () => {
  for (const t of ['Party 29 February', 'Dentist 31 June 3pm', 'Dentist 5/13']) has(p('Event', t), {badDate: true});
  has(p('Chore', 'Bo tidy up 31 June'), {badDate: true});
  has(p('Meal', 'Fish 31 June'), {badDate: true});
  has(p('Birthday', 'Bo 31 February'), {badDate: true});
  has(p('Event', 'Party'), {badDate: false});
});
test('the day meant is the last one named', () => {
  has(p('Meal', 'Sunday roast on Friday'), {title: 'Sunday roast', date: '2027-01-01'});
  has(p('Event', 'Sunday school picnic Saturday'), {title: 'Sunday school picnic', date: '2027-01-02'});
  has(p('Chore', 'Buy sun cream'), {title: 'Buy sun cream', date: '2026-12-31'});
  has(p('Event', 'Football sat 3pm'), {title: 'Football', date: '2027-01-02', time: '15:00'});
});
test('chores', () => {
  has(p('Chore', 'Bo help Ann with homework'), {title: 'Help Ann with homework', memberId: 'b'});
  has(p('Chore', 'Bo buy a present for Ann'), {title: 'Buy a present for Ann', memberId: 'b'});
  has(p('Chore', 'Bo tidy your room Saturday'), {title: 'Tidy your room', memberId: 'b', days: null, date: '2027-01-02'});
  has(p('Chore', 'Tell Ann to feed the cat every day'), {title: 'Feed the cat', memberId: 'a', days: [1, 2, 3, 4, 5, 6, 7]});
  has(p('Chore', 'Bo Jr set the table weekdays'), {title: 'Set the table', memberId: 'j', days: [2, 3, 4, 5, 6]});
  has(p('Chore', 'Clean the bonnet'), {title: 'Clean the bonnet', memberId: '', date: '2026-12-31'});
});
test('routines', () => {
  has(p('Routine', 'Ann brush teeth morning'), {title: 'Brush teeth', memberId: 'a', section: 'morning'});
  has(p('Routine', 'read a book at bedtime'), {title: 'Read a book', section: 'evening'});
  has(p('Routine', 'Bo drink water'), {title: 'Drink water', section: 'anytime'});
});
test('meals', () => {
  has(p('Meal', 'Chicken wraps on Friday'), {title: 'Chicken wraps', date: '2027-01-01', slot: 'dinner'});
  has(p('Meal', 'pancakes for breakfast tomorrow'), {title: 'Pancakes', slot: 'breakfast', date: '2027-01-01'});
});
test('birthdays', () => {
  has(p('Birthday', 'Ann 12 January 2018'), {title: 'Ann', date: '2018-01-12', showAge: true});
  has(p('Birthday', "Grandma's birthday 29 February"), {title: 'Grandma', date: '2000-02-29', showAge: false});
  has(p('Birthday', 'Bo March 3'), {title: 'Bo', date: '2000-03-03', showAge: false});
});
test('shopping', () => {
  has(p('Shopping', 'milk, eggs,  and bananas'), {items: ['Milk', 'Eggs', 'Bananas']});
  has(p('Shopping', 'Milk, eggs'), {items: ['Milk', 'Eggs']});
});
