package dev.katto.app

import org.junit.Assert.*
import org.junit.Test
import kotlinx.coroutines.CancellationException
class CommittedMutationTest {
    @Test fun refreshFailureStillRepresentsOneCommittedWrite(){var writes=0;val result=commitThenRefresh({writes++}){error("read failure")};assertEquals(1,writes);assertNull(result.value);assertNotNull(result.refreshError)}
    @Test fun rejectedWriteDoesNotRefresh(){var reads=0;assertThrows(IllegalArgumentException::class.java){commitThenRefresh({require(false)}){reads++;"snapshot"}};assertEquals(0,reads)}
    @Test fun committedSnapshotReturned(){val result=commitThenRefresh({}){"snapshot"};assertEquals("snapshot",result.value);assertNull(result.refreshError)}
    @Test fun cancellationIsNotTurnedIntoRefreshFailure(){assertThrows(CancellationException::class.java){commitThenRefresh({}){throw CancellationException()}}}
}
