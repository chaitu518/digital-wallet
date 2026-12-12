package com.naga.wallet.exception;

public class UnsupportedQuestionException extends RuntimeException {
    public UnsupportedQuestionException() {
        super("I can only answer four kinds of question: total sent to a person, total received, "
                + "largest transfer, or number of transfers, each within a date range.");
    }
}