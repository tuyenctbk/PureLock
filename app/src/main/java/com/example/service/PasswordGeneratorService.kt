package com.example.service

import java.security.SecureRandom
import kotlin.math.ln

enum class GeneratorMode {
    PASSWORD,
    PASSPHRASE,
    PIN
}

data class PasswordGeneratorConfig(
    val length: Int = 16,
    val includeUppercase: Boolean = true,
    val includeLowercase: Boolean = true,
    val includeNumbers: Boolean = true,
    val includeSymbols: Boolean = true,
    val excludeAmbiguous: Boolean = false
)

data class PassphraseConfig(
    val wordCount: Int = 5,
    val separator: String = "-",
    val capitalizeWords: Boolean = true,
    val appendNumber: Boolean = true
)

data class PinGeneratorConfig(
    val length: Int = 6,
    val avoidSimplePatterns: Boolean = true
)

data class GeneratedSecretEntry(
    val value: String,
    val mode: GeneratorMode,
    val entropyBits: Double,
    val timestampMillis: Long = System.currentTimeMillis()
)

enum class PasswordStrength {
    WEAK,
    MEDIUM,
    STRONG,
    VERY_STRONG
}

/**
 * In-memory, ephemeral session history for generated secrets.
 * Never written to disk, Room, DataStore, or backups; automatically cleared on process exit.
 */
class GeneratorHistoryBuffer(private val maxSize: Int = DEFAULT_MAX_SIZE) {
    private val entries = ArrayDeque<GeneratedSecretEntry>()

    @Synchronized
    fun record(entry: GeneratedSecretEntry) {
        if (entry.value.isBlank()) return
        entries.removeAll { it.value == entry.value }
        entries.addFirst(entry)
        while (entries.size > maxSize) {
            entries.removeLast()
        }
    }

    @Synchronized
    fun snapshot(): List<GeneratedSecretEntry> = entries.toList()

    @Synchronized
    fun clear() {
        entries.clear()
    }

    companion object {
        const val DEFAULT_MAX_SIZE = 10
    }
}

class PasswordGeneratorService {

    private val random: SecureRandom get() = sharedRandom

    companion object {
        private val sharedRandom = SecureRandom()

        /** Shared ephemeral session history (memory-only, never persisted). */
        val sessionHistory = GeneratorHistoryBuffer(GeneratorHistoryBuffer.DEFAULT_MAX_SIZE)

        const val UPPER = "ABCDEFGHIJKLMNOPQRSTUVWXYZ"
        const val LOWER = "abcdefghijklmnopqrstuvwxyz"
        const val DIGITS = "0123456789"
        const val SYMBOLS = "!@#$%^&*()_+-=[]{}|;:,.<>?"

        // Ambiguous characters: 0, O, o, 1, l, I, |
        const val UPPER_NO_AMBIGUOUS = "ABCDEFGHJKLMNPQRSTUVWXYZ"
        const val LOWER_NO_AMBIGUOUS = "abcdefghijkmnpqrstuvwxyz"
        const val DIGITS_NO_AMBIGUOUS = "23456789"
        const val SYMBOLS_NO_AMBIGUOUS = "!@#$%^&*()_+-=[]{};:,.<>?"

        /**
         * Curated 608-word (~9.25 bits/word) offline Diceware-style word list.
         * Distinct, lowercase, easy to spell and type across languages.
         */
        val DICEWARE_WORDLIST: List<String> = listOf(
            "acorn", "active", "adapt", "adobe", "aerial", "agate", "agile", "ahead",
            "alarm", "album", "alder", "alert", "alive", "alloy", "almond", "alpine",
            "amber", "anchor", "angel", "angle", "ankle", "anthem", "anvil", "apex",
            "apple", "apron", "arbor", "arcade", "arch", "arctic", "arena", "argon",
            "armor", "aroma", "arrow", "aspen", "asset", "atlas", "atom", "attic",
            "audio", "autumn", "badge", "bagel", "baker", "bamboo", "banjo", "banner",
            "barge", "basil", "basin", "basket", "beacon", "beaver", "belfry", "bench",
            "berry", "birch", "bison", "blade", "blanc", "blaze", "blend", "bliss",
            "bloom", "board", "boulder", "bounce", "branch", "brass", "brave", "breeze",
            "brick", "bridge", "bright", "bronze", "brook", "brush", "bubble", "bucket",
            "buffer", "bugle", "bundle", "burrow", "butter", "cabin", "cable", "cactus",
            "caddy", "camel", "camera", "campus", "canal", "canary", "candle", "candy",
            "canyon", "canvas", "carbon", "cargo", "carpet", "carrot", "castle", "cedar",
            "cellar", "center", "chalk", "chance", "charm", "chart", "cheese", "cherry",
            "chime", "chord", "chrome", "cider", "cinder", "cinema", "circle", "citron",
            "civic", "clamp", "classic", "clean", "clear", "cliff", "climb", "clinic",
            "clock", "cloud", "clover", "cobalt", "cocoa", "coffee", "collar", "comet",
            "comic", "common", "compass", "condor", "copper", "coral", "corner", "cosmic",
            "cotton", "cougar", "cradle", "craft", "crane", "crater", "creek", "crest",
            "crisp", "crown", "crystal", "cubic", "current", "curve", "custom", "cycle",
            "dagger", "dairy", "daisy", "dancer", "dawn", "decade", "delta", "denim",
            "depot", "desert", "detail", "dialog", "diesel", "digit", "diner", "diving",
            "dollar", "domain", "donkey", "draft", "dragon", "dream", "drift", "drum",
            "dusk", "eagle", "earth", "easel", "echo", "eclipse", "editor", "effort",
            "elbow", "elder", "ember", "emerald", "energy", "engine", "epoch", "equal",
            "equity", "ermine", "escape", "estate", "event", "exotic", "expert", "fabric",
            "facet", "falcon", "family", "fathom", "feather", "fender", "ferry", "festive",
            "fiber", "field", "figure", "filter", "finch", "fjord", "flame", "flash",
            "flavor", "fleet", "flight", "flint", "floral", "flower", "flute", "focus",
            "forest", "fossil", "fountain", "frame", "fresh", "frost", "frozen", "fruit",
            "galaxy", "garden", "garnet", "garlic", "gateway", "gazelle", "genius", "gentle",
            "geyser", "giant", "ginger", "glacier", "glass", "glider", "globe", "gloss",
            "golden", "gopher", "gorge", "grain", "granite", "grape", "graph", "gravel",
            "green", "griffin", "groove", "grove", "guard", "guide", "guitar", "gully",
            "hammer", "harbor", "harvest", "haven", "hazard", "hazel", "health", "hearth",
            "helium", "helmet", "heron", "hidden", "hiker", "hilltop", "hollow", "honey",
            "hopper", "horizon", "hornet", "hostel", "humble", "hunter", "hyena", "iceberg",
            "icicle", "iguana", "image", "impact", "import", "index", "indigo", "infix",
            "inkwell", "inlet", "input", "insect", "island", "ivory", "jacket", "jaguar",
            "jasper", "jester", "jigsaw", "jolly", "journal", "judge", "juggle", "jungle",
            "juniper", "kayak", "keeper", "kettle", "keypad", "kidney", "kindle", "kingdom",
            "kiosk", "kitchen", "kitten", "knight", "koala", "label", "ladder", "lagoon",
            "lamp", "lantern", "larch", "laser", "lasso", "latch", "laurel", "layout",
            "leader", "ledger", "legacy", "legend", "lemon", "length", "leopard", "lesson",
            "letter", "lever", "lichen", "lilac", "linden", "linen", "lion", "liquid",
            "lizard", "lobster", "locker", "locket", "lodge", "logic", "lotus", "lumber",
            "lunar", "luxury", "lynx", "lyric", "magnet", "magpie", "mahogany", "mailbox",
            "mallet", "mammal", "mango", "mansion", "mantle", "maple", "marble", "margin",
            "marina", "market", "marmot", "marshmallow", "martin", "mason", "matrix", "meadow",
            "medal", "melody", "melon", "memory", "mentor", "mercury", "merit", "mesa",
            "metal", "meteor", "method", "metric", "mighty", "miller", "mineral", "mint",
            "mirror", "mitten", "mobile", "modern", "module", "moment", "monarch", "monkey",
            "monument", "moonlit", "mortar", "mosaic", "mossy", "motion", "motor", "mountain",
            "muffin", "mulberry", "museum", "music", "mustard", "myrtle", "napkin", "narwhal",
            "nature", "nebula", "nectar", "needle", "nested", "network", "nickel", "nimbus",
            "noble", "noodle", "nordic", "normal", "north", "notch", "novel", "nugget",
            "nutmeg", "oasis", "oblong", "ocean", "ocelot", "octave", "offer", "office",
            "olive", "omega", "onion", "onward", "opal", "opera", "optic", "orange",
            "orbit", "orchid", "origin", "oriole", "osprey", "ostrich", "otter", "outlet",
            "output", "oval", "oxygen", "oyster", "paddle", "palace", "pallet", "panther",
            "papaya", "paper", "parade", "parcel", "parent", "parka", "parrot", "pastel",
            "path", "patio", "pavement", "pebble", "pelican", "pencil", "pepper", "permit",
            "petal", "pewter", "phantom", "phoenix", "piano", "picnic", "pigeon", "pillar",
            "pillow", "pilot", "pine", "pirate", "pivot", "planet", "plasma", "plaza",
            "plover", "pocket", "poetry", "polar", "polish", "pollen", "ponder", "poplar",
            "portal", "poster", "potato", "potion", "powder", "prairie", "prefix", "prism",
            "profit", "prong", "proton", "puffin", "pulse", "pumpkin", "purple", "puzzle",
            "pyramid", "python", "quail", "quartz", "quasar", "quest", "quilt", "quiver",
            "rabbit", "radar", "radius", "raft", "rafter", "raisin", "ramble", "ranch",
            "random", "ranger", "rapid", "raptor", "raven", "razor", "reason", "record",
            "redwood", "reef", "reflex", "region", "relic", "remedy", "remote", "rescue",
            "resort", "rhythm", "ribbon", "ridge", "ripple", "river", "robin", "rocket",
            "rooster", "rosemary", "rubber", "ruby", "rudder", "runner", "russet", "rustic",
            "saddle", "safari", "saffron", "sailor", "salmon", "salon", "sample", "sandal",
            "saturn", "saucer", "savanna", "scarf", "scenic", "scepter", "school", "scooter",
            "scribe", "scroll", "season", "sector", "seed", "senator", "sensor", "sequoia"
        )

        private val defaultService = PasswordGeneratorService()

        fun generateSecurePassword(
            length: Int = 16,
            includeUppercase: Boolean = true,
            includeLowercase: Boolean = true,
            includeDigits: Boolean = true,
            includeSymbols: Boolean = true,
            excludeAmbiguous: Boolean = false
        ): String {
            return defaultService.generatePassword(
                PasswordGeneratorConfig(
                    length = length,
                    includeUppercase = includeUppercase,
                    includeLowercase = includeLowercase,
                    includeNumbers = includeDigits,
                    includeSymbols = includeSymbols,
                    excludeAmbiguous = excludeAmbiguous
                )
            )
        }
    }

    fun generatePassword(config: PasswordGeneratorConfig): String {
        val upperPool = if (config.excludeAmbiguous) UPPER_NO_AMBIGUOUS else UPPER
        val lowerPool = if (config.excludeAmbiguous) LOWER_NO_AMBIGUOUS else LOWER
        val digitsPool = if (config.excludeAmbiguous) DIGITS_NO_AMBIGUOUS else DIGITS
        val symbolsPool = if (config.excludeAmbiguous) SYMBOLS_NO_AMBIGUOUS else SYMBOLS

        val charPool = StringBuilder()
        val guaranteedChars = mutableListOf<Char>()

        if (config.includeUppercase) {
            charPool.append(upperPool)
            guaranteedChars.add(upperPool[random.nextInt(upperPool.length)])
        }
        if (config.includeLowercase) {
            charPool.append(lowerPool)
            guaranteedChars.add(lowerPool[random.nextInt(lowerPool.length)])
        }
        if (config.includeNumbers) {
            charPool.append(digitsPool)
            guaranteedChars.add(digitsPool[random.nextInt(digitsPool.length)])
        }
        if (config.includeSymbols) {
            charPool.append(symbolsPool)
            guaranteedChars.add(symbolsPool[random.nextInt(symbolsPool.length)])
        }

        if (charPool.isEmpty()) {
            charPool.append(lowerPool)
        }

        val targetLength = config.length.coerceAtLeast(1)
        val passwordChars = mutableListOf<Char>()
        guaranteedChars.shuffle(random)
        passwordChars.addAll(guaranteedChars.take(targetLength))

        val remainingLength = (targetLength - passwordChars.size).coerceAtLeast(0)
        val poolStr = charPool.toString()
        for (i in 0 until remainingLength) {
            passwordChars.add(poolStr[random.nextInt(poolStr.length)])
        }

        passwordChars.shuffle(random)
        return passwordChars.joinToString("")
    }

    fun generatePassphrase(config: PassphraseConfig): String {
        val count = config.wordCount.coerceIn(3, 8)
        val words = ArrayList<String>(count)
        for (i in 0 until count) {
            var word = DICEWARE_WORDLIST[random.nextInt(DICEWARE_WORDLIST.size)]
            if (config.capitalizeWords) {
                word = word.replaceFirstChar { it.uppercaseChar() }
            }
            words.add(word)
        }
        val base = words.joinToString(config.separator)
        return if (config.appendNumber) {
            val number = 10 + random.nextInt(90) // 2-digit salt 10..99
            "$base${config.separator}$number"
        } else {
            base
        }
    }

    fun calculatePassphraseEntropyBits(config: PassphraseConfig): Double {
        val count = config.wordCount.coerceIn(3, 8)
        val wordBits = count * (ln(DICEWARE_WORDLIST.size.toDouble()) / ln(2.0))
        val numberBits = if (config.appendNumber) (ln(90.0) / ln(2.0)) else 0.0
        return wordBits + numberBits
    }

    fun generatePin(digitsCount: Int = 4): String {
        return generateConfiguredPin(PinGeneratorConfig(length = digitsCount, avoidSimplePatterns = false))
    }

    fun generateConfiguredPin(config: PinGeneratorConfig): String {
        val length = config.length.coerceIn(4, 12)
        if (!config.avoidSimplePatterns) {
            return buildString(length) {
                repeat(length) { append(random.nextInt(10)) }
            }
        }
        repeat(40) {
            val candidate = buildString(length) {
                repeat(length) { append(random.nextInt(10)) }
            }
            if (!isSimplePin(candidate)) return candidate
        }
        // Deterministic safe fallback if random attempts fail
        return buildString(length) {
            var last = -1
            for (i in 0 until length) {
                var next = random.nextInt(10)
                while (next == last) next = random.nextInt(10)
                append(next)
                last = next
            }
        }
    }

    fun isSimplePin(pin: String): Boolean {
        if (pin.length < 3) return true
        // All same digits (e.g., 1111, 000000)
        if (pin.all { it == pin[0] }) return true
        // Pure ascending or descending sequence (e.g., 1234, 987654)
        val diffs = pin.zipWithNext { a, b -> (b - a) }
        if (diffs.all { it == 1 } || diffs.all { it == -1 }) return true
        // 3 identical consecutive digits
        for (i in 0..pin.length - 3) {
            if (pin[i] == pin[i + 1] && pin[i + 1] == pin[i + 2]) return true
        }
        return false
    }

    fun calculatePinEntropyBits(config: PinGeneratorConfig): Double {
        val length = config.length.coerceIn(4, 12)
        return length * (ln(10.0) / ln(2.0))
    }

    fun calculateEntropyBits(password: String): Double {
        if (password.isEmpty()) return 0.0
        var poolSize = 0
        if (password.any { it.isUpperCase() }) poolSize += 26
        if (password.any { it.isLowerCase() }) poolSize += 26
        if (password.any { it.isDigit() }) poolSize += 10
        if (password.any { !it.isLetterOrDigit() }) poolSize += 32
        if (poolSize == 0) poolSize = 26

        return password.length * (ln(poolSize.toDouble()) / ln(2.0))
    }

    fun calculateStrength(password: String): PasswordStrength {
        if (password.length < 6) return PasswordStrength.WEAK
        var score = 0
        if (password.length >= 10) score += 2
        if (password.length >= 16) score += 2
        if (password.any { it.isUpperCase() }) score += 1
        if (password.any { it.isLowerCase() }) score += 1
        if (password.any { it.isDigit() }) score += 1
        if (password.any { !it.isLetterOrDigit() }) score += 2

        return when {
            score >= 7 -> PasswordStrength.VERY_STRONG
            score >= 5 -> PasswordStrength.STRONG
            score >= 3 -> PasswordStrength.MEDIUM
            else -> PasswordStrength.WEAK
        }
    }

    fun calculateStrengthForEntropy(entropyBits: Double): PasswordStrength = when {
        entropyBits >= 75.0 -> PasswordStrength.VERY_STRONG
        entropyBits >= 50.0 -> PasswordStrength.STRONG
        entropyBits >= 32.0 -> PasswordStrength.MEDIUM
        else -> PasswordStrength.WEAK
    }
}
