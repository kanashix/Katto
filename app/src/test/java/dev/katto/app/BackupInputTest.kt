package dev.katto.app

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
class BackupInputTest {
    @Test fun readsValidUnicodeAtLimit(){val text="{\"nome\":\"Saúde\"}";val bytes=text.toByteArray();assertEquals(text,readBackupInput(ByteArrayInputStream(bytes),bytes.size))}
    @Test fun rejectsMalformedUtf8(){assertThrows(IllegalArgumentException::class.java){readBackupInput(ByteArrayInputStream(byteArrayOf(0xc3.toByte(),0x28)))}}
    @Test fun rejectsOversizedInput() {
        val problem = assertThrows(BackupProblem::class.java) {
            readBackupInput(ByteArrayInputStream(byteArrayOf(1, 2, 3)), 2)
        }
        assertEquals(R.string.backup_read_too_large, backupErrorMessage(problem, R.string.backup_read_failed))
    }

    @Test fun storageErrorsUseTheMessageForTheOperation() {
        val error = java.io.IOException("/private/example.json: Permission denied")
        for (message in listOf(R.string.backup_read_failed, R.string.backup_export_failed, R.string.backup_restore_failed)) {
            assertEquals(message, backupErrorMessage(error, message))
        }
    }
}
