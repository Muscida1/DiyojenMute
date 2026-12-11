// Gerçek Paper sunucusunda DiyojenMute 1.1.0 uçtan uca denemesi.
// Bot "TestOyuncu" olarak girer; yetkili komutları sunucu konsolundan (CONSOLE) gönderilir.
const mineflayer = require('mineflayer');
const fs = require('fs');

const CONSOLE = '/home/claude/realserver/console.in';
const LOG = '/home/claude/bot/bot.log';
fs.writeFileSync(LOG, '');
const t0 = Date.now();
const log = (s) => fs.appendFileSync(LOG, `[${((Date.now() - t0) / 1000).toFixed(1)}s] ${s}\n`);
const sleep = (ms) => new Promise(r => setTimeout(r, ms));
const konsol = (cmd) => { log(`KONSOL> ${cmd}`); fs.appendFileSync(CONSOLE, cmd + '\n'); };

function baglan() {
  return new Promise((resolve, reject) => {
    const bot = mineflayer.createBot({ host: '127.0.0.1', port: 25565, username: 'TestOyuncu', version: '1.21.11', auth: 'offline' });
    const text = (d) => { try { return typeof d === 'string' ? d : JSON.stringify(d); } catch { return String(d); } };
    bot._client.on('packet', (data, meta) => {
      if (/title|subtitle/.test(meta.name)) log(`EKRAN ${meta.name}: ${text(data.text ?? data)}`);
      if (/sound/.test(meta.name)) log(`SES ${meta.name}: ${text(data.sound ?? data.soundId ?? data)}`);
    });
    bot.on('messagestr', (m) => log(`SOHBET: ${m}`));
    bot.once('spawn', () => { log('GİRİŞ: oyuncu sunucuya girdi'); resolve(bot); });
    bot.on('kicked', (r) => log(`ATILDI: ${text(r)}`));
    bot.on('error', (e) => { log(`HATA: ${e.message}`); reject(e); });
  });
}

(async () => {
  let bot = await baglan();
  await sleep(3000);

  log('--- 1) İlk uyarı: ekran + ses + açıklama');
  konsol('uyar TestOyuncu kufur');
  await sleep(3000);

  log('--- 2) Hemen ikinci uyarı: 30 sn bekleme devreye girmeli (konsolda)');
  konsol('uyar TestOyuncu hakaret');
  await sleep(1500);

  log('--- 3) Uyarılan oyuncu konuşabilmeli');
  bot.chat('uyaridan sonra konusabiliyorum');
  await sleep(1500);

  log('--- 4) 31 sn sonra aynı sebepten 2. uyarı → otomatik mute + SUSTURULDUN ekranı');
  await sleep(31000);
  konsol('uyar TestOyuncu kufur');
  await sleep(3000);

  log('--- 5) Susturulmuş oyuncu yazamaz, /msg kullanamaz');
  bot.chat('bu mesaj engellenmeli');
  await sleep(1000);
  bot.chat('/msg TestOyuncu ozel mesaj');
  await sleep(1500);

  log('--- 6) Geçmiş ve susturma kaldırma');
  konsol('cezagecmisi TestOyuncu');
  await sleep(1500);
  konsol('susturkaldir TestOyuncu');
  await sleep(1500);
  bot.chat('susturma kalkti konusabiliyorum');
  await sleep(1500);

  log('--- 7) Yeni oyuncu koruması: /sustur cinsellik → yalnızca uyarı');
  konsol('sustur TestOyuncu cinsellik');
  await sleep(3000);
  bot.chat('koruma sayesinde susturulmadim');
  await sleep(1500);

  log('--- 8) Oyun içi düzenleme: dosyaya yazma');
  konsol('cezasistemi sebep ayarla hakaret tekrar x3');
  await sleep(1500);
  konsol('cezasistemi uyari ekle reklam yok Reklam Yapmak');
  await sleep(1500);
  konsol('uyar');
  await sleep(1500);

  log('--- 9) Çevrimdışı uyarı: çık, uyar, tekrar gir');
  bot.quit();
  await sleep(3000);
  konsol('uyar TestOyuncu reklam');
  await sleep(2000);
  bot = await baglan();
  await sleep(5000);

  log('--- 10) 1.0.0 veritabanındaki eski kayıtlar');
  konsol('cezagecmisi Muscida1');
  await sleep(2000);

  bot.quit();
  await sleep(1000);
  log('BİTTİ');
  process.exit(0);
})().catch(e => { log('SENARYO HATASI: ' + e.stack); process.exit(1); });
