package com.banking.account.dto.response;

public record TransferResponse(AccountResponse fromAccount, AccountResponse toAccount) {
}

