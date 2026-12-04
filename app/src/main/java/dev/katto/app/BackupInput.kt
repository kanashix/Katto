package dev.katto.app

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.CharacterCodingException

internal class BackupProblem(val messageId: Int, cause: Throwable? = null) : IllegalArgumentException(cause)

internal fun backupErrorMessage(error: Exception, fallback: Int): Int =
    (error as? BackupProblem)?.messageId ?: fallback

/** Bounded input and strict UTF-8 avoid silently changing corrupted backup bytes. */
fun readBackupInput(input:InputStream,limit:Int=FinanceStore.MAX_BACKUP_BYTES):String {
    require(limit>0)
    val output=java.io.ByteArrayOutputStream()
    val buffer=ByteArray(8192)
    while(true){val count=input.read(buffer);if(count<0)break;if(count==0)continue
        if (output.size().toLong() + count > limit) throw BackupProblem(R.string.backup_read_too_large)
        output.write(buffer,0,count)
    }
    try { return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(output.toByteArray())).toString()
    } catch (error: CharacterCodingException) {
        throw BackupProblem(R.string.backup_invalid_file, error)
    }
}
