package org.oplearn.project.exception;

import org.oplearn.project.exception.base.BadRequestException;

public class PasswordNotSetException extends BadRequestException {
  public PasswordNotSetException() {
    super("org.oplearn.project.exception.PasswordNotSetException");
  }
}
