const SAO_PAULO_OFFSET_MS = -3 * 60 * 60 * 1000;
const today = new Date(Date.now() + SAO_PAULO_OFFSET_MS);
const day = new Date(today.getTime());
do {
  day.setUTCDate(day.getUTCDate() + 1);
} while (day.getUTCDay() === 0 || day.getUTCDay() === 6);

function pad(n) {
  return (n < 10 ? '0' : '') + n;
}

output.date = day.getUTCFullYear() + '-' + pad(day.getUTCMonth() + 1) + '-' + pad(day.getUTCDate());
output.nextMonth = day.getUTCMonth() !== today.getUTCMonth();
