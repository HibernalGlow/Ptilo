import java.nio.file.Files
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.ptilo.bindings.rust.dispatch
import org.ptilo.bindings.rust.dispatchTelegram
import org.ptilo.bindings.rust.openAndroidDatabase

/** Run in a fresh process against generated Gobley bindings, with an empty database. */
fun main() = runBlocking {
    val root = Files.createTempDirectory("ptilo-telegram-test-")
    check(openAndroidDatabase(root.resolve("test.db").toString()) == null)
    val status = async(start = CoroutineStart.UNDISPATCHED) {
        dispatchTelegram("telegram.auth.status", "{}")
    }
    check(!status.isCompleted) { "Expected the native call to suspend the caller" }
    check(status.await().contains("\"authenticated\":false"))
    val args = """{"chatId":-7,"text":"offline fixture"}"""
    val denied = dispatchTelegram("telegram.messages.send", args)
    check(denied.contains("AUTHENTICATION_REQUIRED"))
    check(!denied.contains("offline fixture"))
    check(dispatch("telegram.messages.send", args).contains("ASYNC_BINDING_REQUIRED"))
    check(!Files.exists(root.resolve("telegram")))
    println("Telegram suspend binding OK")
}
