package org.oplearn.project.exception;

import org.oplearn.project.exception.base.BadRequestException;

public class SameAsOldPasswordException extends BadRequestException {
  public SameAsOldPasswordException() {
    super("org.oplearn.project.exception.SameAsOldPasswordException");
  }
}
