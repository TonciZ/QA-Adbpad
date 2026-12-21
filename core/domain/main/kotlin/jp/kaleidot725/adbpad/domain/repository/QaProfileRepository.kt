package jp.kaleidot725.adbpad.domain.repository

import jp.kaleidot725.adbpad.domain.model.command.QaProfile

interface QaProfileRepository {
    suspend fun load(identity: String): QaProfile

    suspend fun save(
        identity: String,
        profile: QaProfile,
    )
}
