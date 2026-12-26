package com.amuryllis.teamflow_backend.mail;

/**
 * Until how many emails in a day each kind can still go out. Anybody can cause a code to confirm an
 * email, so those stop first, and there is always room to warn somebody about their own account.
 */
enum MailKind {
  CONFIRMATION(50),
  RECOVERY(70),
  // The free plan of the provider allows 100.
  WARNING(80);

  private final int dailyCeiling;

  MailKind(int dailyCeiling) {
    this.dailyCeiling = dailyCeiling;
  }

  int dailyCeiling() {
    return dailyCeiling;
  }
}
