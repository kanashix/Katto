package dev.katto.app

import android.content.Context
import android.annotation.SuppressLint
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
import org.json.JSONObject
import java.security.KeyStore
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/** Per-installation bearer credentials are encrypted with an unexportable key. */
// Credential changes must be durable before the corresponding operation returns;
// all normal writes run on Dispatchers.IO rather than fire-and-forget apply().
@SuppressLint("ApplySharedPref")
class EncryptedDeviceSessions(context: Context) : DeviceSessionStore {
    private val prefs = context.applicationContext.getSharedPreferences("open-finance-authorization",Context.MODE_PRIVATE)
    private fun key(): SecretKey {
        val store = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (store.getKey(ALIAS,null) as? SecretKey)?.let { return it }
        return KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES,"AndroidKeyStore").apply {
            init(KeyGenParameterSpec.Builder(ALIAS,KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM).setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE).setKeySize(256).build())
        }.generateKey()
    }
    private fun encrypt(value: JSONObject): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE,key()) }
        val encrypted = cipher.doFinal(value.toString().toByteArray(Charsets.UTF_8))
        return JSONObject().put("iv",Base64.encodeToString(cipher.iv,Base64.NO_WRAP)).put("data",Base64.encodeToString(encrypted,Base64.NO_WRAP)).toString()
    }
    private fun decrypt(name: String): JSONObject? {
        val value = prefs.getString(name,null) ?: return null
        return try {
            require(value.length <= 16_384)
            val envelope = JSONObject(value)
            val iv = Base64.decode(envelope.getString("iv"),Base64.NO_WRAP).also { require(it.size == 12) }
            val data = Base64.decode(envelope.getString("data"),Base64.NO_WRAP)
            val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.DECRYPT_MODE,key(),GCMParameterSpec(128,iv)) }
            JSONObject(String(cipher.doFinal(data),Charsets.UTF_8))
        } catch (_: Exception) { prefs.edit().remove(name).commit(); null }
    }
    @Synchronized override fun read(): DeviceSession? = try { decrypt("session")?.let(BankJson::session) } catch (_: Exception) { clearGrant();null }
    @Synchronized override fun save(session: DeviceSession) {
        val body = JSONObject().put("accessToken",session.accessToken).put("deviceId",session.deviceId).put("expiresAt",session.expiresAt)
        BankJson.session(body)
        check(prefs.edit().putString("session",encrypt(body)).remove("login").remove("pending").commit()) { "Não foi possível autorizar este aparelho." }
    }
    @Synchronized override fun clearGrant() { check(prefs.edit().remove("session").remove("pending").commit()) { "Não foi possível remover a autorização local." } }
    @Synchronized override fun pending(): PendingConnection? = try {
        decrypt("pending")?.let { PendingConnection(BankJson.id(BankJson.text(it,"id")),BankJson.timestamp(BankJson.text(it,"expiresAt",80))) }
    } catch (_: Exception) { savePending(null);null }
    @Synchronized override fun savePending(pending: PendingConnection?) {
        val editor = prefs.edit()
        if(pending == null) editor.remove("pending") else editor.putString("pending",encrypt(JSONObject().put("id",pending.id).put("expiresAt",pending.expiresAt)))
        check(editor.commit()) { "Não foi possível preparar a conexão temporária." }
    }
    @Synchronized override fun pendingLogin(): PendingLogin? = try {
        decrypt("login")?.let { PendingLogin(BankJson.id(BankJson.text(it,"id")),NativeLogin.opaque(BankJson.text(it,"state",43)),NativeLogin.opaque(BankJson.text(it,"verifier",43)),BankJson.timestamp(BankJson.text(it,"expiresAt",80))) }
    } catch (_: Exception) { savePendingLogin(null);null }
    @Synchronized override fun savePendingLogin(pending: PendingLogin?) {
        val editor = prefs.edit()
        if(pending == null) editor.remove("login") else editor.putString("login",encrypt(JSONObject().put("id",pending.id).put("state",pending.state).put("verifier",pending.verifier).put("expiresAt",pending.expiresAt)))
        check(editor.commit()) { "Não foi possível preparar o login neste aparelho." }
    }
    companion object { private const val ALIAS = "katto-open-finance-device-v1" }
}
