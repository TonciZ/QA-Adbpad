package jp.kaleidot725.adbpad.data.repository

import jp.kaleidot725.adbpad.data.local.FilePathUtil
import jp.kaleidot725.adbpad.domain.model.command.QaProfile
import jp.kaleidot725.adbpad.domain.repository.QaProfileRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.nio.file.Files
import java.nio.file.StandardCopyOption

class QaProfileRepositoryImpl : QaProfileRepository {
    private fun file(identity: String) = FilePathUtil.getFilePath("qa_${identity.also { require(it.matches(Regex("[a-f0-9]{64}"))) }}.json")

    override suspend fun load(identity: String): QaProfile =
        withContext(Dispatchers.IO) {
            val path = file(identity)
            if (!path.isFile) QaProfile() else Json.decodeFromString(QaProfile.serializer(), path.readText())
        }

    override suspend fun save(
        identity: String,
        profile: QaProfile,
    ) {
        withContext(Dispatchers.IO) {
            FilePathUtil.createDir()
            val path = file(identity).toPath()
            val tmp = Files.createTempFile(path.parent, "qa-", ".tmp")
            try {
                Files.writeString(tmp, Json.encodeToString(QaProfile.serializer(), profile))
                Files.move(tmp, path, StandardCopyOption.REPLACE_EXISTING)
            } finally {
                Files.deleteIfExists(tmp)
            }
        }
    }
}
