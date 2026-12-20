package com.jobtrack.ai;

/** The provider returned content that did not match the requested JSON schema. */
public class InvalidLlmResponseException extends RuntimeException {
    public InvalidLlmResponseException() { super("The model response did not match the expected schema"); }
    public InvalidLlmResponseException(Throwable cause) { super("The model response did not match the expected schema", cause); }
}
