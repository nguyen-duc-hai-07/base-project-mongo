package org.oplearn.project.exception;

import org.oplearn.project.exception.base.BadRequestException;

public class IncorrectOldPasswordException extends BadRequestException {
  public IncorrectOldPasswordException() {
    super("org.oplearn.project.exception.IncorrectOldPasswordException");
  }
}
