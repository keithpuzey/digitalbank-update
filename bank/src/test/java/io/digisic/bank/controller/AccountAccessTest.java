package io.digisic.bank.controller;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import org.junit.jupiter.api.Test;

import io.digisic.bank.model.Account;
import io.digisic.bank.model.security.Users;

class AccountAccessTest {

	private static Users user(long id) {
		Users u = new Users();
		u.setId(id);
		return u;
	}

	@Test
	void ownershipComparesIdValuesNotReferences() {
		// Distinct Long instances above the Long cache range (-128..127) used to fail an == check
		Account account = new Account();
		account.setOwner(user(1000L));
		assertTrue(AccountController.isAccountHolder(user(1000L), account));
		assertFalse(AccountController.isAccountHolder(user(1001L), account));
	}

	@Test
	void coOwnerCountsAndMissingCoOwnerIsNotAnError() {
		Account joint = new Account();
		joint.setOwner(user(500L));
		joint.setCoowner(user(600L));
		assertTrue(AccountController.isAccountHolder(user(600L), joint));

		Account individual = new Account();
		individual.setOwner(user(500L));
		assertFalse(AccountController.isAccountHolder(user(600L), individual));
	}
}
