package org.oplearn.project.exception.base;

import java.util.HashMap;
import java.util.Map;

import static org.oplearn.project.constants.OpLearnConstants.CommonConstants.CONFLICT_MESSAGE;
import static org.oplearn.project.constants.OpLearnConstants.MessageException.DEFAULT_CODE_CONFLICT;
import static org.oplearn.project.exception.base.StatusConstants.CONFLICT;

public class ConflictException extends BaseException {
  public ConflictException(String id, String objectName) {
    super(DEFAULT_CODE_CONFLICT, CONFLICT_MESSAGE, CONFLICT, buildParams(id, objectName));
  }

  public ConflictException() {
    super(DEFAULT_CODE_CONFLICT, CONFLICT_MESSAGE, CONFLICT, null);
  }

  public ConflictException(String code) {
    super(code, CONFLICT_MESSAGE, CONFLICT, null);
  }

  private static Map<String, String> buildParams(String id, String objectName) {
    Map<String, String> params = new HashMap<>();
    params.put("id", id);
    params.put("objectName", objectName);
    return params;
  }
}
