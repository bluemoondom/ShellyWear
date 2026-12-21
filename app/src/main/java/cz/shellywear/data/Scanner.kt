package cz.shellywear.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.Inet4Address
import java.util.concurrent.atomic.AtomicInteger

/**
 * Projde všechny adresy v domácí síti (max. 254) a na každé zkusí /shelly.
 * Trvá zhruba 5–15 sekund.
 */
class Scanner(private val api: ShellyApi) {

    suspend fun scan(
        local: Inet4Address,
        prefixLength: Int,
        onProgress: (Float) -> Unit,
    ): List<ShellyApi.Probe> = coroutineScope {
        val own = local.address.fold(0L) { acc, b -> (acc shl 8) or (b.toLong() and 0xff) }
        // Větší sítě než /24 omezíme na vlastní /24, aby hledání netrvalo věčnost.
        val prefix = prefixLength.coerceIn(24, 30)
        val mask = (0xffffffffL shl (32 - prefix)) and 0xffffffffL
        val network = own and mask
        val broadcast = network or (mask.inv() and 0xffffffffL)
        val hosts = ((network + 1) until broadcast).filter { it != own }.map { toIp(it) }

        val limit = Semaphore(PARALLEL)
        val done = AtomicInteger(0)
        hosts.map { host ->
            async(Dispatchers.IO) {
                limit.withPermit {
                    val probe = api.probe(host, quick = true)
                    onProgress(done.incrementAndGet().toFloat() / hosts.size)
                    probe
                }
            }
        }.awaitAll().filterNotNull()
    }

    private fun toIp(v: Long) =
        "${(v shr 24) and 0xff}.${(v shr 16) and 0xff}.${(v shr 8) and 0xff}.${v and 0xff}"

    private companion object {
        const val PARALLEL = 32
    }
}
