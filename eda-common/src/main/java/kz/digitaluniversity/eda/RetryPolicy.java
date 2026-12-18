package kz.digitaluniversity.eda;

import java.sql.SQLRecoverableException;
import java.sql.SQLTransientException;
import org.springframework.dao.*;
import org.springframework.transaction.CannotCreateTransactionException;
import org.springframework.util.backoff.FixedBackOff;

public final class RetryPolicy {
    private RetryPolicy() {}
    public static FixedBackOff forFailure(Throwable error) {
        for (Throwable cause = error; cause != null; cause = cause.getCause()) {
            // Connection acquisition can fail before a transaction/listener starts;
            // it is not necessarily translated into a Spring DataAccessException.
            if (cause instanceof CannotCreateTransactionException
                    || cause instanceof DataAccessResourceFailureException
                    || cause instanceof TransientDataAccessException
                    || cause instanceof RecoverableDataAccessException
                    || cause instanceof SQLTransientException
                    || cause instanceof SQLRecoverableException) {
                return new FixedBackOff(1000L, FixedBackOff.UNLIMITED_ATTEMPTS);
            }
            if (cause instanceof PrerequisiteNotReadyException) return new FixedBackOff(1000L, 30L);
        }
        return new FixedBackOff(1000L, 3L);
    }
}
