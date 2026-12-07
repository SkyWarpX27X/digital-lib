package ua.fictionallibrary.digital_lib.physicalbook.implementations;

public class InvalidCsvRowException extends RuntimeException {
    public InvalidCsvRowException(String message) {
        super(message);
    }
}
