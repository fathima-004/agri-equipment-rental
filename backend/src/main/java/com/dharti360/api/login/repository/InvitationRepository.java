package com.dharti360.api.login.repository;

import com.dharti360.api.login.model.AccountInvitation;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;
import java.util.Optional;

public interface InvitationRepository extends JpaRepository<AccountInvitation, String> {
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select invitation from AccountInvitation invitation where invitation.email = :email")
    Optional<AccountInvitation> lockByEmail(@Param("email") String email);
}
