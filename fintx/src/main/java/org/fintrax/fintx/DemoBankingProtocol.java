package org.fintrax.fintx;

import org.fintrax.model.BankAccount;
import org.fintrax.model.SyncStage;
import org.fintrax.model.Transaction;

import java.util.List;

/** Prevents bank access when the application is running with a demo profile. */
public final class DemoBankingProtocol implements BankingProtocol {
    private static final String UNAVAILABLE_MESSAGE = "Bank connections are unavailable in demo mode.";

    @Override
    public List<Transaction> fetchTransactions(BankAccount account, String pin) throws BankingException {
        throw unavailable();
    }

    @Override
    public boolean validatePin(BankAccount account, String pin) throws BankingException {
        throw unavailable();
    }

    @Override
    public String getProtocolName() {
        return "Demo";
    }

    private BankingException unavailable() {
        return new BankingException(BankingException.FailureReason.CONNECTION_FAILED,
                SyncStage.CONNECTION, UNAVAILABLE_MESSAGE);
    }
}
