package org.oplearn.project.exception;

import org.oplearn.project.exception.base.ForbiddenException;

public class UserUnauthorizedException extends ForbiddenException {
  public UserUnauthorizedException() {
    super("org.oplearn.project.exception.UserUnauthorizedException");
  }
}
