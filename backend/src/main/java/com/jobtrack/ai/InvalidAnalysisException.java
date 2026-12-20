package com.jobtrack.ai;

public class InvalidAnalysisException extends RuntimeException {
    public InvalidAnalysisException() { super("The model response did not match the expected schema"); }
}
