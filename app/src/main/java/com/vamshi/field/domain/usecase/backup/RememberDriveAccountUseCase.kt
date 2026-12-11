package com.vamshi.field.domain.usecase.backup

import com.vamshi.field.domain.repository.BackupRepository
import javax.inject.Inject

/** Records the Google account the coach chose for Drive backup and restore. */
class RememberDriveAccountUseCase @Inject constructor(
    private val backupRepository: BackupRepository
) {
    operator fun invoke(accountName: String) = backupRepository.rememberDriveAccount(accountName)
}
