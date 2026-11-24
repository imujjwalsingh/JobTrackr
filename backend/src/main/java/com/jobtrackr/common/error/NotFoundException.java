package com.jobtrackr.common.error;

import org.springframework.http.HttpStatus;

/**
 * Also used when a resource exists but belongs to another user: answering 404 instead of 403
 * avoids confirming that the id exists (prevents IDOR probing).
 */
public class NotFoundException extends ApiException {

    public NotFoundException(String resource, Object id) {
        super(HttpStatus.NOT_FOUND, "NOT_FOUND", resource + " " + id + " was not found");
    }
}
