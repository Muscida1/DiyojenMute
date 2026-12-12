package tr.com.diyojennw.mute.model;

import java.util.Map;

/**
 * Mute kategorisi (ör. Saygı: küfür, hakaret, cinsellik).
 *
 * @param forgetAfter       son susturmadan sonra her bu kadar temiz geçen sürede en eski ceza unutulur (ms), 0 = hiç
 * @param otherReasonWeight aynı kategorideki farklı sebepli cezaların tekrar hesabındaki ağırlığı (1 = aynı sebep gibi)
 */
public record Category(String key, String name, long forgetAfter, double otherReasonWeight, Map<String, Reason> reasons) {}
