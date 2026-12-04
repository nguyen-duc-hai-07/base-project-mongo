package org.oplearn.project.exception;

import org.oplearn.project.exception.base.BaseException;

import static org.oplearn.project.exception.base.StatusConstants.TOO_MANY_REQUESTS;

public class TooManyAttemptsException extends BaseException {
  public TooManyAttemptsException() {
    super(
        "org.oplearn.project.exception.TooManyAttemptsException",
        "Too many attempts",
        TOO_MANY_REQUESTS,
        null
    );
  }
}
