package com.amuryllis.teamflow_backend.account;

/** Published when a user changes their password: only their new session works. */
public record SessionsClosed(String username) {}
