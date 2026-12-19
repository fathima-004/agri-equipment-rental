package com.dharti360.api.admin.repository;

import com.dharti360.api.login.model.UserAccount;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

/** user_accounts by the account UUID (the table's primary key is the Google subject). */
public interface AccountLookup extends JpaRepository<UserAccount, String> {
    @Query("select u from UserAccount u where u.id = :id")
    Optional<UserAccount> byAccountId(@Param("id") UUID id);
}
