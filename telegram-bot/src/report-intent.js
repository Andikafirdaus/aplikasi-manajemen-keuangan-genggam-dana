'use strict';

const commands = new Map([['/saldo', 'saldo'], ['/harian', 'harian'], ['/bulanan', 'bulanan']]);
const ask = '(?:(?:berapa(?: sih)?|cek|lihat|minta|tampilkan|tolong cek|tolong tampilkan) )?';
const ending = '(?: (?:berapa(?: ya| sih| nih)?|dong|ya|nih))?';
const owner = '(?: (?:aku|saya))?';
const subject = '(?:(?:total|laporan|ringkasan|rekap) )?(?:transaksi|pemasukan|pengeluaran|belanja|uang masuk|uang keluar|arus kas|laporan|rekap)';
const periodQuestion = (period, alias) => new RegExp(`^${ask}(?:${subject}${owner} ${period}|${period} ${subject}${owner}|(?:laporan|rekap|ringkasan) ${alias})${ending}$`);
const dailyQuestion = periodQuestion('hari ini', 'harian');
const monthlyQuestion = periodQuestion('bulan ini', 'bulanan');
const balanceQuestion = new RegExp(`^${ask}(?:(?:sisa|total) )?saldo(?: (?:aku|saya|sekarang|saat ini)){0,2}${ending}$`);

// Match whole phrases, not financial keywords within transaction messages.
function detectReportRequest(text, command = text?.startsWith('/') ? text.split(/[\s@]/)[0].toLowerCase() : null) {
  if (command) return commands.get(command) ?? null;
  const query = (text ?? '').toLowerCase().trim().replace(/[?!.]+$/, '').trim().replace(/\s+/g, ' ');
  if (balanceQuestion.test(query)) return 'saldo';
  if (dailyQuestion.test(query)) return 'harian';
  if (monthlyQuestion.test(query)) return 'bulanan';
  return null;
}

module.exports = { detectReportRequest };
