package com.banking.auth.service;

import java.util.UUID;

/**
 * Event published after email verification commits. Listener provisions account AFTER the DB transaction commits.
 */
public record AccountProvisionEvent(UUID userId) {
}

