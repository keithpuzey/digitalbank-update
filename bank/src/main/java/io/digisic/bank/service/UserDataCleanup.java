package io.digisic.bank.service;

import io.digisic.bank.model.security.Users;

/*
 * Implemented by features that store per-user data outside the core account tables.
 * Called before a user's accounts are deleted ("Delete Data") and before the user is
 * deleted, so feature data never blocks deletion or points at removed accounts.
 */
public interface UserDataCleanup {

	void deleteUserData(Users user);
}
