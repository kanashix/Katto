package dev.katto.app

import kotlinx.coroutines.CancellationException

/** A refresh failure is different from a rejected write: callers must not offer a write retry. */
data class CommittedMutation<T:Any>(val value:T?,val refreshError:Exception?)
fun <T:Any> commitThenRefresh(write:()->Unit,refresh:()->T):CommittedMutation<T> {
    write()
    return try { CommittedMutation(refresh(),null) }
    catch(cancelled:CancellationException){throw cancelled}
    catch(error:Exception){CommittedMutation(null,error)}
}
