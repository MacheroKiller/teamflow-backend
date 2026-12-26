package com.amuryllis.teamflow_backend.account;

/** An account has a new email, and the previous one has to know. */
record EmailChanged(String username, String previous) {

  @Override
  public String toString() {
    return "EmailChanged[username=" + username + "]";
  }
}
