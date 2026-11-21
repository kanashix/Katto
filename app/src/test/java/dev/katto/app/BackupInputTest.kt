package dev.katto.app

import org.junit.Assert.*
import org.junit.Test
import java.io.ByteArrayInputStream
class BackupInputTest {
    @Test fun readsValidUnicodeAtLimit(){val text="{\"nome\":\"Saúde\"}";val bytes=text.toByteArray();assertEquals(text,readBackupInput(ByteArrayInputStream(bytes),bytes.size))}
    @Test fun rejectsMalformedUtf8(){assertThrows(IllegalArgumentException::class.java){readBackupInput(ByteArrayInputStream(byteArrayOf(0xc3.toByte(),0x28)))}}
    @Test fun rejectsOversizedInput(){assertThrows(IllegalArgumentException::class.java){readBackupInput(ByteArrayInputStream(byteArrayOf(1,2,3)),2)}}
}
