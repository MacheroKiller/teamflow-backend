package com.amuryllis.teamflow_backend.account;

/** To warn its owner by email. */
record PasswordChanged(Long userId, boolean tokensRevoked) {}
