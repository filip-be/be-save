package io.github.filipbe.besave.banks

/**
 * The kinds of shops and services, with the codes that card payments have for them (ISO 18245). They are in Polish on
 * every phone, because they become part of what the Categories say. Codes that tell nothing about a shop are left out.
 */
private val CODES = mapOf(
    // Home
    "czynsz i zarządcy nieruchomości" to "6513",
    "dostawcy prądu, gazu i wody" to "4900",
    "opał" to "5983",
    "operatorzy telefonii i internetu" to "4813 4814 4816",
    "sklepy budowlane i z narzędziami" to "5039 5072 5074 5200 5211 5231 5251",
    "sklepy meblowe" to "5021 5712",
    "sklepy z wyposażeniem domu" to "5713 5714 5718 5719",
    "sklepy z AGD" to "5722",
    "sklepy ogrodnicze" to "5193 5261",
    "usługi remontowe" to "1520 1711 1731 1740 1750 1761 1771 1799",
    "naprawy sprzętu" to "7622 7623 7629 7631 7641 7692 7699",
    "sprzątanie i pralnie" to "7210 7211 7216 7217 7349",
    "ubezpieczenia" to "5960 6300 6381 6399",
    // Food
    "supermarkety i sklepy spożywcze" to "5297 5298 5411 5451 5499",
    "sklepy mięsne" to "5422",
    "piekarnie i cukiernie" to "5441 5462",
    "sklepy z alkoholem" to "5921",
    "restauracje" to "5811 5812",
    "fast foody" to "5814",
    "bary i puby" to "5813",
    // Transport
    "stacje paliw" to "5541 5542",
    "ładowanie samochodów elektrycznych" to "5552",
    "warsztaty samochodowe" to "7531 7534 7535 7538 7549",
    "części samochodowe i opony" to "5531 5532 5533",
    "myjnie samochodowe" to "7542",
    "salony samochodowe i motocyklowe" to "5511 5521 5551 5571 5599",
    "wypożyczalnie samochodów" to "3351-3500 7512 7513 7519",
    "parkingi" to "7523",
    "opłaty za autostrady" to "4784",
    "komunikacja miejska" to "4111",
    "kolej" to "4112 4011",
    "autobusy" to "4131",
    "taksówki" to "4121",
    // Health
    "apteki i drogerie" to "5122 5912",
    "lekarze i przychodnie" to "8011 8031 8041 8049 8050 8062 8099",
    "dentyści" to "8021",
    "badania laboratoryjne" to "8071",
    "optycy" to "8042 8043",
    "sprzęt medyczny" to "5047 5975 5976",
    // Personal
    "sklepy odzieżowe" to "5137 5611 5621 5631 5651 5655 5681 5691 5698 5699",
    "sklepy obuwnicze" to "5139 5661",
    "sklepy z rzeczami dla dzieci" to "5641",
    "krawcy" to "5697",
    "perfumerie i kosmetyki" to "5977",
    "fryzjerzy i salony kosmetyczne" to "7230",
    "masaże i spa" to "7297 7298",
    "jubilerzy i zegarmistrzowie" to "5094 5944",
    "torby i walizki" to "5948",
    "kwiaciarnie" to "5992",
    "sklepy z upominkami" to "5947",
    // Free time
    "księgarnie" to "5192 5942",
    "kioski" to "5994",
    "sklepy sportowe" to "5941",
    "sklepy rowerowe" to "5940",
    "sklepy z zabawkami i grami" to "5945",
    "sklepy papiernicze" to "5111 5943",
    "sklepy dla plastyków i pasmanterie" to "5131 5949 5970",
    "sklepy muzyczne" to "5733 5735",
    "sklepy fotograficzne i fotografowie" to "5946 7221 7395",
    "siłownie i kluby sportowe" to "7941 7997",
    "kina" to "7832",
    "teatry i koncerty" to "7922 7929",
    "kręgle i bilard" to "7932 7933",
    "muzea i atrakcje turystyczne" to "7991",
    "parki rozrywki i zoo" to "7996 7998",
    "loterie i zakłady" to "7800 7801 7802 7995",
    "telewizja i serwisy streamingowe" to "4899 5815 5968",
    "gry komputerowe" to "5816 7993 7994",
    "aplikacje i programy" to "5817 5818 7372",
    // Travel
    "hotele i noclegi" to "3501-3999 7011",
    "kempingi i obozy" to "7032 7033",
    "biura podróży" to "4722 4723",
    "linie lotnicze" to "3000-3350 4511",
    "lotniska" to "4582",
    "promy i rejsy" to "4411",
    // Other shops
    "sklepy zoologiczne" to "5995",
    "weterynarze" to "0742",
    "sklepy z elektroniką" to "5732",
    "sklepy komputerowe" to "5045 5734",
    "sklepy z telefonami" to "4812",
    "domy towarowe" to "5300 5310 5311 5331 5399",
    "sklepy z używanymi rzeczami" to "5931 5932",
    "sklepy z tytoniem" to "5993",
    // Other services
    "żłobki i przedszkola" to "8351",
    "szkoły i kursy" to "8211 8220 8241 8244 8249 8299",
    "prawnicy i notariusze" to "8111",
    "organizacje dobroczynne" to "8398 8661",
    "poczta i kurierzy" to "4215 9402",
    "urzędy, podatki i mandaty" to "9211 9222 9223 9311 9399",
    "bankomaty i wypłaty gotówki" to "6010 6011",
    "usługi finansowe" to "4829 6012 6050 6051 6211 6540",
)

/** All that a Category can be for. */
val KINDS_OF_SHOPS: List<String> = CODES.keys.toList()

private val kindsByCode: List<Pair<IntRange, String>> = CODES.flatMap { (kind, codes) ->
    codes.split(' ').map { it.substringBefore('-').toInt()..it.substringAfter('-').toInt() to kind }
}

/** What the [code] of a card payment says about the shop, or null if that is nothing. */
fun kindOfShop(code: String?): String? {
    val number = code?.toIntOrNull() ?: return null
    return kindsByCode.find { (codes) -> number in codes }?.second
}
