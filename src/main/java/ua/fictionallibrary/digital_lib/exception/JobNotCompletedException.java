package ua.fictionallibrary.digital_lib.exception;

import ua.fictionallibrary.digital_lib.starter.exception.DomainException;

public class JobNotCompletedException extends DomainException {
    public JobNotCompletedException(String message) {
        super(message);
    }
}
