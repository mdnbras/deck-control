package br.com.mdnbras.deckcontrol

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.StandardCopyOption

class ProfileStore(
    private val base: Path = Path.of(System.getProperty("user.home"), ".deck-control")
) {
    private val file get() = base.resolve("profile.json")
    private val json = Json { prettyPrint = true; ignoreUnknownKeys = true }

    fun load(): DeckProfile = runCatching {
        json.decodeFromString<DeckProfile>(Files.readString(file))
    }.getOrElse { DeckProfile() }

    fun save(profile: DeckProfile) {
        Files.createDirectories(base)
        val temp = base.resolve("profile.json.tmp")
        Files.writeString(temp, json.encodeToString(profile))
        try {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        } catch (_: java.nio.file.AtomicMoveNotSupportedException) {
            Files.move(temp, file, StandardCopyOption.REPLACE_EXISTING)
        }
    }
}
