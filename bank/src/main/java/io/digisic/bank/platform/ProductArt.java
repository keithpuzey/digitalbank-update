package io.digisic.bank.platform;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Component;

/**
 * Original flat illustrations for catalogue items (shop products, grocery products, phones). They are drawn
 * as SVG from the item's name, so they need no image files and no internet access. Unknown items fall back to
 * a generic parcel picture in the category colour.
 */
@Component("productArt")
public class ProductArt {

    /** vertical/entity pairs that have pictures. */
    private static final Set<String> SUPPORTED = Set.of("retail/product", "grocery/product", "telecom/device", "telecom/plan");

    public boolean supports(String vertical, String entity) { return SUPPORTED.contains(vertical + "/" + entity); }

    /** keyword (lower case, matched against the item name) -> {motif, main, dark, light} */
    private static final Map<String, String[]> RULES = new LinkedHashMap<>();
    private static void r(String kw, String motif, String c, String d, String l) { RULES.put(kw, new String[] { motif, c, d, l }); }
    static {
        // --- shop ---
        r("headphone", "headphones", "#4f6bed", "#26336e", "#c9d3ff"); r("action camera", "camera", "#37474f", "#1b262c", "#90caf9");
        r("fitness watch", "watch", "#00acc1", "#37474f", "#e0f7fa"); r("speaker", "speaker", "#ff7043", "#4e342e", "#ffe0b2");
        r("charger", "charger", "#455a64", "#1c2a31", "#cfd8dc"); r("espresso", "espresso", "#b0bec5", "#37474f", "#ffe0b2");
        r("vacuum", "vacuum", "#5c6bc0", "#283593", "#e8eaf6"); r("dutch oven", "oven", "#e53935", "#4e1b1b", "#ffcdd2");
        r("pillow", "pillow", "#90a4ae", "#546e7a", "#eceff1"); r("lamp", "lamp", "#fbc02d", "#37474f", "#fff9c4");
        r("sweater", "sweater", "#8d6e63", "#4e342e", "#efebe9"); r("jacket", "jacket", "#2e7d32", "#1b4d20", "#c8e6c9");
        r("belt", "belt", "#6d4c41", "#3e2723", "#d7ccc8"); r("sneaker", "sneaker", "#e53935", "#37474f", "#ffffff");
        r("yoga", "mat", "#7e57c2", "#4527a0", "#d1c4e9"); r("dumbbell", "dumbbell", "#546e7a", "#263238", "#b0bec5");
        r("helmet", "helmet", "#ef6c00", "#4e342e", "#ffe0b2"); r("serum", "serum", "#f9a825", "#6d4c41", "#fff8e1");
        r("toothbrush", "toothbrush", "#26a69a", "#00695c", "#b2dfdb"); r("building blocks", "castle", "#e53935", "#1565c0", "#fdd835");
        r("stunt car", "toycar", "#1e88e5", "#0d47a1", "#bbdefb"); r("pragmatic", "book", "#c62828", "#7f0000", "#ffcdd2");
        r("cooking without", "book", "#ef6c00", "#8a3b00", "#ffe0b2"); r("atlas", "book", "#283593", "#0d1642", "#c5cae9");
        // --- grocery ---
        r("banana", "banana", "#fdd835", "#8d6e00", "#fff9c4"); r("spinach", "leaves", "#43a047", "#1b5e20", "#c8e6c9");
        r("chopped tomato", "tin", "#e53935", "#8e0000", "#ffcdd2"); r("tomato", "tomato", "#e53935", "#2e7d32", "#ffcdd2");
        r("apple", "apple", "#c62828", "#2e7d32", "#ffcdd2"); r("avocado", "avocado", "#33691e", "#1b3a0d", "#c5e1a5");
        r("sourdough", "loaf", "#c68642", "#7a4a1d", "#f3dcb8"); r("croissant", "croissant", "#e0a030", "#8a5a10", "#ffe9b0");
        r("wrap", "wraps", "#e6c88a", "#a8823c", "#fff3d6"); r("milk", "carton", "#42a5f5", "#1565c0", "#ffffff");
        r("egg", "eggs", "#d7b98e", "#8d6e63", "#fff3e0"); r("yoghurt", "pot", "#ec407a", "#ad1457", "#ffffff");
        r("oat", "carton", "#8bc34a", "#33691e", "#f1f8e9"); r("chicken", "meat", "#f4a98c", "#b45f3c", "#ffe0d2");
        r("salmon", "fish", "#ff8a65", "#bf360c", "#ffe0d2"); r("mince", "mince", "#b71c1c", "#5d0e0e", "#ef9a9a");
        r("rice", "sack", "#cfc7b8", "#7a6f5c", "#fffaf0"); r("spaghetti", "pasta", "#f9c74f", "#b8860b", "#fff3c4");
        r("olive oil", "bottle", "#7cb342", "#33691e", "#f0f4c3"); r("peas", "peas", "#66bb6a", "#2e7d32", "#c8e6c9");
        r("pizza", "pizza", "#f5b041", "#c0392b", "#fdebd0"); r("ice cream", "icecream", "#f8bbd0", "#8d6e63", "#ffffff");
        r("sparkling", "water", "#4dd0e1", "#00838f", "#e0f7fa"); r("orange juice", "carton", "#ff9800", "#e65100", "#fff3e0");
        r("coffee", "coffee", "#6d4c41", "#3e2723", "#d7ccc8"); r("dishwasher", "box", "#26c6da", "#006064", "#ffffff");
        r("kitchen roll", "roll", "#90caf9", "#5c6f8a", "#ffffff"); r("detergent", "jug", "#ab47bc", "#6a1b9a", "#f3e5f5");
        // --- phones ---
        r("fold", "foldphone", "#5e35b1", "#1a1033", "#b39ddb"); r("mini", "phone", "#00897b", "#102b28", "#80cbc4");
        r("lite", "phone", "#fb8c00", "#3a2305", "#ffcc80"); r("go", "phone", "#e91e63", "#3b0b1d", "#f48fb1");
        r("nova", "phone", "#1e88e5", "#0b2d52", "#90caf9"); r("pixelwave", "phone", "#43a047", "#0e2f12", "#a5d6a7");
        r("aurora", "phone", "#7e57c2", "#1b1033", "#d1c4e9");
    }

    private static final String[] PALETTE = { "#5c6bc0", "#26a69a", "#ef6c00", "#ab47bc", "#43a047", "#d81b60" };

    public String render(String name, String category) {
        String n = name == null ? "" : name.toLowerCase(Locale.ROOT);
        String[] hit = null;
        for (Map.Entry<String, String[]> e : RULES.entrySet()) if (n.contains(e.getKey())) { hit = e.getValue(); break; }
        String motif, c, d, l;
        if (hit != null) { motif = hit[0]; c = hit[1]; d = hit[2]; l = hit[3]; }
        else { motif = "parcel"; c = PALETTE[Math.floorMod(n.hashCode(), PALETTE.length)]; d = "#2b3445"; l = "#eef1f7"; }
        String body = motif(motif).replace("{C}", c).replace("{D}", d).replace("{L}", l);
        return "<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 240 160' role='img' aria-label='" + esc(name) + "'>"
                + "<defs><linearGradient id='bg' x1='0' y1='0' x2='1' y2='1'><stop offset='0' stop-color='" + l + "' stop-opacity='.55'/><stop offset='1' stop-color='#ffffff'/></linearGradient></defs>"
                + "<rect width='240' height='160' fill='url(#bg)'/><ellipse cx='120' cy='140' rx='62' ry='7' fill='#000' opacity='.09'/>"
                + body + "</svg>";
    }

    /** Picture for a mobile plan: SIM card, signal bars and the data allowance, coloured by plan type. */
    public String renderPlan(String name, String type, long dataGb, boolean fiveG) {
        String t = type == null ? "" : type.toUpperCase(Locale.ROOT);
        String c, d, l;
        switch (t) {
            case "PREPAID": c = "#fb8c00"; d = "#8a4b00"; l = "#ffe0b2"; break;
            case "SIM_ONLY": c = "#00897b"; d = "#00453e"; l = "#b2dfdb"; break;
            default: c = "#5e35b1"; d = "#2a1560"; l = "#d1c4e9";
        }
        String data = dataGb >= 500 ? "Unlimited" : dataGb + " GB";
        int bars = dataGb >= 100 ? 4 : dataGb >= 15 ? 3 : dataGb >= 5 ? 2 : 1;
        StringBuilder sb = new StringBuilder();
        sb.append("<svg xmlns='http://www.w3.org/2000/svg' viewBox='0 0 240 160' role='img' aria-label='").append(esc(name)).append("'>")
          .append("<defs><linearGradient id='bg' x1='0' y1='0' x2='1' y2='1'><stop offset='0' stop-color='").append(l).append("' stop-opacity='.6'/><stop offset='1' stop-color='#ffffff'/></linearGradient>")
          .append("<linearGradient id='sim' x1='0' y1='0' x2='1' y2='1'><stop offset='0' stop-color='").append(c).append("'/><stop offset='1' stop-color='").append(d).append("'/></linearGradient></defs>")
          .append("<rect width='240' height='160' fill='url(#bg)'/>")
          // SIM card
          .append("<path d='M46 40 H100 L118 58 V132 a8 8 0 0 1 -8 8 H46 a8 8 0 0 1 -8 -8 V48 a8 8 0 0 1 8 -8 Z' fill='url(#sim)'/>")
          .append("<rect x='56' y='74' width='52' height='40' rx='6' fill='#f4d27a'/><path d='M56 88 h52 M56 100 h52 M76 74 v40 M90 74 v40' stroke='#b8923a' stroke-width='2' fill='none'/>")
          // signal bars
          .append("<g fill='").append(c).append("'>");
        for (int i = 0; i < 4; i++) {
            int h = 14 + i * 11;
            sb.append("<rect x='").append(140 + i * 16).append("' y='").append(88 - h).append("' width='11' height='").append(h).append("' rx='3'").append(i < bars ? "" : " opacity='.25'").append("/>");
        }
        sb.append("</g>")
          .append("<text x='172' y='116' text-anchor='middle' font-family='Inter,Arial,sans-serif' font-weight='800' font-size='").append(data.length() > 6 ? 19 : 26).append("' fill='").append(d).append("'>").append(esc(data)).append("</text>")
          .append("<text x='172' y='132' text-anchor='middle' font-family='Inter,Arial,sans-serif' font-size='10' letter-spacing='1.5' fill='").append(d).append("' opacity='.7'>DATA</text>");
        if (fiveG) sb.append("<rect x='148' y='16' width='38' height='20' rx='10' fill='").append(d).append("'/><text x='167' y='30' text-anchor='middle' font-family='Inter,Arial,sans-serif' font-weight='800' font-size='12' fill='#fff'>5G</text>");
        return sb.append("</svg>").toString();
    }

    private static String esc(String s) { return s == null ? "" : s.replace("&", "&amp;").replace("'", "&#39;").replace("<", "&lt;"); }

    private static String motif(String m) {
        switch (m) {
        case "headphones": return "<path d='M66 96 A54 54 0 0 1 174 96' fill='none' stroke='{D}' stroke-width='11' stroke-linecap='round'/><rect x='54' y='86' width='30' height='48' rx='13' fill='{C}'/><rect x='156' y='86' width='30' height='48' rx='13' fill='{C}'/><rect x='54' y='98' width='10' height='24' rx='5' fill='{L}'/><rect x='176' y='98' width='10' height='24' rx='5' fill='{L}'/>";
        case "camera": return "<rect x='72' y='46' width='96' height='68' rx='14' fill='{D}'/><rect x='92' y='38' width='28' height='12' rx='4' fill='{C}'/><circle cx='120' cy='80' r='26' fill='#fff' opacity='.9'/><circle cx='120' cy='80' r='19' fill='{C}'/><circle cx='120' cy='80' r='8' fill='{D}'/><circle cx='113' cy='73' r='3' fill='#fff'/><circle cx='154' cy='58' r='4' fill='#ef5350'/>";
        case "watch": return "<rect x='98' y='14' width='44' height='132' rx='10' fill='{D}'/><rect x='84' y='44' width='72' height='72' rx='20' fill='{C}'/><rect x='92' y='52' width='56' height='56' rx='14' fill='#10242b'/><path d='M104 88 l10 -12 l8 8 l14 -18' fill='none' stroke='{L}' stroke-width='4' stroke-linecap='round' stroke-linejoin='round'/><rect x='156' y='70' width='5' height='14' rx='2' fill='{D}'/>";
        case "speaker": return "<rect x='80' y='30' width='80' height='100' rx='24' fill='{C}'/><circle cx='120' cy='68' r='22' fill='{D}'/><circle cx='120' cy='68' r='10' fill='{L}'/><circle cx='120' cy='108' r='9' fill='{D}'/><path d='M62 60 q-8 20 0 40 M178 60 q8 20 0 40' fill='none' stroke='{C}' stroke-width='4' stroke-linecap='round' opacity='.6'/>";
        case "charger": return "<rect x='86' y='42' width='68' height='68' rx='12' fill='{C}'/><rect x='104' y='22' width='9' height='22' rx='2' fill='{D}'/><rect x='127' y='22' width='9' height='22' rx='2' fill='{D}'/><rect x='108' y='110' width='24' height='10' fill='{D}'/><path d='M120 120 q0 24 40 22' fill='none' stroke='{D}' stroke-width='6' stroke-linecap='round'/><path d='M124 58 l-10 18 h10 l-6 18 l16 -24 h-11 l8 -12z' fill='#ffd54f'/>";
        case "espresso": return "<rect x='62' y='120' width='116' height='12' rx='4' fill='{D}'/><rect x='72' y='36' width='96' height='86' rx='10' fill='{C}'/><rect x='66' y='28' width='108' height='16' rx='7' fill='{D}'/><rect x='80' y='52' width='80' height='26' rx='5' fill='{D}' opacity='.85'/><rect x='116' y='80' width='8' height='18' fill='{D}'/><rect x='102' y='100' width='36' height='20' rx='4' fill='{L}'/><circle cx='88' cy='66' r='5' fill='#ef5350'/>";
        case "vacuum": return "<circle cx='120' cy='84' r='50' fill='{C}'/><circle cx='120' cy='84' r='38' fill='{D}'/><circle cx='120' cy='84' r='13' fill='{L}'/><circle cx='120' cy='84' r='5' fill='{C}'/><circle cx='150' cy='52' r='5' fill='#66bb6a'/><path d='M84 130 q-14 -4 -10 -14 M156 130 q14 -4 10 -14' fill='none' stroke='{D}' stroke-width='5' stroke-linecap='round'/>";
        case "oven": return "<circle cx='120' cy='46' r='9' fill='{D}'/><path d='M54 76 Q120 36 186 76 L186 84 L54 84 Z' fill='{D}'/><path d='M60 84 H180 V104 Q180 128 120 128 Q60 128 60 104 Z' fill='{C}'/><circle cx='52' cy='94' r='8' fill='{D}'/><circle cx='188' cy='94' r='8' fill='{D}'/><path d='M76 96 q0 16 20 22' fill='none' stroke='{L}' stroke-width='4' stroke-linecap='round' opacity='.7'/>";
        case "pillow": return "<rect x='50' y='62' width='130' height='62' rx='28' fill='{C}' opacity='.55'/><rect x='62' y='48' width='128' height='66' rx='30' fill='{L}' stroke='{C}' stroke-width='4'/><path d='M80 80 q20 -10 40 0 t40 0' fill='none' stroke='{C}' stroke-width='3' stroke-linecap='round'/>";
        case "lamp": return "<ellipse cx='96' cy='134' rx='34' ry='7' fill='{D}'/><path d='M96 134 L96 96 L140 56' fill='none' stroke='{D}' stroke-width='7' stroke-linecap='round' stroke-linejoin='round'/><path d='M122 40 L168 60 L150 90 L108 70 Z' fill='{C}'/><path d='M130 94 L168 130 L120 130 Z' fill='{L}' opacity='.8'/>";
        case "sweater": return "<path d='M82 38 Q120 54 158 38 L198 84 L172 102 L158 86 L158 130 L82 130 L82 86 L68 102 L42 84 Z' fill='{C}'/><path d='M96 38 Q120 60 144 38 Q120 46 96 38' fill='{L}'/><rect x='82' y='118' width='76' height='12' fill='{D}'/><path d='M58 92 l22 -14 M182 92 l-22 -14' stroke='{D}' stroke-width='5' opacity='.5'/><path d='M96 80 h48 M96 96 h48' stroke='{L}' stroke-width='3' opacity='.5'/>";
        case "jacket": return "<path d='M84 38 L120 30 L156 38 L198 86 L172 104 L158 88 L158 132 L82 132 L82 88 L68 104 L42 86 Z' fill='{C}'/><path d='M96 36 Q120 70 144 36 L156 38 L120 30 L84 38 Z' fill='{D}'/><line x1='120' y1='54' x2='120' y2='132' stroke='{L}' stroke-width='4'/><rect x='92' y='98' width='22' height='16' rx='3' fill='{D}'/><rect x='126' y='98' width='22' height='16' rx='3' fill='{D}'/>";
        case "belt": return "<rect x='36' y='68' width='170' height='26' rx='7' fill='{C}'/><rect x='94' y='58' width='38' height='46' rx='7' fill='none' stroke='{L}' stroke-width='7'/><rect x='110' y='72' width='22' height='5' fill='{L}'/><g fill='{L}'><circle cx='152' cy='81' r='3'/><circle cx='166' cy='81' r='3'/><circle cx='180' cy='81' r='3'/></g><path d='M40 72 H200 M40 90 H200' stroke='{D}' stroke-width='1.5' stroke-dasharray='4 3' opacity='.6'/>";
        case "sneaker": return "<path d='M44 112 L44 66 Q76 62 94 84 L142 96 Q184 100 196 118 L196 126 L44 126 Z' fill='{C}'/><rect x='44' y='118' width='152' height='14' rx='7' fill='{L}' stroke='{D}' stroke-width='2'/><path d='M96 84 l10 -10 M108 90 l10 -10 M120 94 l10 -10' stroke='{L}' stroke-width='4' stroke-linecap='round'/><path d='M44 66 Q52 100 44 112' fill='none' stroke='{D}' stroke-width='4'/>";
        case "mat": return "<rect x='42' y='66' width='128' height='60' rx='5' fill='{C}'/><circle cx='174' cy='96' r='32' fill='{D}'/><circle cx='174' cy='96' r='22' fill='{C}'/><circle cx='174' cy='96' r='12' fill='{D}'/><circle cx='174' cy='96' r='4' fill='{L}'/><path d='M54 78 h100 M54 96 h100 M54 114 h100' stroke='{L}' stroke-width='2' opacity='.5'/>";
        case "dumbbell": return "<rect x='74' y='74' width='92' height='12' rx='5' fill='{D}'/><rect x='46' y='52' width='24' height='56' rx='6' fill='{C}'/><rect x='170' y='52' width='24' height='56' rx='6' fill='{C}'/><rect x='34' y='62' width='14' height='36' rx='5' fill='{D}'/><rect x='192' y='62' width='14' height='36' rx='5' fill='{D}'/>";
        case "helmet": return "<path d='M50 108 Q52 36 124 36 Q190 40 192 108 Z' fill='{C}'/><path d='M50 108 H192 V118 H50 Z' fill='{D}'/><g fill='{L}'><rect x='86' y='52' width='14' height='30' rx='7' transform='rotate(-15 93 67)'/><rect x='112' y='48' width='14' height='34' rx='7'/><rect x='138' y='52' width='14' height='30' rx='7' transform='rotate(15 145 67)'/></g><path d='M92 118 Q120 146 150 118' fill='none' stroke='{D}' stroke-width='5'/>";
        case "serum": return "<rect x='92' y='64' width='56' height='66' rx='12' fill='{C}' opacity='.9'/><rect x='106' y='46' width='28' height='20' rx='4' fill='{D}'/><path d='M110 46 V32 Q120 16 130 32 V46 Z' fill='{D}'/><rect x='100' y='84' width='40' height='30' rx='4' fill='{L}'/><path d='M108 98 h24' stroke='{C}' stroke-width='4' stroke-linecap='round'/>";
        case "toothbrush": return "<rect x='56' y='72' width='128' height='16' rx='8' fill='{C}' transform='rotate(-18 120 80)'/><rect x='34' y='86' width='50' height='26' rx='10' fill='{D}' transform='rotate(-18 120 80)'/><g fill='{L}' transform='rotate(-18 120 80)'><rect x='40' y='74' width='4' height='14'/><rect x='48' y='74' width='4' height='14'/><rect x='56' y='74' width='4' height='14'/><rect x='64' y='74' width='4' height='14'/><rect x='72' y='74' width='4' height='14'/></g><circle cx='150' cy='84' r='5' fill='{L}'/>";
        case "castle": return "<rect x='54' y='76' width='132' height='52' fill='{C}'/><rect x='54' y='54' width='32' height='74' fill='{D}'/><rect x='154' y='54' width='32' height='74' fill='{D}'/><g fill='{L}'><rect x='54' y='46' width='10' height='10'/><rect x='76' y='46' width='10' height='10'/><rect x='154' y='46' width='10' height='10'/><rect x='176' y='46' width='10' height='10'/><rect x='54' y='68' width='132' height='8'/></g><path d='M104 128 V104 a16 16 0 0 1 32 0 V128 Z' fill='{D}'/>";
        case "toycar": return "<path d='M44 110 L52 90 Q58 78 76 78 L100 60 Q106 56 116 56 H146 Q156 56 164 66 L178 84 Q196 86 198 104 V116 H44 Z' fill='{C}'/><path d='M104 66 H146 L160 84 H96 Z' fill='{L}'/><circle cx='84' cy='116' r='17' fill='{D}'/><circle cx='84' cy='116' r='7' fill='{L}'/><circle cx='164' cy='116' r='17' fill='{D}'/><circle cx='164' cy='116' r='7' fill='{L}'/><rect x='116' y='96' width='20' height='6' rx='3' fill='{L}'/>";
        case "book": return "<rect x='72' y='24' width='96' height='116' rx='5' fill='{C}'/><rect x='72' y='24' width='12' height='116' rx='3' fill='{D}'/><rect x='94' y='42' width='62' height='34' rx='3' fill='{L}'/><path d='M96 92 h56 M96 104 h40 M96 116 h48' stroke='{L}' stroke-width='4' stroke-linecap='round' opacity='.8'/><circle cx='125' cy='59' r='9' fill='{C}'/>";
        case "banana": return "<path d='M64 52 C60 108 130 138 188 90 L178 80 C132 112 96 90 90 46 Z' fill='{C}' stroke='{D}' stroke-width='3' stroke-linejoin='round'/><path d='M80 50 C84 92 128 110 168 90' fill='none' stroke='{L}' stroke-width='4' opacity='.8'/><rect x='64' y='38' width='24' height='12' rx='3' fill='{D}'/><circle cx='186' cy='88' r='4' fill='{D}'/>";
        case "leaves": return "<g fill='{C}' stroke='{D}' stroke-width='2'><ellipse cx='92' cy='80' rx='24' ry='38' transform='rotate(-35 92 80)'/><ellipse cx='148' cy='80' rx='24' ry='38' transform='rotate(35 148 80)'/><ellipse cx='120' cy='70' rx='26' ry='44'/></g><path d='M120 120 V40 M92 100 L100 62 M148 100 L140 62' stroke='{L}' stroke-width='3' fill='none'/><path d='M120 120 V138' stroke='{D}' stroke-width='5'/>";
        case "tomato": return "<circle cx='120' cy='88' r='46' fill='{C}'/><ellipse cx='104' cy='72' rx='10' ry='6' fill='#fff' opacity='.35' transform='rotate(-30 104 72)'/><path d='M120 44 l8 12 l14 -8 l-4 14 l12 4 l-16 4 l-14 -2 l-14 6 l2 -14 l-14 -6 l16 -2 z' fill='{D}' transform='translate(0,-4)'/>";
        case "apple": return "<path d='M120 58 C96 44 64 60 70 96 C74 124 100 140 120 130 C140 140 166 124 170 96 C176 60 144 44 120 58 Z' fill='{C}'/><ellipse cx='98' cy='84' rx='8' ry='14' fill='#fff' opacity='.3' transform='rotate(20 98 84)'/><path d='M120 58 Q122 44 130 34' stroke='#5d4037' stroke-width='5' fill='none' stroke-linecap='round'/><path d='M128 42 q16 -12 30 -2 q-12 14 -30 2z' fill='{D}'/>";
        case "avocado": return "<path d='M120 24 C146 24 160 60 172 92 C184 128 156 142 120 142 C84 142 56 128 68 92 C80 60 94 24 120 24 Z' fill='{C}'/><path d='M120 40 C138 40 148 68 158 94 C166 120 146 130 120 130 C94 130 74 120 82 94 C92 68 102 40 120 40 Z' fill='{L}'/><circle cx='120' cy='98' r='20' fill='#795548'/><circle cx='114' cy='92' r='5' fill='#a1887f'/>";
        case "loaf": return "<ellipse cx='120' cy='96' rx='78' ry='40' fill='{C}'/><ellipse cx='120' cy='88' rx='78' ry='36' fill='{C}' stroke='{D}' stroke-width='3'/><g stroke='{L}' stroke-width='6' stroke-linecap='round' fill='none'><path d='M82 78 q10 -12 22 -14'/><path d='M112 72 q10 -10 22 -12'/><path d='M142 76 q10 -10 22 -10'/></g><path d='M60 92 q60 28 120 0' stroke='{D}' stroke-width='3' fill='none' opacity='.5'/>";
        case "croissant": return "<g fill='{C}' stroke='{D}' stroke-width='3'><ellipse cx='60' cy='112' rx='16' ry='26' transform='rotate(-50 60 112)'/><ellipse cx='84' cy='90' rx='18' ry='30' transform='rotate(-30 84 90)'/><ellipse cx='120' cy='80' rx='22' ry='34'/><ellipse cx='156' cy='90' rx='18' ry='30' transform='rotate(30 156 90)'/><ellipse cx='180' cy='112' rx='16' ry='26' transform='rotate(50 180 112)'/></g><path d='M120 50 v60 M98 58 l-6 50 M142 58 l6 50' stroke='{L}' stroke-width='3' opacity='.6'/>";
        case "wraps": return "<ellipse cx='120' cy='112' rx='64' ry='16' fill='{D}' opacity='.5'/><ellipse cx='120' cy='100' rx='64' ry='16' fill='{C}'/><ellipse cx='120' cy='88' rx='64' ry='16' fill='{L}' stroke='{C}' stroke-width='3'/><ellipse cx='120' cy='76' rx='64' ry='16' fill='{C}'/><ellipse cx='120' cy='64' rx='64' ry='16' fill='{L}' stroke='{D}' stroke-width='3'/><g fill='{D}' opacity='.35'><circle cx='100' cy='64' r='2'/><circle cx='130' cy='66' r='2'/><circle cx='148' cy='62' r='2'/></g>";
        case "carton": return "<path d='M80 56 L120 40 L160 56 V132 H80 Z' fill='{C}'/><path d='M80 56 L120 40 L160 56 L120 70 Z' fill='{D}' opacity='.35'/><path d='M120 70 V132' stroke='{D}' stroke-width='2' opacity='.35'/><circle cx='120' cy='98' r='18' fill='{L}'/><path d='M120 88 q10 10 0 20 q-10 -10 0 -20' fill='{C}'/><rect x='96' y='34' width='48' height='8' rx='3' fill='{D}'/>";
        case "eggs": return "<rect x='46' y='62' width='148' height='68' rx='12' fill='{C}'/><rect x='46' y='62' width='148' height='14' rx='6' fill='{D}' opacity='.45'/><g fill='{L}' stroke='{D}' stroke-width='2'><ellipse cx='78' cy='92' rx='14' ry='18'/><ellipse cx='120' cy='92' rx='14' ry='18'/><ellipse cx='162' cy='92' rx='14' ry='18'/><ellipse cx='78' cy='114' rx='14' ry='14' opacity='.0'/></g><g fill='{L}' opacity='.8'><ellipse cx='72' cy='88' rx='4' ry='7' transform='rotate(20 72 88)' fill='#fff'/></g>";
        case "pot": return "<path d='M78 62 H162 L152 130 H88 Z' fill='{L}' stroke='{C}' stroke-width='3'/><rect x='72' y='50' width='96' height='16' rx='5' fill='{C}'/><rect x='88' y='84' width='64' height='24' rx='5' fill='{C}'/><path d='M96 96 h48' stroke='#fff' stroke-width='4' stroke-linecap='round'/>";
        case "meat": return "<ellipse cx='120' cy='120' rx='78' ry='14' fill='#fff' stroke='{D}' stroke-width='2' opacity='.9'/><path d='M62 96 C60 62 110 40 150 54 C190 66 190 112 150 118 C110 126 66 122 62 96 Z' fill='{C}' stroke='{D}' stroke-width='3'/><path d='M90 90 q16 -14 30 -4 M118 100 q16 -12 32 -2' stroke='{L}' stroke-width='5' stroke-linecap='round' fill='none'/>";
        case "fish": return "<path d='M44 82 C80 40 150 40 184 82 C150 124 80 124 44 82 Z' fill='{C}'/><path d='M184 82 L214 58 V106 Z' fill='{D}'/><path d='M70 82 C100 68 140 68 168 82' stroke='{L}' stroke-width='5' fill='none' stroke-linecap='round'/><path d='M80 96 C108 88 140 88 164 96' stroke='{L}' stroke-width='4' fill='none' stroke-linecap='round' opacity='.7'/><circle cx='66' cy='76' r='5' fill='#222'/>";
        case "mince": return "<ellipse cx='120' cy='116' rx='76' ry='16' fill='#fff' stroke='{D}' stroke-width='2'/><g fill='{C}' stroke='{D}' stroke-width='2'><circle cx='86' cy='100' r='16'/><circle cx='120' cy='94' r='20'/><circle cx='154' cy='100' r='16'/><circle cx='104' cy='76' r='14'/><circle cx='138' cy='74' r='14'/><circle cx='120' cy='58' r='11'/></g><g fill='{L}'><circle cx='114' cy='88' r='3'/><circle cx='98' cy='72' r='3'/><circle cx='146' cy='96' r='3'/></g>";
        case "sack": return "<path d='M78 52 Q120 36 162 52 L172 130 H68 Z' fill='{C}' stroke='{D}' stroke-width='3'/><path d='M78 52 Q120 70 162 52' fill='none' stroke='{D}' stroke-width='3'/><rect x='92' y='76' width='56' height='36' rx='5' fill='{L}'/><g fill='{D}' opacity='.6'><ellipse cx='108' cy='94' rx='5' ry='2'/><ellipse cx='122' cy='90' rx='5' ry='2'/><ellipse cx='134' cy='98' rx='5' ry='2'/></g>";
        case "pasta": return "<rect x='84' y='34' width='72' height='100' rx='6' fill='{L}' stroke='{D}' stroke-width='3'/><g stroke='{C}' stroke-width='4' stroke-linecap='round'><path d='M96 46 V122'/><path d='M108 46 V122'/><path d='M120 46 V122'/><path d='M132 46 V122'/><path d='M144 46 V122'/></g><rect x='84' y='72' width='72' height='28' fill='#c62828' opacity='.9'/><path d='M96 86 h48' stroke='#fff' stroke-width='4' stroke-linecap='round'/>";
        case "bottle": return "<rect x='96' y='64' width='48' height='70' rx='14' fill='{C}'/><rect x='106' y='34' width='28' height='34' rx='6' fill='{C}'/><rect x='108' y='26' width='24' height='12' rx='3' fill='{D}'/><rect x='102' y='84' width='36' height='32' rx='4' fill='{L}'/><circle cx='120' cy='100' r='9' fill='{C}'/>";
        case "peas": return "<path d='M82 48 H158 L168 132 H72 Z' fill='{L}' stroke='{C}' stroke-width='3'/><path d='M82 48 L90 38 H150 L158 48' fill='{C}'/><g fill='{C}' stroke='{D}' stroke-width='2'><circle cx='108' cy='96' r='12'/><circle cx='132' cy='92' r='12'/><circle cx='120' cy='112' r='12'/><circle cx='142' cy='112' r='10'/><circle cx='98' cy='116' r='10'/></g>";
        case "pizza": return "<circle cx='120' cy='84' r='56' fill='{L}' stroke='{C}' stroke-width='8'/><circle cx='120' cy='84' r='46' fill='#e57373'/><circle cx='120' cy='84' r='42' fill='#ffe082'/><g fill='#c62828'><circle cx='100' cy='70' r='9'/><circle cx='136' cy='66' r='9'/><circle cx='118' cy='98' r='9'/><circle cx='146' cy='96' r='8'/><circle cx='92' cy='96' r='8'/></g><g fill='#2e7d32'><circle cx='122' cy='76' r='3'/><circle cx='104' cy='88' r='3'/><circle cx='140' cy='84' r='3'/></g>";
        case "icecream": return "<path d='M70 70 H170 L160 130 H80 Z' fill='{L}' stroke='{C}' stroke-width='3'/><ellipse cx='120' cy='70' rx='52' ry='12' fill='{C}'/><path d='M76 70 Q80 44 120 44 Q160 44 164 70' fill='{C}'/><rect x='84' y='88' width='72' height='24' rx='4' fill='{C}' opacity='.6'/><path d='M96 100 h48' stroke='#fff' stroke-width='4' stroke-linecap='round'/>";
        case "water": return "<g><rect x='64' y='60' width='34' height='72' rx='12' fill='{C}' opacity='.8'/><rect x='72' y='42' width='18' height='20' rx='4' fill='{C}' opacity='.8'/><rect x='70' y='36' width='22' height='8' rx='3' fill='{D}'/><rect x='104' y='60' width='34' height='72' rx='12' fill='{C}' opacity='.8'/><rect x='112' y='42' width='18' height='20' rx='4' fill='{C}' opacity='.8'/><rect x='110' y='36' width='22' height='8' rx='3' fill='{D}'/><rect x='144' y='60' width='34' height='72' rx='12' fill='{C}' opacity='.8'/><rect x='152' y='42' width='18' height='20' rx='4' fill='{C}' opacity='.8'/><rect x='150' y='36' width='22' height='8' rx='3' fill='{D}'/></g><g fill='#fff' opacity='.85'><circle cx='80' cy='96' r='3'/><circle cx='120' cy='84' r='3'/><circle cx='160' cy='100' r='3'/><circle cx='86' cy='112' r='2'/><circle cx='128' cy='110' r='2'/></g>";
        case "coffee": return "<path d='M78 54 L162 54 L170 132 H70 Z' fill='{C}'/><path d='M78 54 L84 38 H156 L162 54 Z' fill='{D}'/><ellipse cx='120' cy='96' rx='24' ry='30' fill='{L}'/><path d='M120 70 q14 26 0 52' stroke='{C}' stroke-width='5' fill='none' stroke-linecap='round'/>";
        case "box": return "<rect x='70' y='46' width='100' height='86' rx='6' fill='{C}'/><rect x='70' y='46' width='100' height='18' fill='{D}'/><circle cx='120' cy='98' r='22' fill='{L}'/><rect x='108' y='88' width='24' height='20' rx='5' fill='{C}'/><circle cx='186' cy='116' r='9' fill='{L}' stroke='{C}' stroke-width='3'/><circle cx='56' cy='122' r='7' fill='{L}' stroke='{C}' stroke-width='3'/>";
        case "roll": return "<rect x='74' y='42' width='92' height='84' rx='4' fill='{L}' stroke='{C}' stroke-width='3'/><ellipse cx='120' cy='42' rx='46' ry='12' fill='{L}' stroke='{C}' stroke-width='3'/><ellipse cx='120' cy='42' rx='12' ry='4' fill='{C}'/><path d='M74 126 Q120 140 166 126' fill='none' stroke='{C}' stroke-width='3'/><g fill='{C}' opacity='.5'><circle cx='96' cy='80' r='4'/><circle cx='120' cy='96' r='4'/><circle cx='144' cy='78' r='4'/></g>";
        case "jug": return "<path d='M80 58 H146 L160 132 H70 Z' fill='{C}'/><path d='M96 58 V40 Q96 30 108 30 H130 Q140 30 140 40 V58' fill='{D}'/><path d='M150 70 Q184 74 176 104 Q172 118 158 118' fill='none' stroke='{C}' stroke-width='9' stroke-linecap='round'/><rect x='86' y='80' width='60' height='36' rx='5' fill='{L}'/><circle cx='116' cy='98' r='10' fill='{C}'/>";
        case "tin": return "<rect x='80' y='48' width='80' height='84' rx='4' fill='{C}'/><ellipse cx='120' cy='48' rx='40' ry='9' fill='{L}' stroke='{D}' stroke-width='2'/><path d='M80 132 q40 14 80 0' fill='{D}'/><rect x='80' y='72' width='80' height='38' fill='{L}'/><circle cx='120' cy='91' r='12' fill='{C}'/><path d='M120 79 q6 -8 12 -6' stroke='{D}' stroke-width='3' fill='none'/>";
        case "phone": return "<rect x='84' y='18' width='72' height='126' rx='14' fill='{D}'/><rect x='90' y='26' width='60' height='110' rx='9' fill='{C}'/><path d='M90 100 Q120 70 150 96 V127 Q150 136 141 136 H99 Q90 136 90 127 Z' fill='{L}' opacity='.55'/><circle cx='120' cy='24' r='2.5' fill='{L}'/><g fill='{L}'><circle cx='102' cy='44' r='5'/><circle cx='120' cy='44' r='5'/><circle cx='138' cy='44' r='5'/><circle cx='102' cy='62' r='5'/><circle cx='120' cy='62' r='5'/><circle cx='138' cy='62' r='5'/></g>";
        case "foldphone": return "<rect x='46' y='28' width='72' height='106' rx='12' fill='{D}'/><rect x='122' y='28' width='72' height='106' rx='12' fill='{D}'/><rect x='52' y='34' width='60' height='94' rx='8' fill='{C}'/><rect x='128' y='34' width='60' height='94' rx='8' fill='{L}'/><path d='M60 110 Q82 74 108 96' stroke='{L}' stroke-width='5' fill='none' opacity='.7'/><circle cx='168' cy='46' r='4' fill='{D}'/><rect x='116' y='28' width='8' height='106' fill='{D}' opacity='.5'/>";
        default: return "<path d='M76 58 L120 40 L164 58 V112 L120 130 L76 112 Z' fill='{C}'/><path d='M76 58 L120 76 L164 58 M120 76 V130' stroke='{D}' stroke-width='4' fill='none' stroke-linejoin='round'/><path d='M100 49 L144 67' stroke='{L}' stroke-width='5' opacity='.8'/>";
        }
    }
}
