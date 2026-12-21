package com.cuscus.ffmpeggui.core.image

import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Work on a picture split over the processor's cores, a run of rows each.
 *
 * The thread that asks works too, and takes every run no other thread has
 * taken: with the helpers busy elsewhere (or asked for again from inside a run)
 * the work is only slower, never stuck. The helpers go after a few idle seconds.
 */
internal object Rows {
    /** Threads beside the caller's: the phone's other cores stay free for the interface and the players. */
    private val helpers = (Runtime.getRuntime().availableProcessors() - 1).coerceIn(0, 3)

    private val pool: ThreadPoolExecutor? = if (helpers == 0) null else {
        val named = AtomicInteger()
        ThreadPoolExecutor(helpers, helpers, IDLE_SECONDS, TimeUnit.SECONDS, LinkedBlockingQueue()) { work ->
            Thread(work, "picture-rows-${named.incrementAndGet()}").apply { isDaemon = true }
        }.apply { allowCoreThreadTimeOut(true) }
    }

    /**
     * Runs [body] over 0 until [rows], in runs `from until to` that cover it once
     * between them, at the same time where that pays ([work]: how many pixels or
     * steps it all is). Back when every run is done; the first failure of any is
     * thrown here. The runs must not write to the same places.
     */
    fun run(rows: Int, work: Int, body: (from: Int, to: Int) -> Unit) {
        if (rows <= 0) return
        val threads = pool
        if (threads == null || rows < 2 || work < WORTH_SPLITTING) {
            body(0, rows)
            return
        }
        split(rows, minOf(rows, (helpers + 1) * RUNS_PER_THREAD), threads, body)
    }

    /** Runs [body] once for each of 0 until [count], of very different lengths, at the same time. */
    fun each(count: Int, body: (Int) -> Unit) {
        if (count <= 0) return
        val threads = pool
        if (threads == null || count < 2) {
            for (i in 0 until count) body(i)
            return
        }
        split(count, count, threads) { from, to -> for (i in from until to) body(i) }
    }

    private fun split(rows: Int, runs: Int, threads: ThreadPoolExecutor, body: (Int, Int) -> Unit) {
        val next = AtomicInteger()
        val left = CountDownLatch(runs)
        val failure = AtomicReference<Throwable?>()
        val work = Runnable {
            while (true) {
                val run = next.getAndIncrement()
                if (run >= runs) break
                try {
                    // After a failure the rest is only counted off.
                    if (failure.get() == null) body((run.toLong() * rows / runs).toInt(), ((run + 1L) * rows / runs).toInt())
                } catch (e: Throwable) {
                    failure.compareAndSet(null, e)
                } finally {
                    left.countDown()
                }
            }
        }
        repeat(minOf(helpers, runs - 1)) { threads.execute(work) }
        work.run()
        // Runs taken by the helpers write into the caller's arrays: waited for whatever happens.
        var interrupted = false
        while (true) {
            try {
                left.await()
                break
            } catch (e: InterruptedException) {
                interrupted = true
            }
        }
        if (interrupted) Thread.currentThread().interrupt()
        failure.get()?.let { throw it }
    }

    /** Below this many pixels, handing the work out costs more than it saves. */
    private const val WORTH_SPLITTING = 24_000

    /** More runs than threads: a slow core does not hold the others back. */
    private const val RUNS_PER_THREAD = 3

    private const val IDLE_SECONDS = 5L
}
