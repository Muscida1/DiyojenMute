package tr.com.diyojennw.mute.model;

import tr.com.diyojennw.mute.util.Text;

import java.util.List;

/**
 * Mute sebebi (sebepler.yml > kategoriler.&lt;kategori&gt;.sebepler.&lt;anahtar&gt;).
 *
 * @param duration   ilk ceza süresi (ms) ya da {@link Text#PERMANENT}
 * @param max        süre artsa bile geçemeyeceği sınır (ms), 0 = sınır yok
 * @param warnFirst  ilk seferde susturmak yerine uyarı verilsin mi ("once-uyari")
 * @param permission bu sebebi kullanmak için gereken ek izin, yoksa null
 */
public record Reason(String key, String name, String categoryKey, long duration, RepeatRule repeat,
                     long max, boolean warnFirst, String permission, List<String> aliases) {

    public boolean permanent() {
        return duration == Text.PERMANENT;
    }
}
