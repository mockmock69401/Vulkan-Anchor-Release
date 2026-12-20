package net.vulkanmod.visuals.render;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * 2026-12-20: the latitude the sun's path takes for a game language (SunOrbit): its
 * country's capital or, where far more people live elsewhere, that city (Sydney, Johannesburg, Sao Paulo, Lagos); a regional language's own
 * region. Degrees, north positive. A language of no place (Klingon, Quenya, Toki Pona) and one not listed have the United States', as the
 * game's own default language; one listed only under another country (es_xx) has its language's home.
 */
public final class LanguageLatitude {
    public static final float DEFAULT = 39.0f;

    private static final String TABLE = """
            af_za -26.2, ar_sa 24.7, ast_es 43.4, az_az 40.4, ba_ru 54.7, bar 48.1, be_by 53.9, be_latn 53.9, bg_bg 42.7, br_fr 48.1, brb 51.6, bs_ba 43.9, ca_es 41.4, cs_cz 50.1, cv_cu 56.1, cy_gb 51.5,
            da_dk 55.7, de_at 48.2, de_ch 46.9, de_de 52.5, el_gr 38.0, en_au -33.9, en_ca 45.4, en_gb 51.5, en_nz -41.3, en_pt 18.0, en_ud 39.0, en_us 39.0, enp 51.5, enws 52.2, eo_uy 50.0,
            es_ar -34.6, es_cl -33.4, es_ec -0.2, es_es 40.4, es_mx 19.4, es_uy -34.9, es_ve 10.5, esan 37.4, et_ee 59.4, eu_es 43.3, fa_ir 35.7, fi_fi 60.2, fil_ph 14.6, fo_fo 62.0,
            fr_ca 46.8, fr_ch 46.2, fr_fr 48.9, fra_de 49.5, fur_it 46.1, fy_nl 53.2, ga_ie 53.3, gd_gb 57.5, gl_es 42.9, go_fr 48.1, got_de 48.0, hal_ua 49.8, haw_us 21.3, he_il 31.8, hi_in 28.6,
            hn_no 59.9, hr_hr 45.8, hu_hu 47.5, hy_am 40.2, id_id -6.2, ig_ng 6.5, io_en 50.0, is_is 64.1, isv 49.0, it_it 41.9, ja_jp 35.7, jbo_en 39.0, ka_ge 41.7, kk_kz 51.2, kn_in 13.0,
            ko_kr 37.6, ksh 50.9, kw_gb 50.3, ky_kg 42.9, la_la 41.9, lb_lu 49.6, li_li 50.9, lmo 45.5, lo_la 18.0, lol_us 39.0, lt_lt 54.7, lv_lv 56.9, lzh 34.3, mk_mk 42.0, mn_mn 47.9,
            ms_my 3.1, mt_mt 35.9, nah 19.4, nds_de 53.6, nl_be 50.9, nl_nl 52.4, nn_no 60.4, no_no 59.9, oc_fr 43.6, ovd 61.2, pl_pl 52.2, pls 18.6, pt_br -23.6, pt_pt 38.7, qcb_es 43.5,
            qid -6.2, qya_aa 39.0, ro_ro 44.4, rpr 59.9, ru_ru 55.8, ry_ua 48.6, sah_sah 62.0, se_no 69.0, sk_sk 48.1, sl_si 46.1, so_so 2.0, sq_al 41.3, sr_cs 44.8, sr_sp 44.8, sv_se 59.3,
            sxu 51.3, szl 50.3, ta_in 13.1, th_th 13.8, tl_ph 14.6, tlh_aa 39.0, tok 39.0, tr_tr 39.9, tt_ru 55.8, tzo_mx 16.7, uk_ua 50.5, uz_uz 41.3, val_es 39.5, vec_it 45.4, vi_vn 21.0,
            vp_vl 39.0, vro 57.8, yi_de 52.5, yo_ng 7.4, zh_cn 39.9, zh_hk 22.3, zh_tw 25.0, zlm_arab 3.1
            """;

    /** A language's home, for a country of it that is not listed. */
    private static final Map<String, String> HOME = Map.of("en", "en_us", "es", "es_es", "pt", "pt_pt", "fr", "fr_fr", "de", "de_de", "nl", "nl_nl",
            "zh", "zh_cn", "sr", "sr_sp");

    private static final Map<String, Float> LATITUDES = new HashMap<>();
    private static final Map<String, Float> LANGUAGES = new HashMap<>();

    static {
        for (String entry : TABLE.split(",")) {
            String[] e = entry.trim().split(" ");
            LATITUDES.put(e[0], Float.parseFloat(e[1]));
        }
        LATITUDES.forEach((code, latitude) -> LANGUAGES.putIfAbsent(language(code), latitude));
        HOME.forEach((language, code) -> LANGUAGES.put(language, LATITUDES.get(code)));
    }

    private LanguageLatitude() {
    }

    /** The latitude for a language code (ko_kr); DEFAULT for null and unknown ones. */
    public static float of(String code) {
        if (code == null) return DEFAULT;
        Float known = LATITUDES.get(code);
        if (known == null) {
            String c = code.toLowerCase(Locale.ROOT).replace('-', '_');
            known = LATITUDES.getOrDefault(c, LANGUAGES.get(language(c)));
        }
        return known == null ? DEFAULT : known;
    }

    private static String language(String code) {
        int end = code.indexOf('_');
        return end < 0 ? code : code.substring(0, end);
    }

    /** The listed codes, for tests. */
    static Map<String, Float> table() {
        return Map.copyOf(LATITUDES);
    }
}
