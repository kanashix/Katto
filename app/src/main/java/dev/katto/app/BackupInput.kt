package dev.katto.app

import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.charset.CodingErrorAction
import java.nio.charset.CharacterCodingException

/** Bounded input and strict UTF-8 avoid silently changing corrupted backup bytes. */
fun readBackupInput(input:InputStream,limit:Int=FinanceStore.MAX_BACKUP_BYTES):String {
    require(limit>0)
    val output=java.io.ByteArrayOutputStream()
    val buffer=ByteArray(8192)
    while(true){val count=input.read(buffer);if(count<0)break;if(count==0)continue
        require(output.size().toLong()+count<=limit){"Backup maior que 10 MB. Selecione outro arquivo."}
        output.write(buffer,0,count)
    }
    try { return Charsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
        .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(output.toByteArray())).toString()
    } catch(error:CharacterCodingException){throw IllegalArgumentException("O backup não contém texto UTF-8 válido. Escolha um arquivo íntegro.",error)}
}
