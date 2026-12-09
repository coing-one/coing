package one.coing.app.agent.interaction

import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * 会话内交互卡片的应答注册表（同进程单例：Runtime 服务与 UI 在同一进程）。
 * 执行器调用 [register] 后阻塞等待；UI 卡片按钮调用 [respond] 唤醒。
 * 等待带超时与取消轮询，运行被取消或超时即返回 null（未答复），不留悬空等待。
 */
internal object UserInteractionRegistry {

    class Pending {
        val latch = CountDownLatch(1)

        @Volatile
        var answer: String? = null
    }

    private val pending = ConcurrentHashMap<String, Pending>()

    fun register(requestId: String): Pending {
        val entry = Pending()
        pending[requestId] = entry
        return entry
    }

    /** UI 侧应答：返回 false 表示该请求已不在等待（超时/已答/已取消）。 */
    fun respond(requestId: String, answer: String): Boolean {
        val entry = pending[requestId] ?: return false
        if (entry.latch.count == 0L) return false
        entry.answer = answer
        entry.latch.countDown()
        return true
    }

    fun isPending(requestId: String): Boolean = pending[requestId]?.latch?.count == 1L

    /**
     * 阻塞等待答复；每 200ms 检查一次取消标记，取消或超时返回 null。
     * 无论结果如何，返回前都注销本次注册。
     */
    fun awaitAnswer(
        requestId: String,
        entry: Pending,
        timeoutMs: Long,
        isCancelled: () -> Boolean,
    ): String? {
        val deadline = System.currentTimeMillis() + timeoutMs
        try {
            while (true) {
                if (entry.latch.await(200, TimeUnit.MILLISECONDS)) {
                    return entry.answer
                }
                if (isCancelled()) return null
                if (System.currentTimeMillis() >= deadline) return null
            }
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return null
        } finally {
            pending.remove(requestId, entry)
        }
    }

    fun unregister(requestId: String) {
        pending.remove(requestId)
    }
}
