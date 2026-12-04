package org.oplearn.project.exception;

import org.oplearn.project.exception.base.BadRequestException;

public class NameChangeCooldownException extends BadRequestException {
  public NameChangeCooldownException() {
    super("org.oplearn.project.exception.NameChangeCooldownException");
  }
}
