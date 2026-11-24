package com.jobtrackr.jd.fetch;

/** A problem importing a job description that the user can act on; the message is shown to them. */
public class JdImportException extends RuntimeException {

    public JdImportException(String message) {
        super(message);
    }
}
