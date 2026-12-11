package com.example.ui.viewmodel

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.joinAll
import kotlinx.coroutines.launch

/**
 * Runs fire-and-forget persistence work strictly in submission order, while letting callers wait
 * for it to drain (before re-reading the DB) or cancel it (before a full progress reset).
 */
internal class SerialJobQueue(private val scope: CoroutineScope) {
  private val active = mutableSetOf<Job>()
  @Volatile private var tail: Job? = null

  fun enqueue(block: suspend () -> Unit) {
    val previous = tail
    val job = scope.launch {
      previous?.join()
      block()
    }
    synchronized(active) { active += job }
    job.invokeOnCompletion { synchronized(active) { active -= job } }
    tail = job
  }

  /** Suspends until every job enqueued so far has finished. */
  suspend fun awaitIdle() {
    tail?.join()
  }

  /** Cancels all pending work and waits for it to unwind. */
  suspend fun cancelAndJoinAll() {
    val jobs = synchronized(active) { active.toList() }
    jobs.forEach { it.cancel() }
    jobs.joinAll()
    tail = null
  }
}
