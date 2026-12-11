// 3. tur (1.2.0): bir suça tek ceza — aynı anda iki komut ve susturulmuş oyuncuya yeni ceza.
const mineflayer = require('mineflayer');
const fs = require('fs');

const CONSOLE = '/home/claude/realserver/console.in';
const LOG = '/home/claude/bot/bot3.log';
fs.writeFileSync(LOG, '');
const t0 = Date.now();
const log = (s) => fs.appendFileSync(LOG, `[${((Date.now() - t0) / 1000).toFixed(1)}s] ${s}\n`);
const sleep = (ms) => new Promise(r => setTimeout(r, ms));
const konsol = (...cmds) => { cmds.forEach(c => log(`KONSOL> ${c}`)); fs.appendFileSync(CONSOLE, cmds.join('\n') + '\n'); };

(async () => {
  const name = 'TestOyuncu3';
  const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: name, version: '1.21.11', auth: 'offline' });
  bot.on('messagestr', (m) => log(`SOHBET: ${m}`));
  await new Promise(r => bot.once('spawn', r));
  log('GİRİŞ');
  await sleep(3000);

  log('--- A) Aynı anda iki ceza komutu (tek yazımda): yalnızca ilki geçmeli');
  konsol(`sustur ${name} kufur`, `sustur ${name} hakaret`);
  await sleep(3000);

  log('--- B) 31 sn sonra (kilit bitti) susturulmuş oyuncuya /sustur, /msustur, /uyar: hepsi reddedilmeli');
  await sleep(31000);
  konsol(`sustur ${name} cinsellik`);
  await sleep(1500);
  konsol(`msustur ${name} 1g`);
  await sleep(1500);
  konsol(`uyar ${name} siyaset`);
  await sleep(1500);

  log('--- C) /susturkaldir sonrası hemen yeni ceza uygulanabilmeli');
  konsol(`susturkaldir ${name}`);
  await sleep(1500);
  konsol(`msustur ${name} 10dk duzeltme`);
  await sleep(2000);
  konsol(`cezagecmisi ${name}`);
  await sleep(2000);

  bot.quit();
  await sleep(1000);
  log('BİTTİ');
  process.exit(0);
})().catch(e => { log('SENARYO HATASI: ' + e.stack); process.exit(1); });
