package com.opsledger.opsledger.repo;

import com.opsledger.opsledger.entity.Account;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AccountRepository
        extends JpaRepository<Account, String> {
}