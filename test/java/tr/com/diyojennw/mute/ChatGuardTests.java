package tr.com.diyojennw.mute;

import tr.com.diyojennw.mute.model.Punishment.Type;

import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;

import java.util.ArrayList;
import java.util.List;

import static tr.com.diyojennw.mute.PluginTests.*;
import static tr.com.diyojennw.mute.TestKit.*;

/** Sohbet ve komut engeli ile giriş bildirimleri. */
@SuppressWarnings("deprecation")
final class ChatGuardTests {

    private ChatGuardTests() {}

    static void chatGuardTests() throws Exception {
        group("11. Sohbet ve komut engeli");
        test("Susturulmamış oyuncu konuşabilir", () -> {
            fresh();
            yes(chat(ali), "engellendi");
        });
        test("Eski ayarda bekleme varsayılanı 3 sn; iptal ve bildirim birbirinden bağımsız", () -> {
            fresh();
            eq(plugin.settings().mutedMessageCooldown(), 3000L);
            cmd(rehber, "sustur", "Ali", "hakaret");
            ali.take();
            yes(!chat(ali), "ilk sohbet engellenmedi");
            eq(ali.take().size(), 6);
            yes(!chat(ali), "ikinci sohbet engellenmedi");
            yes(!command(ali, "/msg Veli selam"), "komut engellenmedi");
            AsyncPlayerChatEvent legacy = new AsyncPlayerChatEvent(ali);
            guard().onLegacyChat(legacy);
            yes(legacy.isCancelled(), "eski sohbet engellenmedi");
            eq(ali.take(), List.of());
            Thread.sleep(3000);
            yes(!chat(ali), "bekleme dolunca sohbet engellenmedi");
            eq(ali.take().size(), 6);
        });
        test("Bekleme yok ise her engellenen denemede altı satır görünür", () -> {
            fresh(c -> put(c, "genel.susturulmus-mesaj-bekleme", "yok"), null);
            cmd(admin, "msustur", "Ali", "sinirsiz", "İstek");
            assertMuteFrame(ali, "Admin", "İstek", "Sınırsız");
            yes(!chat(ali), "ilk sohbet engellenmedi");
            assertMuteFrame(ali, "Admin", "İstek", "Sınırsız");
            yes(!chat(ali), "ikinci sohbet engellenmedi");
            assertMuteFrame(ali, "Admin", "İstek", "Sınırsız");
        });
        test("Susturulmuş oyuncu yazamaz, kalan süreyi görür", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            ali.take();
            yes(!chat(ali), "konuşabildi");
            assertMuteFrame(ali, "Rehber", "Hakaret", "2 saat");
        });
        test("Eski sohbet olayı da engellenir (EssentialsChat/LPC uyumu)", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            AsyncPlayerChatEvent e = new AsyncPlayerChatEvent(ali);
            guard().onLegacyChat(e);
            yes(e.isCancelled(), "eski olay engellenmedi");
        });
        test("Özel mesaj komutları engellenir: /msg, /r, /MSG, /essentials:msg", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            ali.take();
            for (String c : List.of("/msg Veli selam", "/r selam", "/MSG Veli x", "/essentials:msg Veli x", "/tell Veli x")) yes(!command(ali, c), c + " engellenmedi");
            assertMuteFrame(ali, "Rehber", "Hakaret", "2 saat");
        });
        test("Diğer komutlar serbest: /spawn, /msustur'a benzeyen /msgtoggle", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "hakaret");
            yes(command(ali, "/spawn"), "/spawn engellendi");
            yes(command(ali, "/msgtoggle"), "/msgtoggle engellendi");
        });
        test("Susturulmamış oyuncunun /msg kullanımı serbest", () -> {
            fresh();
            yes(command(ali, "/msg Veli selam"), "engellendi");
        });
        test("Süresi dolmuş ceza engellemez", () -> {
            fresh();
            long now = System.currentTimeMillis();
            insert(ali.getUniqueId(), "Ali", Type.SEBEPLI, "hakaret", "saygi", now - 3 * HOUR, now - HOUR);
            yes(chat(ali), "süresi dolan ceza engelledi");
        });
        test("Girişte kalan süre bildirilir", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "kufur");
            quit(ali);
            ali.take();
            join(ali);
            assertMuteFrame(ali, "Rehber", "Küfür", "4 saat");
        });
        test("giriste-bildir: false → girişte mesaj yok", () -> {
            fresh(c -> put(c, "genel.giriste-bildir", false), null);
            cmd(rehber, "sustur", "Ali", "kufur");
            quit(ali);
            ali.take();
            join(ali);
            eq(ali.take(), List.of());
        });
        test("Girişi engellenen (ban vb.) oyuncu önbelleğe alınmaz", () -> {
            fresh();
            TestPlayer banli = oyuncu("Banli");
            guard().onPreLogin(new AsyncPlayerPreLoginEvent(banli.getUniqueId(), "Banli", AsyncPlayerPreLoginEvent.Result.KICK_BANNED));
            insert(banli.getUniqueId(), "Banli", Type.SEBEPLI, "hakaret", "saygi", System.currentTimeMillis(), System.currentTimeMillis() + HOUR);
            yes(plugin.service().activeMute(banli.getUniqueId(), System.currentTimeMillis()).isEmpty(), "önbelleğe alındı");
        });
        test("Çıkışta önbellek boşaltılır", () -> {
            fresh();
            cmd(rehber, "sustur", "Ali", "kufur");
            quit(ali);
            yes(plugin.service().activeMute(ali.getUniqueId(), System.currentTimeMillis()).isEmpty(), "önbellek boşaltılmadı");
        });
        test("engellenen-komutlar listesi config'den değiştirilebilir", () -> {
            fresh(c -> put(c, "genel.engellenen-komutlar", new ArrayList<>(List.of("ozelkomut"))), null);
            cmd(rehber, "sustur", "Ali", "hakaret");
            yes(!command(ali, "/ozelkomut"), "yeni komut engellenmedi");
            yes(command(ali, "/msg x"), "listeden çıkarılan komut hâlâ engelli");
        });
    }
}
