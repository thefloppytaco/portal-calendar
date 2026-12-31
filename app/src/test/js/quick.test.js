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
test('chores', () => {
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
test('shopping', () => has(p('Shopping', 'milk, eggs,  and bananas'), {items: ['Milk', 'Eggs', 'Bananas']}));
