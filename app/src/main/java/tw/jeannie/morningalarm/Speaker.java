package tw.jeannie.morningalarm;

import android.content.Context;
import android.content.pm.PackageManager;
import android.speech.tts.TextToSpeech;
import android.speech.tts.Voice;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.MissingResourceException;
import java.util.Set;

/** 挑選和設定手機的中文語音。 */
final class Speaker {
    static final String GOOGLE = "com.google.android.tts";
    private Speaker() {}

    static boolean hasGoogle(Context c) {
        try { c.getPackageManager().getPackageInfo(GOOGLE, 0); return true; }
        catch (PackageManager.NameNotFoundException e) { return false; }
    }

    /** 有 Google 語音就優先用它，通常比手機廠商內建的自然。 */
    static TextToSpeech open(Context c, TextToSpeech.OnInitListener l) {
        return hasGoogle(c) ? new TextToSpeech(c, l, GOOGLE) : new TextToSpeech(c, l);
    }

    /** 可以用的中文聲音：台灣中文優先，沒有才列其他中文；品質好的排前面。 */
    static List<Voice> voices(TextToSpeech tts) {
        List<Voice> taiwan = new ArrayList<>(), other = new ArrayList<>();
        Set<Voice> all = null;
        try { all = tts.getVoices(); } catch (RuntimeException e) { /* 有些語音引擎不支援 */ }
        if (all != null) for (Voice v : all) {
            if (v == null || v.getLocale() == null) continue;
            if (v.getFeatures() != null && v.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)) continue;
            String lang = v.getLocale().getLanguage(), country = "";
            try { country = v.getLocale().getISO3Country(); } catch (MissingResourceException e) { country = v.getLocale().getCountry(); }
            if (!lang.equals("zh") && !lang.equals("cmn") && !lang.equals("zho")) continue;
            if (country.equalsIgnoreCase("TWN") || country.equalsIgnoreCase("TW")) taiwan.add(v);
            else if (!country.equalsIgnoreCase("HKG") && !country.equalsIgnoreCase("HK")) other.add(v);
        }
        List<Voice> out = taiwan.isEmpty() ? other : taiwan;
        out.sort((a, b) -> a.getQuality() != b.getQuality() ? b.getQuality() - a.getQuality() : a.getName().compareTo(b.getName()));
        return out;
    }

    /** 套用使用者選的聲音。offline 時改用不需要網路的。沒有任何中文語音就回傳 false。 */
    static boolean setup(TextToSpeech tts, Store s, boolean offline) {
        int ok = tts.setLanguage(Locale.TAIWAN);
        if (ok < TextToSpeech.LANG_AVAILABLE) ok = tts.setLanguage(Locale.CHINA);
        String chosen = s.voice();
        Voice local = null;
        for (Voice v : voices(tts)) {
            boolean online = v.isNetworkConnectionRequired();
            if (v.getName().equals(chosen) && !(online && offline)) return tts.setVoice(v) == TextToSpeech.SUCCESS || ok >= TextToSpeech.LANG_AVAILABLE;
            if (local == null && !online) local = v;
        }
        if (local != null && tts.setVoice(local) == TextToSpeech.SUCCESS) return true;
        return ok >= TextToSpeech.LANG_AVAILABLE;
    }

    /** 警告只比平常低一點點，太低會像機器人。 */
    static void tone(TextToSpeech tts, Store s, boolean stern) {
        tts.setPitch(stern ? 0.94f : 1f);
        tts.setSpeechRate(s.speed() / 100f);
    }
}
