package one.coing.app.agent.device

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build

internal object LocalNetworkPermission {
    enum class AccessState {
        NOT_REQUIRED,
        GRANTED,
        DENIED,
    }

    fun accessState(context: Context): AccessState {
        if (Build.VERSION.SDK_INT < 37) return AccessState.NOT_REQUIRED
        return if (context.checkSelfPermission(Manifest.permission.ACCESS_LOCAL_NETWORK) == PackageManager.PERMISSION_GRANTED) {
            AccessState.GRANTED
        } else {
            AccessState.DENIED
        }
    }

    /** 这个状态会不会让局域网连接直接失败。 */
    fun blocksConnection(state: AccessState): Boolean = state == AccessState.DENIED

    /** 这次连接的目标是不是本地网络地址。 */
    fun isLanAddress(host: String): Boolean {
        val literal = host.trim().removePrefix("[").removeSuffix("]")
        val parts = literal.split('.')
        if (parts.size != 4) return false
        val octets = parts.map { it.toIntOrNull() ?: return false }
        if (octets.any { it !in 0..255 }) return false
        val (a, b) = octets
        return when {
            a == 10 -> true
            a == 172 && b in 16..31 -> true
            a == 192 && b == 168 -> true
            a == 169 && b == 254 -> true
            else -> false
        }
    }
}
