package com.mohar.app.data.parser

import com.mohar.app.data.db.DefaultSeedData
import com.mohar.app.data.db.TransactionType
import java.util.Locale

/**
 * 100% offline Nepali merchant & remark auto-categorizer supporting everyday Romanized Nepali,
 * Devanagari, and Nepal-specific brands/services across SMS, notifications, OCR, and statements.
 */
object NepalAutoCategorizer {

    private data class CategoryRule(
        val categoryId: String,
        val keywords: List<String>
    )

    private val INCOME_RULES = listOf(
        CategoryRule(
            DefaultSeedData.CAT_SALARY_ID,
            listOf(
                "salary", "talab", "tanakha", "tankha", "payroll", "stipend", "allowance",
                "bhatta", "bonus", "freelance", "dividend", "labhansha", "interest", "byaj",
                "kamai", "aamdani", "amdani", "jyala", "majduri", "parishramik", "commission",
                "bima", "pension", "upadan", "sanchaya kosh", "cit", "epf", "ssf", "share", "ipo",
                "तलब", "तनखा", "भत्ता", "बोनस", "ब्याज", "लाभांश", "कमाइ", "आम्दानी", "ज्याला", "पेन्सन"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_CASHBACK_ID,
            listOf(
                "cashback", "cash back", "reward", "refund", "reimbursement", "ferta", "firta",
                "reversal", "reversed", "chhut", "discount", "baksis", "bakshis", "upahar",
                "क्यासब्याक", "फिर्ता", "रिफन्ड", "छुट"
            )
        )
    )

    // Order matters: more specific rules (Rent, Utilities, Fees, Mobile) checked before broader ones
    private val EXPENSE_RULES = listOf(
        CategoryRule(
            DefaultSeedData.CAT_RENT_ID,
            listOf(
                "room rent", "house rent", "flat rent", "kotha bhada", "ghar bhada",
                "gharbhada", "kothabhada", "kotha", "rent", "hostel", "landlord", "gharpatti",
                "gharbeti", "dharauti", "shutter bhada", "sutter bhada", "basa", "deraa", "dera",
                "कोठाभाडा", "घरभाडा", "कोठा", "होस्टेल", "घरबेटी", "धरौटी", "डेरा"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_UTILITIES_ID,
            listOf(
                "nea", "batti", "bijuli", "electricity", "khanepani", "kukl", "water bill",
                "paani bill", "pani bill", "jar", "worldlink", "vianet", "subisu", "classic tech",
                "classictech", "dishhome", "dish home", "cgnet", "nt fiber", "ntfiber", "web surfer",
                "websurfer", "arrow net", "wifi", "wi-fi", "internet", "isp", "cable", "tv bill",
                "fohor", "fohar", "garbage", "safai", "sarsafai", "maintenance", "utilities",
                "marmat", "plumber", "electrician", "mistri", "dhara", "tanker", "solar", "inverter",
                "बत्ती", "बिजुली", "खानेपानी", "इन्टरनेट", "वाइफाइ", "फोहोर", "सफाइ", "मर्मत", "धारा", "ट्याङ्कर"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_MOBILE_ID,
            listOf(
                "ncell", "ntc", "namaste", "smartcell", "sky", "topup", "top-up", "top up",
                "recharge", "balance", "data pack", "datapack", "voice pack", "postpaid", "prepaid",
                "sim", "esim", "landline", "pstn", "telephone", "phone bill",
                "रिचार्ज", "टपअप", "एनसेल", "एनटिसी", "डाटा", "सिम", "फोन", "ब्यालेन्स"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_FEES_ID,
            listOf(
                "service charge", "transfer fee", "bank charge", "txn charge", "transaction charge",
                "annual charge", "sms charge", "maintenance charge", "charges",
                "card fee", "atm fee", "sms alert", "connectips fee", "fonepay fee",
                "renewal", "nabikaran", "navikaran", "fee", "shulka", "sulka", "tds", "tax", "kar",
                "fine", "jarimana", "jaribana", "rajaswa", "revenue", "bluebook", "billbook",
                "license", "licence", "passport", "rahadaani", "nagarikta", "pan", "vat", "chalan",
                "darta", "sifaris", "woda", "ward", "nagarpalika", "mahanagarpalika", "yatayat kar",
                "tms", "meroshare", "demat", "dmat", "c-asba", "casba", "broker", "insurance", "beema",
                "शुल्क", "कर", "जरिवाना", "राजस्व", "नवीकरण", "बिलबुक", "लाइसेन्स", "पासपोर्ट", "नागरिकता", "बीमा", "दर्ता", "वडा"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_TRANSPORT_ID,
            listOf(
                "pathao", "indrive", "yango", "tootle", "sajha", "taxi", "tempo", "safa tempo",
                "micro", "bus", "bhada", "gadi", "gaadi", "jeep", "sumo", "hiace", "scorpio",
                "petrol", "diesel", "fuel", "tel halna", "oil", "mobil", "servicing", "workshop",
                "garage", "puncture", "panchar", "tyre", "tire", "bike", "scooter", "scooty",
                "helmet", "parking", "toll", "ticket", "tikat", "yatra", "yatayat", "flight",
                "buddha air", "yeti air", "shree air", "saurya", "himalaya airlines", "nepal airlines",
                "airport", "ride", "fare", "rickshaw", "riksha", "auto", "tuktuk", "ev", "charging",
                "भाडा", "पठाओ", "ट्याक्सी", "बस", "माइक्रो", "पेट्रोल", "डिजेल", "पार्किङ", "टिकट", "यात्रा", "गाडी", "बाइक", "स्कुटर", "हवाई", "अटो", "रिक्सा", "सर्भिसिङ"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_HEALTH_ID,
            listOf(
                "ausadhi", "aushadhi", "oshadhi", "medicine", "dawai", "pharmacy", "medical",
                "hospital", "aspatal", "clinic", "doctor", "checkup", "lab", "blood test", "xray",
                "x-ray", "ultrasound", "dental", "dant", "daant", "aankha", "eye", "optical",
                "tilganga", "norvic", "mediciti", "grande", "hams", "bir hospital", "teaching",
                "patan hospital", "b&b", "ciwec", "om hospital", "star hospital", "patanjali",
                "ayurved", "gym", "fitness", "yoga", "salon", "saloon", "kapal", "daari", "dari",
                "haircut", "barber", "parlour", "parlor", "spa", "massage", "health", "swasthya",
                "औषधि", "दवाइ", "अस्पताल", "मेडिकल", "डाक्टर", "क्लिनिक", "जिम", "कपाल", "दाह्री", "दाँत", "आँखा", "स्वास्थ्य", "ल्याब"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_GROCERIES_ID,
            listOf(
                "tarkari", "sabji", "saag", "sag", "alu", "aalu", "pyaj", "pyaaj", "golbheda",
                "tamatar", "lasun", "aduwa", "khursani", "dhaniya", "kagati", "kauli", "banda",
                "bhanta", "bodi", "simi", "karela", "lauka", "farsi", "iskus", "mula", "gajar",
                "chamal", "chawal", "mansuli", "basmati", "jeera masino", "daal", "dal", "musuro",
                "masuro", "rahar", "mugi", "chana", "kerau", "bhatmas", "gahu", "kodo", "fapar",
                "makai", "tel", "tori tel", "nun", "noon", "chini", "sakhar", "chaku", "pitho",
                "aata", "atta", "maida", "suji", "besan", "chiura", "baji", "bhuja", "masala",
                "besar", "jeera", "jira", "marich", "chiyapatti", "ghiu", "ghee", "makkhan", "butter",
                "paneer", "panir", "tofu", "chhurpi", "churpi", "achar", "gundruk", "kinema",
                "kirana", "pasal", "dokan", "dukan", "bazar", "bazaar", "haat", "bhatbhateni",
                "bhat-bhateni", "bhat bhateni", "bigmart", "big mart", "salesberry", "kk mart",
                "supermarket", "minimart", "grocery", "groceries", "ration", "rasan", "saman",
                "gharayesi", "falful", "phalphul", "fruit", "kera", "syau", "suntala", "aap",
                "angur", "tarbuja", "mewa", "anar", "nariwal", "vegetable", "anda", "egg", "ful",
                "sabun", "soap", "shampoo", "toothpaste", "colgate", "brush", "toilet", "tissue",
                "harpic", "surf", "detergent", "washing", "gas", "cylinder", "nepal gas", "shree gas",
                "mart", "dudh", "milk", "ddc", "dairy", "sujal", "nd's",
                "तरकारी", "साग", "आलु", "प्याज", "गोलभेडा", "लसुन", "अदुवा", "चामल", "दाल", "तेल", "नुन", "चिनी", "पिठो", "चिउरा", "मसला", "घिउ", "पनिर", "अचार", "गुन्द्रुक", "किराना", "पसल", "बजार", "फलफुल", "केरा", "स्याउ", "सुन्तला", "सामान", "ग्यास", "अण्डा", "साबुन", "दुध", "डेरी"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_FOOD_ID,
            listOf(
                "khaja", "khana", "chiya", "matka chiya", "momo", "mo:mo", "kothey", "jhol momo",
                "chowmein", "chaumin", "thakali", "sekuwa", "samosa", "samusa", "selroti", "sel roti",
                "roti", "paratha", "puri", "tarkari puri", "dalbhat", "dal bhat", "bhat", "masu",
                "kukhura", "khasi", "buff", "sukuti", "choila", "chhoyela", "chhoila", "taas",
                "sadeko", "bhatmas sadeko", "alu chop", "pakoda", "pakauda", "chatamari", "yomari",
                "bara", "wo", "newari", "khaja set", "dhido", "dhindo", "jhol", "lassi", "dahi",
                "juju dhau", "curd", "mithai", "jeri", "jalebi", "swari", "haluwa", "kheer",
                "pustakari", "gundpak", "khoya", "laddu", "barfi", "rasbari", "lalmohan",
                "panipuri", "pani puri", "chatpate", "laphing", "keema", "kima", "noodles", "waiwai",
                "chauchau", "chau chau", "current", "rumpum", "thukpa", "thenthuk", "shaphaley",
                "alu nimki", "dalmoth", "bhujiya", "biskut", "biscuit", "paurot", "pauroti", "bread",
                "donut", "puff", "burger", "pizza", "sandwich", "biryani", "tandoori", "naan",
                "coffee", "kafi", "cafe", "bakery", "cake", "pastry", "ice cream", "kulfi", "juice",
                "food", "lunch", "dinner", "breakfast", "snack", "restaurant", "hotel", "bhojan",
                "bhojanalaya", "bhatti", "canteen", "mess", "foodmandu", "bhoj", "pathao food",
                "himalayan java", "roadhouse", "bota", "bajeko", "dalle", "kfc", "pizza hut",
                "angaan", "angan", "sangam", "tea", "paani", "pani", "cold drink", "coke", "fanta",
                "sprite", "dew", "churot", "supari", "paan",
                "खाजा", "खाना", "चिया", "म:म", "मम", "चाउमिन", "थकाली", "सेकुवा", "समोसा", "सेलरोटी", "रोटी", "मासु", "कुखुरा", "खसी", "सुकुटी", "छोइला", "तास", "दालभात", "ढिँडो", "मिठाई", "जेरी", "लस्सी", "दही", "कफी", "केक", "चाउचाउ", "पाउरोटी", "होटल", "क्यान्टिन", "भोजन", "पानी"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_ENTERTAINMENT_ID,
            listOf(
                "qfx", "fcube", "big movies", "ini cinemas", "midtown", "one cinemas", "ranjana",
                "cinema", "movie", "film", "concert", "live music", "club", "lounge", "pub", "bar",
                "beer", "gorkha beer", "tuborg", "carlsberg", "khukuri rum", "raksi", "rakshi",
                "aaila", "chhyang", "jaand", "jand", "tongba", "wine", "whisky", "vodka", "drinks",
                "party", "bhoj", "outing", "picnic", "ghumgham", "ghumne", "tour", "trek", "hiking",
                "resort", "homestay", "lodge", "chandragiri", "manakamana", "cable car", "boating",
                "paragliding", "bungee", "zipline", "futsal", "badminton", "cricket", "swimming",
                "pool", "snooker", "bowling", "netflix", "spotify", "youtube", "steam", "playstation",
                "pubg", "freefire", "game", "gaming",
                "फिल्म", "सिनेमा", "पार्टी", "घुमघाम", "ट्रेक", "रिसोर्ट", "रक्सी", "बियर", "तोङ्बा", "छ्याङ", "फुटसल", "खेल", "गेम"
            )
        ),
        CategoryRule(
            DefaultSeedData.CAT_SHOPPING_ID,
            listOf(
                "daraz", "sastodeal", "hamrobazar", "jeevee", "gyapu", "kapada", "luga", "jutta",
                "chappal", "sandal", "moja", "socks", "shirt", "tshirt", "t-shirt", "pant", "jeans",
                "jacket", "sweater", "hoodie", "coat", "kurtha", "kurta", "suruwal", "saree", "sari",
                "cholo", "daura", "topi", "dhaka", "muffler", "shawl", "pashmina", "jhola", "bag",
                "purse", "wallet", "belt", "ghadi", "watch", "chasma", "glasses", "chata", "umbrella",
                "bedsheet", "sirak", "dasan", "tanna", "takia", "pillow", "blanket", "kambal",
                "curtain", "parda", "carpet", "bed", "furniture", "chair", "table", "daraj",
                "bhada", "bhadakuda", "utensil", "cooker", "thermos", "bottle", "charger", "cable",
                "earphone", "earbuds", "headphone", "powerbank", "mobile", "phone cover", "tempered",
                "laptop", "mouse", "keyboard", "kitab", "book", "copy", "kapi", "kalam", "pen",
                "pencil", "stationery", "photocopy", "print", "printing", "upahar", "gift", "koselee",
                "koseli", "puja", "pooja", "agarbatti", "dhup", "dhoop", "phool", "mala", "tika",
                "dakshina", "bheti", "pote", "chura", "cosmetic", "cream", "lotion", "sunscreen",
                "perfume", "makeup", "shopping", "mall", "tailor", "silai", "dry clean", "laundry",
                "dhobi", "hardware", "paint", "bulb", "switch", "lock", "tala",
                "कपडा", "लुगा", "जुत्ता", "चप्पल", "झोला", "किताब", "कापी", "कलम", "उपहार", "कोसेली", "पुजा", "दक्षिणा", "सपिङ", "घडी", "चस्मा", "छाता", "सिरक", "कम्बल", "सिलाइ", "चार्जर", "भाँडाकुँडा"
            )
        )
    )

    /**
     * Suggests a default Mohar category ID from merchant/counterparty + remarks/note text.
     * Returns null when no strong Nepal keyword match is found.
     */
    fun suggestCategoryId(
        type: TransactionType,
        counterparty: String,
        remarks: String = ""
    ): String? {
        if (type == TransactionType.TRANSFER) return null
        val haystack = "$counterparty $remarks".trim().lowercase(Locale.ENGLISH)
        if (haystack.length < 2) return null

        val rules = if (type == TransactionType.INCOME) INCOME_RULES else EXPENSE_RULES
        for (rule in rules) {
            for (kw in rule.keywords) {
                if (matchesKeyword(haystack, kw)) {
                    return rule.categoryId
                }
            }
        }
        return null
    }

    private fun matchesKeyword(haystack: String, keyword: String): Boolean {
        // Devanagari or multi-word phrases: direct substring match
        if (keyword.any { it.code > 127 } || keyword.contains(' ') || keyword.contains('-') || keyword.contains(':')) {
            return haystack.contains(keyword)
        }
        // Short ASCII keywords (<= 4 chars like "nea", "dal", "tel", "bed", "bus", "tea", "gas", "bar", "kar", "wo", "ful", "aap", "cit", "epf", "ssf", "ipo", "pan", "vat", "sky", "ev", "ddc", "lab", "eye", "pen"):
        // enforce word boundaries so "hotel" doesn't match "tel" and "embedded" doesn't match "bed"
        if (keyword.length <= 4) {
            var idx = haystack.indexOf(keyword)
            while (idx >= 0) {
                val leftOk = idx == 0 || !haystack[idx - 1].isLetterOrDigit()
                val rightPos = idx + keyword.length
                val rightOk = rightPos == haystack.length || !haystack[rightPos].isLetterOrDigit()
                if (leftOk && rightOk) return true
                idx = haystack.indexOf(keyword, idx + 1)
            }
            return false
        }
        return haystack.contains(keyword)
    }
}
