package org.oplearn.project.exception;

import org.oplearn.project.exception.base.BadRequestException;

public class EmptyFileException extends BadRequestException {
  public EmptyFileException() {
    super("org.oplearn.project.exception.EmptyFileException");
  }
}
