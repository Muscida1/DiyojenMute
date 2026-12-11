// 2. tur: çevrimdışı uyarı (bekleme süresine uyarak) ve düzeltilen alt başlık.
const mineflayer = require('mineflayer');
const fs = require('fs');

const CONSOLE = '/home/claude/realserver/console.in';
const LOG = '/home/claude/bot/bot2.log';
fs.writeFileSync(LOG, '');
const t0 = Date.now();
const log = (s) => fs.appendFileSync(LOG, `[${((Date.now() - t0) / 1000).toFixed(1)}s] ${s}\n`);
const sleep = (ms) => new Promise(r => setTimeout(r, ms));
const konsol = (cmd) => { log(`KONSOL> ${cmd}`); fs.appendFileSync(CONSOLE, cmd + '\n'); };

// Sunucunun gönderdiği metin bileşenini düz yazıya çevirir (NBT/JSON)
function plain(node) {
  if (node == null) return '';
  if (typeof node === 'string') return node;
  if (Array.isArray(node)) return node.map(plain).join('');
  if (node.type && 'value' in node) return plain(node.value);
  let out = '';
  if (node.text !== undefined) out += plain(node.text);
  if (node.extra !== undefined) out += plain(node.extra);
  return out;
}

function baglan(name) {
  return new Promise((resolve, reject) => {
    const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: name, version: '1.21.11', auth: 'offline' });
    bot._client.on('packet', (data, meta) => {
      if (meta.name === 'set_title_text') log(`EKRAN başlık: ${plain(data.text)}`);
      if (meta.name === 'set_title_subtitle') log(`EKRAN alt başlık: ${plain(data.text)}`);
      if (meta.name === 'entity_sound_effect' && data.sound?.data?.soundName) log(`SES: ${data.sound.data.soundName}`);
    });
    bot.on('messagestr', (m) => log(`SOHBET: ${m}`));
    bot.once('spawn', () => { log(`GİRİŞ: ${name}`); resolve(bot); });
    bot.on('error', (e) => { log(`HATA: ${e.message}`); reject(e); });
  });
}

(async () => {
  const name = 'TestOyuncu2';
  let bot = await baglan(name);
  await sleep(3000);

  log('--- A) Çevrimiçi uyarı (açıklamalı alt başlık)');
  konsol(`uyar ${name} kufur`);
  await sleep(2000);

  log('--- B) Oyuncu çıkar; 31 sn sonra çevrimdışıyken /uyar siyaset + /sustur tartisma (önce uyarı adımı)');
  bot.quit();
  await sleep(31000);
  konsol(`uyar ${name} siyaset`);
  await sleep(1500);
  konsol(`sustur ${name} tartisma`);
  await sleep(1500);

  log('--- C) Tekrar girer: "Sen yokken 2 uyarı aldın" + 2 sn sonra ekran');
  bot = await baglan(name);
  await sleep(5000);

  log('--- D) Tekrar çıkıp girince aynı uyarılar gösterilmemeli');
  bot.quit();
  await sleep(2000);
  bot = await baglan(name);
  await sleep(4000);

  log('--- E) Yeni oyuncu koruması (cinsellik): alt başlıkta bağlı uyarının açıklaması');
  konsol(`sustur ${name} cinsellik`);
  await sleep(2500);

  bot.quit();
  await sleep(1000);
  log('BİTTİ');
  process.exit(0);
})().catch(e => { log('SENARYO HATASI: ' + e.stack); process.exit(1); });
