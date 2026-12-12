package edu.myhug.service;

import edu.myhug.domain.SupportCase;
import edu.myhug.web.SessionUser;

final class SupportCaseAccess {
  private SupportCaseAccess() {}

  static boolean canRead(SupportCase item, SessionUser user) {
    if (user.hasRole("ADMIN")) return true;
    if (user.campusId() == null || !user.campusId().equals(item.getCampus().getCampusId())) {
      return false;
    }
    if (user.hasRole("SUPERVISOR")) return true;
    if (user.hasRole("DEPARTMENT_MANAGER")) {
      return user.department() != null
          && user.department().equalsIgnoreCase(item.getService().getDepartment());
    }
    return user.hasRole("STAFF")
        && ((item.getAssignee() == null && "OPEN".equals(item.getStatus()))
            || (item.getAssignee() != null
                && item.getAssignee().getAccountId().equals(user.accountId()))
            || (item.getPendingAssignee() != null
                && item.getPendingAssignee().getAccountId().equals(user.accountId())));
  }
}
