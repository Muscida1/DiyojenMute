package tr.com.diyojennw.mute.service;

import tr.com.diyojennw.mute.config.Messages;
import tr.com.diyojennw.mute.config.Settings;
import tr.com.diyojennw.mute.service.Punisher.Target;

import org.bukkit.command.CommandSender;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicReference;

/**
 * İşlem kilidi: bir oyuncuya uyarı veya mute uygulandıktan sonra "islem-bekleme-suresi" boyunca
 * (varsayılan 30 sn) başka bir işlem yapılamaz. Aynı olaya aynı anda müdahale eden yetkililerden
 * yalnızca ilki geçer; böylece bir suça iki ceza verilmez.
 *
 * compute() atomik olduğu için aynı milisaniyede yazılan iki komuttan da yalnızca biri kilidi alır.
 */
public final class ActionLock {

    /** Kilidi tutan işlem. Sınıf (record değil): geri verirken yalnızca aynı nesne silinsin diye kimlikle karşılaştırılır. */
    public static final class Holder {
        private final long time;
        private final String staff;

        private Holder(long time, String staff) {
            this.time = time;
            this.staff = staff;
        }
    }

    private static final long MILLIS_PER_SECOND = 1_000;

    private final Map<UUID, Holder> locks = new ConcurrentHashMap<>();

    /** Kilit kapalıyken (islem-bekleme-suresi: yok) dönen işaret. */
    private static final Holder UNLOCKED = new Holder(0, "");

    /**
     * Kilidi bu yetkili adına alır ve işlemin işaretini döner.
     * Başkası yakın zamanda işlem yaptıysa yetkiliye bildirip null döner.
     */
    public Holder claim(CommandSender sender, Target target, Settings s) {
        long cooldown = s.actionCooldown();
        if (cooldown <= 0) return UNLOCKED;
        long now = System.currentTimeMillis();
        Holder mine = new Holder(now, sender.getName());
        AtomicReference<Holder> blocking = new AtomicReference<>();
        locks.compute(target.uuid(), (uuid, held) -> {
            if (held != null && now - held.time < cooldown) {
                blocking.set(held);
                return held;
            }
            return mine;
        });
        Holder held = blocking.get();
        if (held == null) return mine;
        long elapsed = now - held.time;
        Messages.send(sender, s.msg("islem-bekleme", "oyuncu", target.name(), "yetkili", held.staff,
                "gecen", elapsed / MILLIS_PER_SECOND, "kalan", (cooldown - elapsed + (MILLIS_PER_SECOND - 1)) / MILLIS_PER_SECOND));
        return null;
    }

    /** İşlem uygulanmadıysa (ör. oyuncu zaten susturulmuş) kilidi geri verir; başkasının kilidine dokunmaz. */
    public void giveBack(UUID player, Holder mine) {
        if (mine != null && mine != UNLOCKED) locks.remove(player, mine);
    }

    /** /susturkaldir ve /uyarikaldir sonrası: hatalı işlem hemen düzeltilebilsin diye kilit kalkar. */
    public void release(UUID player) {
        locks.remove(player);
    }
}
