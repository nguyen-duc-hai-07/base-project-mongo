package org.oplearn.project.exception;

import org.oplearn.project.exception.base.BaseException;

import static org.oplearn.project.exception.base.StatusConstants.SERVER_ERROR;

public class FileStorageException extends BaseException {
  public FileStorageException() {
    super(
        "org.oplearn.project.exception.FileStorageException",
        "File storage error",
        SERVER_ERROR,
        null
    );
  }
}
