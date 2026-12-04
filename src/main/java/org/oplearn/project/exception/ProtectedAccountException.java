package org.oplearn.project.exception;

import org.oplearn.project.exception.base.ForbiddenException;

public class ProtectedAccountException extends ForbiddenException {
  public ProtectedAccountException() {
    super("org.oplearn.project.exception.ProtectedAccountException");
  }
}
