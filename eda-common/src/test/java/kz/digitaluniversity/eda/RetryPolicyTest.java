package kz.digitaluniversity.eda;

import java.sql.SQLTransientConnectionException;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.backoff.BackOffExecution;
import static org.junit.jupiter.api.Assertions.*;

class RetryPolicyTest {
    void assertInfrastructureRetry(Throwable error) {
        var backoff = RetryPolicy.forFailure(new RuntimeException("listener wrapper", error)).start();
        for (int retry = 0; retry < 1000; retry++) assertEquals(1000L, backoff.nextBackOff());
    }
    @Test void transactionCreationConnectionFailureMustNeverBeDeadLetteredAfterThreeRetries() {
        assertInfrastructureRetry(new CannotCreateTransactionException("No JDBC connection",
                new SQLTransientConnectionException("Connection pool timeout")));
    }
    @Test void translatedDatabaseFailuresKeepRetrying() {
        assertInfrastructureRetry(new DataAccessResourceFailureException("Database offline"));
    }
    @Test void rawJdbcTransientFailuresKeepRetrying() {
        assertInfrastructureRetry(new SQLTransientConnectionException("Database offline"));
    }
    @Test void missingCrossTopicPrerequisiteHasBoundedRecovery() {
        var backoff = RetryPolicy.forFailure(new PrerequisiteNotReadyException("Waiting")).start();
        for (int i = 0; i < 30; i++) assertEquals(1000L, backoff.nextBackOff());
        assertEquals(BackOffExecution.STOP, backoff.nextBackOff());
    }
    @Test void ordinaryErrorsHaveThreeRetries() {
        var backoff = RetryPolicy.forFailure(new RuntimeException("Other failure")).start();
        for (int i = 0; i < 3; i++) assertEquals(1000L, backoff.nextBackOff());
        assertEquals(BackOffExecution.STOP, backoff.nextBackOff());
    }
}
