package com.tadeasfort.reality_scraper.util;

import com.tadeasfort.reality_scraper.model.User;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;

public class SubdistrictMapping {

    private static final Map<String, Set<User.PragueDistrict>> SUBDISTRICT_TO_DISTRICT_MAPPING = new HashMap<>();

    static {
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("benice", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("běchovice", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("bohnice", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("braník", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("břevnov",
                Set.of(User.PragueDistrict.PRAGUE_5, User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("březiněves", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("bubeneč",
                Set.of(User.PragueDistrict.PRAGUE_6, User.PragueDistrict.PRAGUE_7));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("čakovice", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("černý most", Set.of(User.PragueDistrict.PRAGUE_14));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("čimice", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dejvice", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dolní chabry", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dolní měcholupy", Set.of(User.PragueDistrict.PRAGUE_15));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dolní počernice", Set.of(User.PragueDistrict.PRAGUE_20));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("dubeč", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("ďáblice", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("háje", Set.of(User.PragueDistrict.PRAGUE_11));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hájek u uhříněvsi", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hloubětín",
                Set.of(User.PragueDistrict.PRAGUE_10, User.PragueDistrict.PRAGUE_14, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hlubočepy", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hodkovičky", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("holešovice",
                Set.of(User.PragueDistrict.PRAGUE_7, User.PragueDistrict.PRAGUE_1));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("holyně", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("horní měcholupy", Set.of(User.PragueDistrict.PRAGUE_15));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("horní počernice", Set.of(User.PragueDistrict.PRAGUE_20));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hostavice", Set.of(User.PragueDistrict.PRAGUE_14));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hostivař", Set.of(User.PragueDistrict.PRAGUE_15));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hradčany",
                Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("hrdlořezy",
                Set.of(User.PragueDistrict.PRAGUE_9, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("chodov", Set.of(User.PragueDistrict.PRAGUE_11));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("cholupice", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("jinonice",
                Set.of(User.PragueDistrict.PRAGUE_5, User.PragueDistrict.PRAGUE_13));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("josefov", Set.of(User.PragueDistrict.PRAGUE_1));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kamýk", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("karlín", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kbely", Set.of(User.PragueDistrict.PRAGUE_19));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("klánovice", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kobylisy", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("koloděje", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kolovraty", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("komořany", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("košíře", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("královice", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("krč", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("křeslice", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kunratice", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("kyje", Set.of(User.PragueDistrict.PRAGUE_14));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lahovice", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("letňany", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lhotka", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("libeň",
                Set.of(User.PragueDistrict.PRAGUE_7, User.PragueDistrict.PRAGUE_8, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("liboc", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("libuš", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lipany", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lipence", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lochkov", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("lysolaje", Set.of(User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("malá chuchle", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("malá strana",
                Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("malešice",
                Set.of(User.PragueDistrict.PRAGUE_10, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("michle",
                Set.of(User.PragueDistrict.PRAGUE_4, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("miškovice", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("modřany", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("motol", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nebušice", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nedvězí u říčan", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nové město",
                Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_2, User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("nusle",
                Set.of(User.PragueDistrict.PRAGUE_2, User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("petrovice", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("písnice", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("pitkovice", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("podolí", Set.of(User.PragueDistrict.PRAGUE_4));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("prosek", Set.of(User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("přední kopanina", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("radlice", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("radotín", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("ruzyně", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("řeporyje",
                Set.of(User.PragueDistrict.PRAGUE_5, User.PragueDistrict.PRAGUE_13));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("řepy", Set.of(User.PragueDistrict.PRAGUE_17));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("satalice", Set.of(User.PragueDistrict.PRAGUE_19));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("sedlec", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("slivenec", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("smíchov", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("sobín", Set.of(User.PragueDistrict.PRAGUE_17));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("staré město", Set.of(User.PragueDistrict.PRAGUE_1));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("stodůlky", Set.of(User.PragueDistrict.PRAGUE_13));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("strašnice",
                Set.of(User.PragueDistrict.PRAGUE_3, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("střešovice", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("střížkov",
                Set.of(User.PragueDistrict.PRAGUE_8, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("suchdol", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("šeberov", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("štěrboholy", Set.of(User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("točná", Set.of(User.PragueDistrict.PRAGUE_12));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("troja",
                Set.of(User.PragueDistrict.PRAGUE_7, User.PragueDistrict.PRAGUE_8));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("třebonice",
                Set.of(User.PragueDistrict.PRAGUE_17, User.PragueDistrict.PRAGUE_13));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("třeboradice", Set.of(User.PragueDistrict.PRAGUE_18));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("uhříněves", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("újezd u průhonic", Set.of(User.PragueDistrict.PRAGUE_22));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("újezd nad lesy", Set.of(User.PragueDistrict.PRAGUE_21));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("veleslavín", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("velká chuchle", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vinohrady",
                Set.of(User.PragueDistrict.PRAGUE_1, User.PragueDistrict.PRAGUE_2, User.PragueDistrict.PRAGUE_3,
                        User.PragueDistrict.PRAGUE_4, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vinoř", Set.of(User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vokovice", Set.of(User.PragueDistrict.PRAGUE_6));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vršovice", Set.of(User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vysočany",
                Set.of(User.PragueDistrict.PRAGUE_3, User.PragueDistrict.PRAGUE_9));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("vyšehrad", Set.of(User.PragueDistrict.PRAGUE_2));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("záběhlice",
                Set.of(User.PragueDistrict.PRAGUE_4, User.PragueDistrict.PRAGUE_10));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("zadní kopanina", Set.of(User.PragueDistrict.PRAGUE_5));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("zbraslav", Set.of(User.PragueDistrict.PRAGUE_16));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("zličín", Set.of(User.PragueDistrict.PRAGUE_17));
        SUBDISTRICT_TO_DISTRICT_MAPPING.put("žižkov",
                Set.of(User.PragueDistrict.PRAGUE_10, User.PragueDistrict.PRAGUE_3, User.PragueDistrict.PRAGUE_8));
    }

    public static Map<String, Set<User.PragueDistrict>> getSubdistrictMapping() {
        return Map.copyOf(SUBDISTRICT_TO_DISTRICT_MAPPING);
    }

    public static Set<User.PragueDistrict> getDistrictsForSubdistrict(String subdistrict) {
        if (subdistrict == null) {
            return Set.of();
        }
        return SUBDISTRICT_TO_DISTRICT_MAPPING.getOrDefault(subdistrict.toLowerCase().trim(), Set.of());
    }

    public static boolean isKnownSubdistrict(String subdistrict) {
        if (subdistrict == null) {
            return false;
        }
        return SUBDISTRICT_TO_DISTRICT_MAPPING.containsKey(subdistrict.toLowerCase().trim());
    }

    /**
     * Extract Prague district from an address by finding known subdistricts
     * Returns the first matching district if multiple are found
     */
    public static User.PragueDistrict extractDistrictFromAddress(String address) {
        if (address == null || address.trim().isEmpty()) {
            return null;
        }

        String normalizedAddress = address.toLowerCase().trim();

        // Check for each known subdistrict in the address
        for (Map.Entry<String, Set<User.PragueDistrict>> entry : SUBDISTRICT_TO_DISTRICT_MAPPING.entrySet()) {
            String subdistrict = entry.getKey();
            Set<User.PragueDistrict> districts = entry.getValue();

            if (normalizedAddress.contains(subdistrict)) {
                // Return the first district if multiple options exist
                return districts.iterator().next();
            }
        }

        return null;
    }
}
