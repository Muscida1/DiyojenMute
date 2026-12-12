package tr.com.diyojennw.mute.model;

import java.util.List;

/**
 * /uyar sebebi (uyarilar.yml).
 *
 * @param muteReasonKey sınır dolunca uygulanacak mute sebebi (sebepler.yml), null ise hiç mute atılmaz
 * @param threshold     kaçıncı uyarıda mute atılacağı (bu uyarı dahil), 0 ise hiç
 * @param message       oyuncuya gösterilen kural açıklaması
 */
public record WarnReason(String key, String name, String muteReasonKey, int threshold, String message,
                         String permission, List<String> aliases) {

    public boolean mutes() {
        return muteReasonKey != null && threshold > 0;
    }
}
