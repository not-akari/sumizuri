@file:OptIn(ExperimentalForeignApi::class, NativeRuntimeApi::class, ExperimentalStdlibApi::class)

package com.sumizuri.app.core.perf

import kotlinx.cinterop.ByteVar
import kotlinx.cinterop.CPointer
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.cinterop.alloc
import kotlinx.cinterop.allocArray
import kotlinx.cinterop.get
import kotlinx.cinterop.memScoped
import kotlinx.cinterop.ptr
import kotlinx.cinterop.reinterpret
import kotlinx.cinterop.sizeOf
import kotlinx.cinterop.toKString
import kotlinx.cinterop.value
import platform.Foundation.NSDate
import platform.Foundation.NSProcessInfo
import platform.Foundation.NSThread
import platform.Foundation.timeIntervalSince1970
import platform.darwin.KERN_SUCCESS
import platform.darwin.TASK_VM_INFO
import platform.darwin.THREAD_BASIC_INFO
import platform.darwin.TH_FLAGS_IDLE
import platform.darwin.integer_tVar
import platform.darwin.mach_msg_type_number_tVar
import platform.darwin.mach_port_deallocate
import platform.darwin.mach_task_self_
import platform.darwin.mach_thread_self
import platform.darwin.natural_tVar
import platform.darwin.task_info
import platform.darwin.task_threads
import platform.darwin.task_vm_info_data_t
import platform.darwin.thread_act_array_tVar
import platform.darwin.thread_act_tVar
import platform.darwin.thread_basic_info_data_t
import platform.darwin.thread_info
import platform.darwin.vm_deallocate
import platform.posix.RUSAGE_SELF
import platform.posix.getrusage
import platform.posix.pthread_from_mach_thread_np
import platform.posix.pthread_getname_np
import platform.posix.rusage
import kotlin.concurrent.Volatile
import kotlin.native.runtime.GC
import kotlin.native.runtime.NativeRuntimeApi

// When this was first asked, which is early in the start of the app, since the overlay of the numbers reads it at once.
private val startedAt = NSDate().timeIntervalSince1970

private const val Mb = 1_048_576L

// The kernel port of the thread that draws, kept by the start of the app, which runs on it. Zero until then.
@Volatile
private var uiThread: UInt = 0u

// Called once from the thread that draws, so its processor time can be read from any thread later.
fun markUiThread() {
    if (NSThread.isMainThread) uiThread = mach_thread_self()
}

// The Kotlin heap is what the objects held after the last collection take, as Kotlin counts it. The most is the memory of the phone, which iOS does not tell an app its share of. What the whole app holds is the footprint iOS judges the app by, the number Xcode shows and the one it closes apps for.
actual fun memoryUse(): MemoryUse {
    val heap = GC.lastGCInfo
        ?.memoryUsageAfter
        ?.values
        ?.sumOf { it.totalObjectsSizeBytes }
        ?: 0L
    return MemoryUse(
        usedMb = (heap / Mb).toInt(),
        maxMb = (NSProcessInfo.processInfo.physicalMemory / Mb.toULong()).toInt(),
        nativeMb = null,
    )
}

actual fun processMemoryMb(): Int? = memScoped {
    val info = alloc<task_vm_info_data_t>()
    val count = alloc<mach_msg_type_number_tVar>()
    count.value = (sizeOf<task_vm_info_data_t>() / sizeOf<natural_tVar>()).toUInt()
    if (task_info(mach_task_self_, TASK_VM_INFO.toUInt(), info.ptr.reinterpret<integer_tVar>(), count.ptr) !=
        KERN_SUCCESS
    ) {
        return@memScoped null
    }
    (info.phys_footprint.toLong() / Mb).toInt()
}

// The processor time of the process against the time that passed since the last call, shared over all the cores.
private var lastCpuUs = -1L
private var lastWallUs = 0L

actual fun cpuUse(): Float? {
    val cpu = memScoped {
        val usage = alloc<rusage>()
        if (getrusage(RUSAGE_SELF, usage.ptr) != 0) return null
        usage.ru_utime.tv_sec * 1_000_000L + usage.ru_utime.tv_usec +
            usage.ru_stime.tv_sec * 1_000_000L + usage.ru_stime.tv_usec
    }
    val wall = (NSProcessInfo.processInfo.systemUptime * 1_000_000).toLong()
    val before = lastCpuUs
    val beforeWall = lastWallUs
    lastCpuUs = cpu
    lastWallUs = wall
    if (before < 0 || wall <= beforeWall) return null
    val cores = NSProcessInfo.processInfo.activeProcessorCount
        .toInt()
        .coerceAtLeast(1)
    return ((cpu - before).toFloat() / (wall - beforeWall) / cores * 100f).coerceIn(0f, 100f)
}

actual fun threadCount(): Int = withThreads { it.size }

actual fun processUptimeMs(): Long = ((NSDate().timeIntervalSince1970 - startedAt) * 1000).toLong()

actual fun uiThreadCpuMs(): Long? {
    val port = uiThread
    if (port == 0u) return null
    return basicInfo(port)?.let { (cpuMs, _) -> cpuMs }
}

// iOS gives no cheap way to read the stack of another thread, so the warning tells how busy the thread that draws was and which threads were busiest instead.
actual fun uiThreadStack(): List<String>? = null

// The processor time of each thread at the last call, by its port, to tell how much each used since.
private var lastThreadMs = HashMap<UInt, Long>()

actual fun busiestThreads(count: Int): List<String>? {
    val now = HashMap<UInt, Long>()
    val rows = withThreads { ports ->
        ports.mapNotNull { port ->
            val (cpuMs, idle) = basicInfo(port) ?: return@mapNotNull null
            now[port] = cpuMs
            val used = cpuMs - (lastThreadMs[port] ?: cpuMs)
            if (idle || used <= 0) null else Triple(port, used, threadName(port))
        }
    }
    lastThreadMs = now
    return rows.sortedByDescending { it.second }.take(count).map { (port, used, name) ->
        val label = name.ifEmpty { if (port == uiThread) "main" else "thread $port" }
        "$label $used ms"
    }
}

// Hands the ports of the threads of the app to a block, and gives them back to the kernel after.
private fun <T> withThreads(block: (List<UInt>) -> T): T = memScoped {
    val list = alloc<thread_act_array_tVar>()
    val count = alloc<mach_msg_type_number_tVar>()
    if (task_threads(mach_task_self_, list.ptr, count.ptr) != KERN_SUCCESS) return@memScoped block(emptyList())
    val array = list.value ?: return@memScoped block(emptyList())
    val size = count.value.toInt()
    val ports = (0 until size).map { array[it] }
    try {
        block(ports)
    } finally {
        ports.forEach { mach_port_deallocate(mach_task_self_, it) }
        vm_deallocate(mach_task_self_, array.rawValue.toLong().toULong(), (size * sizeOf<thread_act_tVar>()).toULong())
    }
}

// The processor time a thread has used in milliseconds, and whether it sits idle now.
private fun basicInfo(port: UInt): Pair<Long, Boolean>? = memScoped {
    val info = alloc<thread_basic_info_data_t>()
    val count = alloc<mach_msg_type_number_tVar>()
    count.value = (sizeOf<thread_basic_info_data_t>() / sizeOf<natural_tVar>()).toUInt()
    if (thread_info(port, THREAD_BASIC_INFO.toUInt(), info.ptr.reinterpret<integer_tVar>(), count.ptr) !=
        KERN_SUCCESS
    ) {
        return@memScoped null
    }
    val ms = (info.user_time.seconds + info.system_time.seconds).toLong() * 1000L +
        (info.user_time.microseconds + info.system_time.microseconds).toLong() / 1000L
    ms to (info.flags and TH_FLAGS_IDLE != 0)
}

// The name a thread was given, such as the one of a dispatcher, or nothing.
private fun threadName(port: UInt): String = memScoped {
    val thread = pthread_from_mach_thread_np(port) ?: return@memScoped ""
    val buffer: CPointer<ByteVar> = allocArray(64)
    if (pthread_getname_np(thread, buffer, 64u) != 0) "" else buffer.toKString()
}
