package com.televault.aakif.backup

import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Generates and normalizes compact 12-word recovery phrases and derives
 * 256-bit AES master vault keys via native PBKDF2WithHmacSHA256 (zero external bloat).
 */
object RecoveryPhraseManager {
    private val WORDLIST = arrayOf(
        "amber", "anchor", "apple", "arch", "arrow", "aspen", "atlas", "aurora",
        "badge", "bamboo", "basin", "beacon", "berry", "birch", "blade", "bloom",
        "breeze", "bridge", "brook", "canyon", "cargo", "cedar", "chalk", "charm",
        "citrus", "cliff", "cloud", "clover", "cobalt", "comet", "coral", "crane",
        "crest", "crisp", "crown", "crystal", "delta", "drift", "dune", "eagle",
        "echo", "ember", "falcon", "fable", "fern", "fjord", "flame", "flora",
        "forest", "forge", "frost", "garden", "garnet", "glade", "glide", "globe",
        "granite", "grove", "harbor", "haven", "hazel", "helix", "horizon", "indigo",
        "island", "ivory", "jasper", "jungle", "kayak", "keel", "kernel", "lagoon",
        "lantern", "laurel", "ledge", "lemon", "lilac", "linden", "lotus", "lunar",
        "magnet", "maple", "marble", "meadow", "melon", "mesa", "mint", "mirror",
        "mist", "monarch", "moss", "nectar", "nimbus", "north", "nutmeg", "oasis",
        "ocean", "olive", "onyx", "opal", "orbit", "orchid", "origin", "otter",
        "paddle", "palace", "palm", "panda", "paper", "pearl", "pebble", "petal",
        "phoenix", "pillar", "pine", "planet", "plaza", "plume", "polar", "pond",
        "portal", "prism", "pulse", "quartz", "quill", "radar", "radius", "rapids",
        "raven", "reef", "ridge", "ripple", "river", "robin", "rocket", "saffron",
        "sage", "sailor", "salmon", "sand", "sapphire", "scale", "scout", "sector",
        "shadow", "shield", "shore", "signal", "silver", "slate", "slope", "solar",
        "sonar", "spark", "spire", "spring", "spruce", "star", "steam", "stone",
        "storm", "stream", "stride", "summit", "sunset", "surge", "swift", "symbol",
        "temple", "thistle", "thrush", "thunder", "timber", "token", "topaz", "tower",
        "trail", "trench", "tropic", "tulip", "tundra", "tunnel", "umber", "unity",
        "valley", "vault", "velvet", "venture", "verge", "vessel", "violet", "vista",
        "voyage", "walnut", "wave", "willow", "window", "winter", "wren", "zenith",
        "zephyr", "acorn", "alder", "alpine", "apron", "arbor", "ashen", "azure",
        "balsa", "barge", "bison", "bluff", "boulder", "bravo", "briar", "bronze",
        "buoy", "cabin", "cable", "camel", "canvas", "carbon", "castle", "cavern",
        "chime", "chord", "cipher", "citron", "clamp", "clasp", "cloak", "cobra",
        "compass", "condor", "copper", "corgi", "cortex", "cotton", "cougar", "crater",
        "creek", "cruise", "cyclone", "dagger", "daisy", "dawn", "desert", "diamond",
        "dusk", "emberly", "emerald", "enclave", "epoch", "equator", "feather", "fiddle"
    )

    private const val PBKDF2_ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256

    fun generate12WordPhrase(): String {
        val rng = SecureRandom()
        return (0 until 12).joinToString(" ") {
            WORDLIST[rng.nextInt(WORDLIST.size)]
        }
    }

    fun normalize(secret: String): String =
        secret.trim().lowercase().replace(Regex("\\s+"), " ")

    fun isValidSecret(secret: String): Boolean {
        val cleaned = secret.trim()
        val words = cleaned.split(Regex("\\s+")).filter { it.isNotBlank() }
        return cleaned.length >= 6 || words.size >= 12
    }

    fun deriveMasterKeyBytes(secret: String, salt: ByteArray): ByteArray {
        val chars = normalize(secret).toCharArray()
        return try {
            val spec = PBEKeySpec(chars, salt, PBKDF2_ITERATIONS, KEY_LENGTH_BITS)
            SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
                .generateSecret(spec)
                .encoded
        } finally {
            chars.fill('\u0000')
        }
    }
}
