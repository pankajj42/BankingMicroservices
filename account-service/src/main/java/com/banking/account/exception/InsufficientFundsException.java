package com.banking.account.exception;

import com.banking.common.exception.BusinessException;

public class InsufficientFundsException extends BusinessException {

    public InsufficientFundsException(String message) {
        super(message);
    }
}

